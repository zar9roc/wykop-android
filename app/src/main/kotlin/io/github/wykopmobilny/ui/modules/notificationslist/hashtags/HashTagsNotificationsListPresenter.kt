package io.github.wykopmobilny.ui.modules.notificationslist.hashtags

import io.github.wykopmobilny.api.notifications.NotificationsApi
import io.github.wykopmobilny.api.notifications.UNREAD_TOTAL_UNKNOWN
import io.github.wykopmobilny.api.notifications.collectUnreadNotifications
import io.github.wykopmobilny.api.notifications.singleNotificationsPage
import io.github.wykopmobilny.base.BasePresenter
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.models.dataclass.Notification
import io.github.wykopmobilny.models.dataclass.NotificationHeader
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import io.github.wykopmobilny.ui.modules.notificationslist.NotificationsListView
import io.github.wykopmobilny.utils.intoComposite
import io.reactivex.Single

class HashTagsNotificationsListPresenter(
    val schedulers: Schedulers,
    private val notificationsApi: NotificationsApi,
    private val settingsApi: SettingsPreferencesApi,
) : BasePresenter<NotificationsListView>() {
    var page = 1

    private var unreadOnly = !settingsApi.showReadNotifications
    private var unreadTotal = UNREAD_TOTAL_UNKNOWN
    private var unreadSeen = 0
    private val headers = hashMapOf<String, NotificationHeader>()

    // Rozmiar pierwszej strony - wzorzec "pelnej" strony. API nie mowi, ile stron
    // jest, wiec koniec listy rozpoznajemy po odpowiedzi pustej albo krotszej.
    private var fullPageSize = 0

    // Pula trybu grupowania - wszystkie dotad pobrane powiadomienia. Doladowanie
    // dokleja do niej kolejna strone i przegrupowuje calosc.
    private val groupedData = arrayListOf<Notification>()
    private val groupedIds = hashSetOf<String>()

    /**
     * Tryb plaski - jedno zapytanie na wejscie/odswiezenie, kolejne strony wylacznie
     * po klinieciu stopki "pokaz starsze" (scroll niczego nie wyzwala).
     */
    fun loadData(shouldRefresh: Boolean) {
        if (shouldRefresh) resetPaging()
        fetchPage(shouldRefresh) { data -> view?.addNotifications(data, shouldRefresh) }
    }

    private fun resetPaging() {
        page = 1
        fullPageSize = 0
        unreadOnly = !settingsApi.showReadNotifications
        unreadTotal = UNREAD_TOTAL_UNKNOWN
        unreadSeen = 0
    }

    private fun fetchPage(
        shouldRefresh: Boolean,
        publish: (List<Notification>) -> Unit,
    ) {
        val requestedPage = page
        val knownPageSize = fullPageSize
        val seen = unreadSeen
        val batch =
            if (unreadOnly) {
                unreadTotalSource(shouldRefresh).flatMap { total ->
                    collectUnreadNotifications(notificationsApi::getHashTagNotifications, requestedPage, knownPageSize, total, seen)
                        .map { total to it }
                }
            } else {
                singleNotificationsPage(notificationsApi::getHashTagNotifications, requestedPage, knownPageSize)
                    .map { UNREAD_TOTAL_UNKNOWN to it }
            }
        batch
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                { (total, result) ->
                    unreadTotal = total
                    unreadSeen += result.items.size
                    fullPageSize = result.fullPageSize
                    page = result.nextPage
                    publish(result.items)
                    if (result.finished) view?.disableLoading()
                },
                { if (shouldRefresh) view?.showErrorDialog(it) else view?.showLoadMoreError(it) },
            ).intoComposite(compositeObservable)
    }

    private fun unreadTotalSource(shouldRefresh: Boolean): Single<Int> =
        if (shouldRefresh) {
            notificationsApi.getHashTagNotificationCount().map { it.count }.onErrorReturnItem(UNREAD_TOTAL_UNKNOWN)
        } else {
            Single.just(unreadTotal)
        }

    fun markRead(notifications: List<Notification>) {
        notifications.forEach { notification ->
            notificationsApi
                .markTagRead(notification.id)
                .subscribeOn(schedulers.backgroundThread())
                .observeOn(schedulers.mainThread())
                .subscribe(
                    {},
                    {
                        notification.new = true
                        view?.refreshReadState()
                    },
                )
        }
    }

    fun readNotifications() {
        notificationsApi
            .readHashTagNotifications()
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe({ view?.showReadToast() }, { view?.showErrorDialog(it) })
            .intoComposite(compositeObservable)
    }

    /**
     * Tryb grupowania - wejscie na ekran i odswiezenie pobieraja DOKLADNIE JEDNA
     * strone, dokladnie jak zakladka "Do mnie". Wczesniej ten tryb dociagal z gory
     * do 13 stron tylko po to, zeby skleic naglowki tagow po stronie klienta.
     * Grupy skladaja sie wiec z tego, co faktycznie pobrano, i rosna po doladowaniu.
     */
    fun loadGrouped(shouldRefresh: Boolean) {
        if (shouldRefresh) {
            resetPaging()
            groupedData.clear()
            groupedIds.clear()
            headers.clear()
        }
        fetchGroupedPage(shouldRefresh)
    }

    /** Klikniecie stopki w trybie grupowania - kolejna strona do tej samej puli. */
    fun loadMoreGrouped() = fetchGroupedPage(shouldRefresh = false)

    /**
     * Odtworzenie puli po obrocie ekranu - z listy w adapterze zdejmujemy naglowki
     * i wracamy do surowych powiadomien, zeby doladowanie doklejalo do nich kolejna
     * strone zamiast podmienic cala liste tym, co wlasnie przyszlo.
     */
    fun restoreLoaded(notifications: List<Notification>) {
        groupedData.clear()
        groupedIds.clear()
        notifications
            .filterNot { it is NotificationHeader }
            .forEach { if (groupedIds.add(it.id)) groupedData.add(it) }
    }

    private fun fetchGroupedPage(shouldRefresh: Boolean) =
        fetchPage(shouldRefresh) { data ->
            data.forEach { if (groupedIds.add(it.id)) groupedData.add(it) }
            publishGrouped()
        }

    // Grupuje WSZYSTKIE powiadomienia po tagu (nie tylko nieprzeczytane - w API v3
    // wiekszosc jest przeczytana i filtr po nieprzeczytanych dawal pusta zakladke).
    private fun publishGrouped() {
        val sortedData = arrayListOf<Notification>()
        for (tag in groupedData.map { it.tag }.distinct()) {
            val group = groupedData.filter { it.tag == tag }
            // Licznik w naglowku = tylko NIEPRZECZYTANE wpisy w grupie.
            val unread = group.count { it.new }
            val header =
                headers.getOrPut(tag) {
                    NotificationHeader(tag, unread, persistCollapse = !unreadOnly).apply { visible = unreadOnly || unread > 0 }
                }
            header.notificationsCount = unread
            sortedData.add(header)
            sortedData.addAll(group)
        }
        // Cala lista budowana od nowa - nowa strona ma wpasc pod istniejacy naglowek
        // taga, a nie utworzyc drugi naglowek tego samego taga.
        view?.addNotifications(sortedData, true)
    }
}
