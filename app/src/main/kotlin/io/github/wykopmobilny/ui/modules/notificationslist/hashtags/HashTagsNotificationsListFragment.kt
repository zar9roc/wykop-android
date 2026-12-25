package io.github.wykopmobilny.ui.modules.notificationslist.hashtags

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import io.github.wykopmobilny.R
import io.github.wykopmobilny.models.dataclass.Notification
import io.github.wykopmobilny.models.fragments.DataFragment
import io.github.wykopmobilny.models.fragments.PagedDataModel
import io.github.wykopmobilny.models.fragments.getDataFragmentInstance
import io.github.wykopmobilny.models.fragments.removeDataFragment
import io.github.wykopmobilny.ui.adapters.NotificationsListAdapter
import io.github.wykopmobilny.ui.modules.notificationslist.BaseNotificationsListFragment
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import io.github.wykopmobilny.utils.linkhandler.WykopLinkHandler
import javax.inject.Inject

class HashTagsNotificationsListFragment : BaseNotificationsListFragment() {
    companion object {
        const val DATA_FRAGMENT_TAG = "NOTIFICATIONS_HASH_TAG_LIST_ACTIVITY"

        fun newInstance() = HashTagsNotificationsListFragment()
    }

    @Inject
    override lateinit var linkHandler: WykopLinkHandler

    @Inject
    override lateinit var notificationAdapter: NotificationsListAdapter

    @Inject
    override lateinit var settingsApi: SettingsPreferencesApi

    @Inject
    lateinit var presenter: HashTagsNotificationsListPresenter

    private lateinit var entryFragmentData: DataFragment<PagedDataModel<List<Notification>>>

    var expanded = true

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        setHasOptionsMenu(true)
        presenter.subscribe(this)
        super.onCreate(savedInstanceState)
        entryFragmentData = supportFragmentManager.getDataFragmentInstance(DATA_FRAGMENT_TAG)
        val pagedModel = entryFragmentData.data
        if (pagedModel != null && pagedModel.model.isNotEmpty()) {
            binding.loadingView.isVisible = false
            presenter.page = pagedModel.page
            presenter.restoreLoaded(pagedModel.model)
            notificationAdapter.addData(pagedModel.model, true)
            // Stopka zostaje widoczna - po obrocie ekranu nie wiemy, czy byla to
            // ostatnia strona, wiec pokazujemy ja optymistycznie (pierwsze pobranie
            // pustej strony i tak ja zdejmie). Zadnego zapytania sprawdzajacego.
            markInitialLoadDone()
        } else {
            startInitialLoadIfVisible()
        }
    }

    override fun onDestroyView() {
        presenter.unsubscribe()
        super.onDestroyView()
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        super.onPrepareOptionsMenu(menu)
        menu.findItem(R.id.collapseToggle)?.apply {
            isVisible = settingsApi.groupNotifications
            setIcon(if (expanded) R.drawable.ic_collapse else R.drawable.ic_expand)
            setTitle(if (expanded) R.string.notifications_collapse_all else R.string.notifications_expand_all)
            setTitleCondensed(title)
        }
    }

    override fun onCreateOptionsMenu(
        menu: Menu,
        inflater: MenuInflater,
    ) {
        inflater.inflate(R.menu.hashtag_notification_menu, menu)
        menu.findItem(R.id.groupNotifications).isChecked = settingsApi.groupNotifications
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.groupNotifications -> {
                item.isChecked = !item.isChecked
                settingsApi.groupNotifications = item.isChecked
                onRefresh()
                activity?.invalidateOptionsMenu()
                return true
            }

            R.id.collapseToggle -> {
                if (expanded) {
                    notificationAdapter.collapseAll()
                    Toast.makeText(context, "Schowano wszystkie powiadomienia", Toast.LENGTH_SHORT).show()
                } else {
                    notificationAdapter.expandAll()
                    Toast.makeText(context, "Rozwinięto wszystkie powiadomienia", Toast.LENGTH_SHORT).show()
                }
                expanded = !expanded
                activity?.invalidateOptionsMenu()
                return true
            }
        }
        return super.onOptionsItemSelected(item)
    }

    /**
     * Wywolywane WYLACZNIE przez klikniecie stopki "pokaz starsze" - scrollowanie
     * do konca listy niczego nie doladowuje. Jedno klikniecie = jedna strona,
     * takze w trybie grupowania (wejscie na ekran zbiera ich wiecej za jednym razem).
     */
    override fun loadMore() {
        if (settingsApi.groupNotifications) {
            presenter.loadMoreGrouped()
        } else {
            presenter.loadData(false)
        }
    }

    override fun onRefresh() {
        if (settingsApi.groupNotifications) {
            presenter.loadGrouped(true)
        } else {
            presenter.loadData(true)
        }
    }

    override fun markAsRead() = presenter.readNotifications()

    override fun markRead(notifications: List<Notification>) = presenter.markRead(notifications)

    override fun onPause() {
        if (isRemoving) supportFragmentManager.removeDataFragment(entryFragmentData)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        entryFragmentData.data = PagedDataModel(presenter.page, notificationAdapter.data)
    }
}
