package io.github.wykopmobilny

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.app.ShareCompat
import dagger.Lazy
import dagger.android.AndroidInjector
import dagger.android.support.DaggerApplication
import io.github.aakira.napier.Napier
import io.github.wykopmobilny.api.ApiSignInterceptor
import io.github.wykopmobilny.api.notes.NoteOverrideCache
import io.github.wykopmobilny.data.cache.sqldelight.DaggerApplicationCacheComponent
import io.github.wykopmobilny.di.DaggerAppComponent
import io.github.wykopmobilny.domain.blacklist.di.BlacklistScope
import io.github.wykopmobilny.domain.di.DomainComponent
import io.github.wykopmobilny.domain.di.HasScopeInitializer
import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsScope
import io.github.wykopmobilny.domain.login.ConnectConfig
import io.github.wykopmobilny.domain.login.di.LoginScope
import io.github.wykopmobilny.domain.navigation.InteropRequest
import io.github.wykopmobilny.domain.navigation.android.DaggerFrameworkComponent
import io.github.wykopmobilny.domain.notifications.di.NotificationsScope
import io.github.wykopmobilny.domain.profile.di.ProfileScope
import io.github.wykopmobilny.domain.search.di.SearchScope
import io.github.wykopmobilny.domain.settings.di.SettingsScope
import io.github.wykopmobilny.domain.startup.AppConfig
import io.github.wykopmobilny.domain.styles.di.StylesScope
import io.github.wykopmobilny.domain.twofactor.di.TwoFactorAuthScope
import io.github.wykopmobilny.domain.work.di.WorkScope
import io.github.wykopmobilny.domain.entrydetails.di.EntryDetailsComponent
import io.github.wykopmobilny.domain.entrydetails.di.EntryDetailsKey
import io.github.wykopmobilny.domain.entrydetails.di.EntryDetailsScope
import io.github.wykopmobilny.domain.microblog.feed.di.MicroblogFeedComponent
import io.github.wykopmobilny.domain.microblog.feed.di.MicroblogFeedKey
import io.github.wykopmobilny.domain.microblog.feed.di.MicroblogFeedScope
import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsComponent
import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsKey
import io.github.wykopmobilny.notification.NotificationDependencies
import io.github.wykopmobilny.notification.di.DaggerNotificationsComponent
import io.github.wykopmobilny.storage.android.DaggerStoragesComponent
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import io.github.wykopmobilny.styles.StylesDependencies
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.models.dataclass.Embed
import io.github.wykopmobilny.kotlin.AppScopes
import io.github.wykopmobilny.kotlin.NickColorPalette
import io.github.wykopmobilny.ui.blacklist.BlacklistDependencies
import io.github.wykopmobilny.ui.login.LoginDependencies
import io.github.wykopmobilny.ui.modules.DeepLinkActivity
import io.github.wykopmobilny.ui.modules.NewNavigator
import io.github.wykopmobilny.ui.modules.blacklist.BlacklistActivity
import io.github.wykopmobilny.ui.modules.embedview.EmbedViewActivity
import io.github.wykopmobilny.ui.modules.input.entry.add.AddEntryActivity
import io.github.wykopmobilny.ui.modules.links.downvoters.DownvotersActivity
import io.github.wykopmobilny.ui.modules.links.upvoters.UpvotersActivity
import io.github.wykopmobilny.ui.modules.mainnavigation.MainNavigationActivity
import io.github.wykopmobilny.ui.modules.notificationslist.NotificationsListActivity
import io.github.wykopmobilny.ui.modules.photoview.PhotoViewActivity
import io.github.wykopmobilny.ui.settings.AppUpdates
import io.github.wykopmobilny.ui.settings.LogExporter
import io.github.wykopmobilny.ui.settings.UpdateCheckFrequency
import io.github.wykopmobilny.ui.settings.UpdateCheckResult
import io.github.wykopmobilny.update.AppUpdateChecker
import io.github.wykopmobilny.ui.modules.pm.conversation.ConversationActivity
import io.github.wykopmobilny.ui.modules.profile.ProfileActivity
import io.github.wykopmobilny.ui.modules.report.ReportType
import io.github.wykopmobilny.ui.modules.report.ReportWebViewActivity
import io.github.wykopmobilny.ui.modules.tag.TagActivity
import io.github.wykopmobilny.ui.dialogs.noteDialog
import io.github.wykopmobilny.ui.profile.ProfileDependencies
import io.github.wykopmobilny.ui.search.SearchDependencies
import io.github.wykopmobilny.ui.settings.SettingsDependencies
import io.github.wykopmobilny.ui.twofactor.TwoFactorAuthDependencies
import io.github.wykopmobilny.utils.ApplicationInjector
import io.github.wykopmobilny.utils.linkhandler.WykopLinkHandler
import io.github.wykopmobilny.utils.requireDependency
import io.github.wykopmobilny.utils.usermanager.SimpleUserManagerApi
import io.github.wykopmobilny.utils.usermanager.UserCredentials
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.github.wykopmobilny.work.WorkDependencies
import io.github.wykopmobilny.work.di.DaggerWorkManagerComponent
import io.github.wykopmobilny.wykop.remote.GuestTokenRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

open class WykopApp :
    DaggerApplication(),
    ApplicationInjector,
    AppScopes,
    AppUpdates,
    LogExporter {
    companion object {
        const val WYKOP_API_URL = "https://wykop.pl/api/"
        private const val NICK_COLORS_PREFS = "nick_colors"
        private const val NICK_COLORS_CACHE = "colors"
        private const val NICK_COLORS_FETCHED_AT = "fetched_at"
        private const val NICK_COLORS_TTL_MS = 7L * 24 * 60 * 60 * 1000
    }

    @Inject
    lateinit var userManagerApi: Lazy<UserManagerApi>

    @Inject
    lateinit var settingsPreferencesApi: Lazy<SettingsPreferencesApi>

    @Inject
    lateinit var notesRepository: Lazy<io.github.wykopmobilny.api.notes.NotesRepository>

    override val applicationScope = CoroutineScope(Job() + Dispatchers.Default)

    val okHttpClient =
        OkHttpClient
            .Builder()
            .retryOnConnectionFailure(true)
            // Podniesiony limit rownoleglych zapytan na host: gdy pierwsze zapytania o tresc
            // czekaja w BearerAuthInterceptor na bearer, zapytanie /v3/auth (ktore ten bearer
            // pobiera) nie moze zostac zaglodzone slotow (domyslnie 5/host) - inaczej deadlock.
            .dispatcher(
                Dispatcher().apply { maxRequestsPerHost = 16 },
            )
            // https://github.com/square/okhttp/issues/3146
            .connectionPool(
                ConnectionPool(
                    maxIdleConnections = 0,
                    keepAliveDuration = 1,
                    timeUnit = TimeUnit.NANOSECONDS,
                ),
            ).build()

    // Ekran ustawien (inny modul) siega po to przez applicationContext as AppUpdates.
    private val updateChecker by lazy { AppUpdateChecker(this) }

    override val installedVersion: String
        get() = updateChecker.installedVersion

    override val isCheckFrequencyChosen: Boolean
        get() = updateChecker.isCheckFrequencyChosen

    override var checkFrequency: UpdateCheckFrequency
        get() = updateChecker.checkFrequency
        set(value) {
            updateChecker.checkFrequency = value
        }

    override suspend fun checkNow(): UpdateCheckResult = updateChecker.checkNow()

    override suspend fun buildExport(): java.io.File? =
        io.github.wykopmobilny.initializers.LogExport.build(
            context = this,
            preferences = {
                storages
                    .storage()
                    .preferencesQueries
                    .selectAll()
                    .executeAsList()
                    .map { it.key to it.value_ }
            },
            extraSettings = {
                listOf(
                    "update_check_frequency=${checkFrequency.name}",
                    "logged_in=${if (userManagerApi.get().getUserCredentials() != null) "yes" else "no"}",
                )
            },
        )

    override fun onCreate() {
        super.onCreate()
        io.github.wykopmobilny.utils.AppBackgroundTracker.register(this)
        doInterop()
        refreshNickColors()
        // Override statusu notatek (obejscie buga API v3 - patrz NoteOverrideCache).
        NoteOverrideCache.init(applicationCache)

        applicationScope.launch { domainComponent.initializeApp().invoke() }

        applicationScope.launch {
            storages.blacklistFilteringStorage().mode.drop(1).collect {
                withContext(Dispatchers.IO) { runCatching { wykopApi.httpCache().evictAll() } }
            }
        }

        // Sprawdzanie nowego wydania forka na GitHubie wg ustawienia "Aktualizacje" -
        // dopiero po zgodzie z pytania przy pierwszym uruchomieniu (buildy debug pomijane).
        updateChecker.schedule()

        // Czeste sprawdzanie powiadomien (foreground service dla okresow < 15 min z
        // "Czestotliwosci sprawdzania"). Zmiana w ustawieniach dziala od reki; start moze
        // sie nie powiesc przy zimnym starcie procesu w tle (Android 12+) - wtedy serwis
        // wstanie przy nastepnym uruchomieniu z UI.
        applicationScope.launch {
            domainComponent.notifications().frequentPollingInterval().invoke().collect { interval ->
                if (interval != null) {
                    io.github.wykopmobilny.notification.NotificationsPollingService.start(this@WykopApp)
                } else {
                    io.github.wykopmobilny.notification.NotificationsPollingService.stop(this@WykopApp)
                }
            }
        }
    }

    // Kolory rang nicków z /v3/config: seed z cache (natychmiast), pobranie sieciowe
    // najwyżej raz na tydzień. NickColorPalette ma wbudowany fallback, więc brak
    // cache/sieci = wartości domyślne.
    private fun refreshNickColors() {
        val prefs = getSharedPreferences(NICK_COLORS_PREFS, android.content.Context.MODE_PRIVATE)
        prefs.getString(NICK_COLORS_CACHE, null)?.let { NickColorPalette.apply(decodeNickColors(it)) }
        applicationScope.launch {
            val lastFetch = prefs.getLong(NICK_COLORS_FETCHED_AT, 0L)
            if (System.currentTimeMillis() - lastFetch < NICK_COLORS_TTL_MS && lastFetch != 0L) return@launch
            runCatching { wykopApi.configV3RetrofitApi().getConfig() }
                .onSuccess { response ->
                    val colors =
                        response.data
                            ?.colors
                            .orEmpty()
                            .mapNotNull { color ->
                                val light = color.hex ?: return@mapNotNull null
                                color.name to NickColorPalette.Hex(light = light, dark = color.hexDark ?: light)
                            }.toMap()
                    if (colors.isNotEmpty()) {
                        NickColorPalette.apply(colors)
                        prefs
                            .edit()
                            .putString(NICK_COLORS_CACHE, encodeNickColors(colors))
                            .putLong(NICK_COLORS_FETCHED_AT, System.currentTimeMillis())
                            .apply()
                    }
                }.onFailure { Napier.w("Failed to refresh nick colors", it) }
        }
    }

    override fun applicationInjector(): AndroidInjector<out DaggerApplication> =
        DaggerAppComponent.factory().create(
            instance = this,
            okHttpClient = okHttpClient,
            wykop = wykopApi,
            patrons = patrons,
            storages = storages,
            settingsInterop = domainComponent.settingsApiInterop(),
        )

    // Swiezy goscinny token JWT (POST /v3/auth) - wolane po wylogowaniu przez
    // GuestSessionRefresher (provider w AppModule), zeby tryb goscia nie zostal
    // na przeterminowanym tokenie ze startu procesu.
    internal open suspend fun refreshGuestSession() = domainComponent.authenticateApp().invoke()

    protected open val domainComponent: DomainComponent by lazy {
        daggerDomain().create(
            appScopes = this,
            connectConfig = {
                ConnectConfig(connectUrl = "https://wykop.pl/api/v3/connect")
            },
            clock = Clock.System,
            storages = storages,
            wykop = wykopApi,
            framework = framework,
            applicationCache = applicationCache,
            work = work,
            appConfig = appConfig,
            notifications = notifications,
        )
    }

    val appConfig =
        object : AppConfig {
            override val blacklistRefreshInterval: Duration = 7.days
            override val blacklistFlexInterval: Duration = 1.days
            override val notificationsEnabled: Boolean = false

            // Wlasny klucz API z ustawien zaawansowanych; puste pole = klucz wbudowany.
            // Getter czytany przy kazdym uzyciu (POST /v3/auth), wiec zmiana ustawienia
            // dziala bez restartu. Nadpisanie tylko przy KOMPLETNEJ parze klucz+sekret.
            override val v3ApiKey: String
                get() = customApiCredentials()?.first ?: BuildConfig.V3_API_KEY
            override val v3ApiSecret: String
                get() = customApiCredentials()?.second ?: BuildConfig.V3_API_SECRET

            private fun customApiCredentials(): Pair<String, String>? {
                val key = readPreference("settings.advanced.api_key")?.takeIf { it.isNotBlank() } ?: return null
                val secret = readPreference("settings.advanced.api_secret")?.takeIf { it.isNotBlank() } ?: return null
                return key to secret
            }

            private fun readPreference(key: String) =
                runCatching {
                    storages
                        .storage()
                        .preferencesQueries
                        .getPreference(key)
                        .executeAsOneOrNull()
                }.getOrNull()
        }

    protected open val notifications by lazy {
        DaggerNotificationsComponent.factory().create(
            context = this,
            // Back-stack: ekran glowny (domyslna zakladka) pod celem - "wstecz" z ekranu
            // otwartego z powiadomienia wraca do aplikacji zamiast ja zamykac.
            interopIntentHandler = { interopUrl ->
                val main = MainNavigationActivity.getIntent(this)
                val target =
                    if (interopUrl != null) {
                        WykopLinkHandler.getLinkIntent(interopUrl, this)
                            ?: null.also { Napier.e("Invalid deeplink for url=$interopUrl") }
                    } else {
                        Intent(applicationContext, NotificationsListActivity::class.java)
                    }
                listOfNotNull(main, target)
            },
            contentIntentHandler = { interopUrl -> DeepLinkActivity.notificationIntent(this, interopUrl) },
            dependencies =
                object : NotificationDependencies {
                    val lazyDependencies by lazy { requireDependency<NotificationDependencies>() }

                    override fun handleNotificationDismissed() = lazyDependencies.handleNotificationDismissed()

                    override fun markNotificationRead() = lazyDependencies.markNotificationRead()

                    override fun markChannelRead() = lazyDependencies.markChannelRead()

                    override fun sendPrivateMessageReply() = lazyDependencies.sendPrivateMessageReply()

                    override fun refreshNotifications() = lazyDependencies.refreshNotifications()

                    override fun frequentPollingInterval() = lazyDependencies.frequentPollingInterval()
                },
        )
    }

    protected open val work by lazy {
        DaggerWorkManagerComponent.factory().create(
            context = this,
        )
    }

    protected open val storages by lazy {
        DaggerStoragesComponent.factory().create(
            context = this,
            dbName = "wykop_storage.sqlite",
            executor = AppDispatchers.IO.asExecutor(),
        )
    }


    protected open val patrons by lazy {
        daggerPatrons().create(
            okHttpClient =
                okHttpClient
                    .newBuilder()
                    .cache(Cache(cacheDir.resolve("okhttp/patrons"), maxSize = 5 * 1024 * 1024L))
                    .build(),
            baseUrl = "https://raw.githubusercontent.com/",
        )
    }

    internal open val wykopApi by lazy {
        daggerWykop().create(
            okHttpClient = okHttpClient,
            baseUrl = WYKOP_API_URL,
            appKey = { BuildConfig.APP_KEY },
            signingInterceptor =
                ApiSignInterceptor(
                    object : SimpleUserManagerApi {
                        override fun getUserCredentials(): UserCredentials? = userManagerApi.get().getUserCredentials()
                    },
                ),
            jwtTokenStorage = storages.jwtTokenStorage(),
            bearerTokenStorage = storages.bearerTokenStorage(),
            guestTokenRefresher = GuestTokenRefresher { refreshGuestSession() },
            blacklistFilteringStorage = storages.blacklistFilteringStorage(),
            cache = Cache(cacheDir.resolve("okhttp/wykop"), maxSize = 10 * 1024 * 1024L),
            isDebug = BuildConfig.DEBUG,
            // Hak na interceptor debugowy (dawniej Flipper - usuniety, przestarzaly).
            debugNetworkInterceptor = null,
        )
    }

    protected open val framework by lazy {
        DaggerFrameworkComponent.factory().create(
            application = this,
            scope = applicationScope,
        )
    }

    protected open val applicationCache by lazy {
        DaggerApplicationCacheComponent.factory().create(
            context = this,
        )
    }

    private val scopes = mutableMapOf<String, SubScope<Any>>()

    data class SubScope<T>(
        val dependencyContainer: T,
        val coroutineScope: CoroutineScope,
    )

    // TODO @mk : 25/07/2021 I don't know where I'm going here yet. Will figure something out 👀
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getDependency(
        clazz: KClass<T>,
        scopeId: Any?,
    ): T =
        when (clazz) {
            LoginDependencies::class -> {
                getOrPutScope<LoginScope>(scopeId) { domainComponent.login() }
            }

            StylesDependencies::class -> {
                getOrPutScope<StylesScope>(scopeId) { domainComponent.styles() }
            }

            SettingsDependencies::class -> {
                getOrPutScope<SettingsScope>(scopeId) { domainComponent.settings() }
            }

            BlacklistDependencies::class -> {
                getOrPutScope<BlacklistScope>(scopeId) { domainComponent.blacklist() }
            }

            WorkDependencies::class -> {
                getOrPutScope<WorkScope>(scopeId) { domainComponent.work() }
            }

            SearchDependencies::class -> {
                getOrPutScope<SearchScope>(scopeId) { domainComponent.search() }
            }

            NotificationDependencies::class -> {
                getOrPutScope<NotificationsScope>(scopeId) { domainComponent.notifications() }
            }

            TwoFactorAuthDependencies::class -> {
                getOrPutScope<TwoFactorAuthScope>(scopeId) { domainComponent.twoFactor() }
            }

            LinkDetailsComponent::class -> {
                scopeId as LinkDetailsKey
                getOrPutScope<LinkDetailsScope>(scopeId) { domainComponent.linkDetails().create(key = scopeId) }
            }

            EntryDetailsComponent::class -> {
                scopeId as EntryDetailsKey
                getOrPutScope<EntryDetailsScope>(scopeId) { domainComponent.entryDetails().create(key = scopeId) }
            }

            MicroblogFeedComponent::class -> {
                scopeId as MicroblogFeedKey
                getOrPutScope<MicroblogFeedScope>(scopeId) { domainComponent.microblogFeed().create(key = scopeId) }
            }

            ProfileDependencies::class -> {
                scopeId as String
                getOrPutScope<ProfileScope>(scopeId) { domainComponent.profile().create(profileId = scopeId) }
            }

            else -> {
                error("Unknown dependency type $clazz")
            }
        }.dependencyContainer as T

    private inline fun <reified T : Any> scopeKey(id: Any?) = scopeKey(T::class, id)

    private fun <T : Any> scopeKey(
        clazz: KClass<T>,
        id: Any?,
    ) = "${clazz.qualifiedName}=$id"

    private inline fun <reified T : Any> getOrPutScope(
        id: Any?,
        container: () -> Any,
    ) = scopes.getOrPut(scopeKey<T>(id)) { initScope(container()) }

    private fun <T> initScope(container: T) =
        SubScope(
            dependencyContainer = container,
            coroutineScope = CoroutineScope(Job(applicationScope.coroutineContext[Job]) + Dispatchers.Default),
        ).apply {
            if (container is HasScopeInitializer) {
                coroutineScope.launch { container.initializer().initialize() }
            }
        }

    override fun <T : Any> destroyDependency(
        clazz: KClass<T>,
        scopeId: Any?,
    ) {
        Napier.i("Destroying dependency name=${clazz.java.name}")
        when (clazz) {
            LoginDependencies::class -> scopes.remove(scopeKey<LoginScope>(scopeId))
            StylesDependencies::class -> scopes.remove(scopeKey<StylesScope>(scopeId))
            SettingsDependencies::class -> scopes.remove(scopeKey<SettingsScope>(scopeId))
            BlacklistDependencies::class -> scopes.remove(scopeKey<BlacklistScope>(scopeId))
            WorkDependencies::class -> scopes.remove(scopeKey<WorkScope>(scopeId))
            SearchDependencies::class -> scopes.remove(scopeKey<SearchScope>(scopeId))
            LinkDetailsComponent::class -> scopes.remove(scopeKey<LinkDetailsScope>(scopeId))
            EntryDetailsComponent::class -> scopes.remove(scopeKey<EntryDetailsScope>(scopeId))
            MicroblogFeedComponent::class -> scopes.remove(scopeKey<MicroblogFeedScope>(scopeId))
            ProfileDependencies::class -> scopes.remove(scopeKey<ProfileScope>(scopeId))
            NotificationDependencies::class -> scopes.remove(scopeKey<NotificationsScope>(scopeId))
            TwoFactorAuthDependencies::class -> scopes.remove(scopeKey<TwoFactorAuthScope>(scopeId))
            else -> error("Unknown dependency type $clazz")
        }?.coroutineScope?.cancel()
    }

    override fun <T : Any> launchScoped(
        clazz: KClass<T>,
        id: Any?,
        block: suspend CoroutineScope.() -> Unit,
    ) {
        val key = scopeKey(clazz, id)
        scopes[key]?.coroutineScope?.launch(block = block) ?: return Napier.w("launchScoped didn't find scope for key=$key")
    }

    private fun doInterop() {
        applicationScope.launch {
            var currentActivity: Activity? = null
            registerActivityLifecycleCallbacks(
                object : ActivityLifecycleCallbacks {
                    override fun onActivityCreated(
                        activity: Activity,
                        savedInstanceState: Bundle?,
                    ) = Unit

                    override fun onActivityStarted(activity: Activity) = Unit

                    override fun onActivityResumed(activity: Activity) {
                        currentActivity = activity
                    }

                    override fun onActivityPaused(activity: Activity) {
                        currentActivity = null
                    }

                    override fun onActivityStopped(activity: Activity) = Unit

                    override fun onActivitySaveInstanceState(
                        activity: Activity,
                        outState: Bundle,
                    ) = Unit

                    override fun onActivityDestroyed(activity: Activity) = Unit
                },
            )
            domainComponent.navigation().request.collect {
                val context = currentActivity ?: return@collect
                when (it) {
                    InteropRequest.BlackListScreen -> {
                        context.startActivity(
                            BlacklistActivity.createIntent(
                                context,
                            ),
                        )
                    }

                    is InteropRequest.ShowToast -> {
                        withContext(AppDispatchers.Main) {
                            Toast.makeText(context, it.message, Toast.LENGTH_LONG).show()
                        }
                    }

                    is InteropRequest.PrivateMessage -> {
                        context.startActivity(
                            ConversationActivity.createIntent(
                                context,
                                it.profileId,
                            ),
                        )
                    }

                    is InteropRequest.NewEntry -> {
                        context.startActivity(
                            AddEntryActivity.createIntent(
                                context,
                                null,
                                "@${it.profileId}: ",
                            ),
                        )
                    }

                    is InteropRequest.Profile -> {
                        context.startActivity(ProfileActivity.createIntent(context, it.profileId))
                    }

                    is InteropRequest.Report -> {
                        val type = ReportType.entries.first { type -> type.apiValue == it.type }
                        context.startActivity(ReportWebViewActivity.createIntent(context, type, it.id, it.parentId))
                    }

                    is InteropRequest.Tag -> {
                        context.startActivity(TagActivity.createIntent(context, it.tagId))
                    }

                    is InteropRequest.WebBrowser -> {
                        val navigator = NewNavigator(context, settingsPreferencesApi.get())
                        if (it.force) {
                            navigator.openBrowser(it.url)
                        } else {
                            WykopLinkHandler(context, navigator).handleUrl(it.url)
                        }
                    }

                    is InteropRequest.Share -> {
                        val type =
                            when (it.type) {
                                InteropRequest.Share.Type.TextPlain -> "text/plain"
                            }
                        ShareCompat
                            .IntentBuilder(context)
                            .setType(type)
                            .setChooserTitle(it.title)
                            .setText(it.url)
                            .startChooser()
                    }

                    is InteropRequest.DownvotersList -> {
                        context.startActivity(DownvotersActivity.createIntent(it.linkId, context))
                    }

                    is InteropRequest.UpvotersList -> {
                        context.startActivity(UpvotersActivity.createIntent(it.linkId, context))
                    }

                    is InteropRequest.OpenPlayer -> {
                        context.startActivity(EmbedViewActivity.createIntent(context, it.url))
                    }

                    is InteropRequest.OpenYoutube -> {
                        // YouTube Player (zamkniete API) usuniete - otwieramy zewnetrznie.
                        NewNavigator(context, settingsPreferencesApi.get()).openBrowser(it.url)
                    }

                    is InteropRequest.ShowGif -> {
                        context.startActivity(PhotoViewActivity.createIntent(context, it.url))
                    }

                    is InteropRequest.ShowImage -> {
                        context.startActivity(PhotoViewActivity.createIntent(context, it.url))
                    }

                    is InteropRequest.RelatedLinks -> {
                        context.startActivity(
                            io.github.wykopmobilny.ui.modules.links.relatedlinks.RelatedLinksActivity.createIntent(
                                context,
                                it.linkId,
                            ),
                        )
                    }

                    is InteropRequest.EditNote -> {
                        editNote(context, it.username)
                    }

                    is InteropRequest.EditLinkComment -> {
                        // startActivityForResult z biezacej aktywnosci (LinkDetailsActivityV2) -
                        // po powrocie (EDIT_LINK_COMMENT) ekran znaleziska przeladowuje komentarze.
                        NewNavigator(context, settingsPreferencesApi.get())
                            .openEditLinkCommentActivity(
                                commentId = it.commentId,
                                body = it.body,
                                linkId = it.linkId,
                                attachments =
                                    listOfNotNull(
                                        it.photoUrl?.let { url -> editAttachment(type = "image", url = url, adult = it.adult) },
                                        it.embedUrl?.let { url -> editAttachment(type = "video", url = url, adult = it.adult) },
                                    ),
                            )
                    }
                }.run { }
            }
        }
    }

    // Notatka o uzytkowniku (zolta kartka) - view-layer, jak na mikroblogu: dialog +
    // NotesRepository. Po zapisie aktualizujemy flage w cache komentarzy linku, przez
    // co flowSourceOfTruth re-emituje i lista przerysowuje kartke na zywo. Lokalne
    // nadpisanie jest konieczne, bo API v3 nie czysci pola `note` po usunieciu notatki.
    private fun editAttachment(
        type: String,
        url: String,
        adult: Boolean,
    ) = Embed(type = type, preview = url, url = url, plus18 = adult, source = null, isAnimated = false, size = "")

    private fun editNote(
        context: Activity,
        username: String,
    ) {
        val repo = notesRepository.get()
        applicationScope.launch {
            val content = runCatching { repo.getNote(username) }.getOrNull()
            withContext(Dispatchers.Main) {
                noteDialog(context, content) { newText ->
                    applicationScope.launch {
                        runCatching { repo.saveNote(username, newText) }
                            .onSuccess {
                                withContext(AppDispatchers.IO) {
                                    applicationCache
                                        .cache()
                                        .linkCommentsQueries
                                        .updateAuthorNote(authorHasNote = newText.isNotBlank(), profileId = username)
                                }
                            }
                    }
                }.show()
            }
        }
    }
}

// Kompaktowy zapis kolorów do prefs: "nazwa,hexLight,hexDark;..." (bez Moshi).
private fun encodeNickColors(colors: Map<String, NickColorPalette.Hex>): String =
    colors.entries.joinToString(";") { "${it.key},${it.value.light},${it.value.dark}" }

private fun decodeNickColors(encoded: String): Map<String, NickColorPalette.Hex> =
    encoded
        .split(";")
        .mapNotNull { part ->
            val fields = part.split(",")
            if (fields.size == 3) fields[0] to NickColorPalette.Hex(light = fields[1], dark = fields[2]) else null
        }.toMap()
