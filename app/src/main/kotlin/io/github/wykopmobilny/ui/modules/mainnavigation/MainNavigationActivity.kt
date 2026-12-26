package io.github.wykopmobilny.ui.modules.mainnavigation

import androidx.fragment.app.FragmentManager
import io.reactivex.disposables.CompositeDisposable
import io.github.wykopmobilny.ui.modules.input.BaseInputActivity
import io.github.wykopmobilny.base.WykopSchedulers
import io.github.wykopmobilny.base.EntryEditedListener
import io.github.wykopmobilny.api.entries.EntriesApi
import io.github.wykopmobilny.ui.settings.AppUpdates
import io.github.wykopmobilny.ui.settings.UpdateCheckFrequency
import androidx.appcompat.app.AlertDialog
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.appcompat.app.ActionBarDrawerToggle
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.os.postDelayed
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.ImageViewCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.internal.NavigationMenuView
import com.google.android.material.navigation.NavigationView
import io.github.wykopmobilny.R
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.base.BaseNavigationView
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.databinding.ActivityNavigationBinding
import io.github.wykopmobilny.databinding.AppAboutBottomsheetBinding
import io.github.wykopmobilny.databinding.DrawerHeaderViewLayoutBinding
import io.github.wykopmobilny.base.BlacklistFilteringAware
import io.github.wykopmobilny.kotlin.BlacklistMode
import io.github.wykopmobilny.kotlin.blacklistModeForSwitch
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.ui.dialogs.confirmationDialog
import io.github.wykopmobilny.ui.modules.NewNavigator
import io.github.wykopmobilny.ui.modules.blacklist.BlacklistActivity
import io.github.wykopmobilny.ui.modules.favorite.FavoriteFragment
import io.github.wykopmobilny.ui.modules.links.hits.HitsFragment
import io.github.wykopmobilny.ui.modules.links.promoted.PromotedFragment
import io.github.wykopmobilny.ui.modules.links.upcoming.UpcomingFragment
import io.github.wykopmobilny.ui.modules.mikroblog.feed.hot.v2.HotFragmentV2
import io.github.wykopmobilny.ui.modules.mywykop.MyWykopFragment
import io.github.wykopmobilny.ui.modules.notificationslist.NotificationsListActivity
import io.github.wykopmobilny.ui.modules.notificationslist.notification.NotificationsListFragment
import io.github.wykopmobilny.ui.modules.pm.conversationslist.ConversationsListFragment
import io.github.wykopmobilny.ui.modules.profile.ProfileActivity
import io.github.wykopmobilny.ui.modules.history.HistoryFragment
import io.github.wykopmobilny.ui.modules.search.SearchFragment
import io.github.wykopmobilny.ui.widgets.BadgeDrawerDrawable
import io.github.wykopmobilny.ui.widgets.drawerheaderview.DrawerHeaderWidget
import io.github.wykopmobilny.utils.linkhandler.WykopLinkHandler
import io.github.wykopmobilny.utils.openBrowser
import io.github.wykopmobilny.utils.shortcuts.ShortcutsDispatcher
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.github.wykopmobilny.utils.usermanager.isUserAuthorized
import io.github.wykopmobilny.utils.viewBinding
import io.github.aakira.napier.Napier
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cache
import java.io.IOException
import javax.inject.Inject

interface MainNavigationInterface {
    val activityToolbar: Toolbar

    fun openFragment(fragment: Fragment)

    val floatingButton: View

    fun forceRefreshNotifications()
}

class MainNavigationActivity :
    BaseActivity(),
    MainNavigationView,
    NavigationView.OnNavigationItemSelectedListener,
    MainNavigationInterface {
    companion object {
        const val TARGET_FRAGMENT_KEY = "TARGET_FRAGMENT"
        const val TARGET_NOTIFICATIONS = "TARGET_NOTIFICATIONS"
        private const val EXTRA_DEBUG_TARGET_TAB = "debug_target_tab"
        private const val TAG = "MainNavigationActivity"

        private val TAB_TO_MENU_ID =
            mapOf(
                "promoted" to R.id.nav_home,
                "upcoming" to R.id.nav_wykopalisko,
                "hits" to R.id.hits,
                "hot" to R.id.nav_mikroblog,
                "mywykop" to R.id.nav_mojwykop,
                "favourite" to R.id.favourite,
                "favorite" to R.id.favourite,
                "search" to R.id.search,
                "messages" to R.id.messages,
            )

        fun getIntent(
            context: Context,
            targetFragment: String? = null,
        ): Intent {
            val intent = Intent(context, MainNavigationActivity::class.java)
            targetFragment?.let {
                intent.putExtra(TARGET_FRAGMENT_KEY, targetFragment)
            }
            return intent
        }
    }

    @Inject
    lateinit var appStorage: AppStorage

    @Inject
    lateinit var settingsPreferencesApi: SettingsPreferencesApi

    private val binding by viewBinding(ActivityNavigationBinding::inflate)

    override val activityToolbar: Toolbar get() = binding.toolbar.toolbar
    var tapDoubleClickedMillis = 0L
    private var backCallback: OnBackPressedCallback? = null

    private var drawerTopInset = 0
    private val navHeader by lazy { binding.navigationView.getHeaderView(0) as DrawerHeaderWidget }
    private val navHeaderBinding by lazy { DrawerHeaderViewLayoutBinding.bind(navHeader) }
    private val actionBarToggle by lazy {
        ActionBarDrawerToggle(
            this,
            binding.drawerLayout,
            binding.toolbar.toolbar,
            R.string.nav_drawer_open,
            R.string.nav_drawer_closed,
        )
    }
    private val badgeDrawable by lazy { BadgeDrawerDrawable(supportActionBar!!.themedContext) }

    override val floatingButton: View
        get() = binding.fab

    @Inject
    lateinit var presenter: MainNavigationPresenter

    @Inject
    lateinit var settingsApi: SettingsPreferencesApi

    @Inject
    lateinit var shortcutsDispatcher: ShortcutsDispatcher

    @Inject
    lateinit var navigator: NewNavigator

    @Inject
    lateinit var userManagerApi: UserManagerApi

    @Inject
    lateinit var linkHandler: WykopLinkHandler

    @Inject
    lateinit var entriesApi: EntriesApi

    @Inject
    lateinit var blacklistFiltering: BlacklistFilteringStorage

    private var appliedBlacklistMode: BlacklistMode? = null

    @Inject
    lateinit var httpCache: Cache

    private val editDisposables = CompositeDisposable()

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.nav_mikroblog -> {
                openFragment(HotFragmentV2.newInstance())
            }

            R.id.login -> {
                navigator.openLoginScreen()
            }

            R.id.messages -> {
                openFragment(ConversationsListFragment.newInstance())
            }

            R.id.nav_settings -> {
                navigator.openSettingsActivity()
            }

            R.id.nav_mojwykop -> {
                openFragment(MyWykopFragment.newInstance())
            }

            R.id.nav_home -> {
                openFragment(PromotedFragment.newInstance())
            }

            R.id.search -> {
                openFragment(SearchFragment.newInstance())
            }

            R.id.history -> {
                openFragment(HistoryFragment.newInstance())
            }

            R.id.favourite -> {
                openFragment(FavoriteFragment.newInstance())
            }

            R.id.your_profile -> {
                startActivity(ProfileActivity.createIntent(this, userManagerApi.getUserCredentials()!!.login))
            }

            R.id.nav_wykopalisko -> {
                openFragment(UpcomingFragment.newInstance())
            }

            R.id.hits -> {
                openFragment(HitsFragment.newInstance())
            }

            R.id.about -> {
                openAboutSheet()
            }

            R.id.logout -> {
                confirmationDialog(this) {
                    lifecycleScope.launch {
                        withContext(AppDispatchers.IO) {
                            appStorage.blacklistQueries.transaction {
                                appStorage.blacklistQueries.deleteAll()
                            }
                            userManagerApi.logoutUser()
                        }
                        restartActivity()
                    }
                }.show()
            }

            else -> {
                showNotImplementedToast()
            }
        }

        if (item.itemId !in setOf(R.id.login, R.id.your_profile, R.id.logout, R.id.nav_settings, R.id.about)) {
            item.isChecked = true
        }
        binding.drawerLayout.closeDrawers()
        return true
    }

    // Android 13+ wymaga runtime zgody na wyswietlanie powiadomien - bez niej systemowe
    // powiadomienia (worker CheckNotifications) sa po cichu ignorowane.
    private val requestNotificationsPermission =
        // Wynik nieistotny (brak zgody = brak powiadomien) - po systemowym oknie
        // przychodzi kolej na pytanie o aktualizacje, zeby okna nie nakladaly sie.
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { askAboutUpdateChecksOnce() }

    private fun ensureNotificationsPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return askAboutUpdateChecksOnce()
        val granted =
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestNotificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            askAboutUpdateChecksOnce()
        }
    }

    /**
     * Pierwsze uruchomienie wersji ze sprawdzaniem aktualizacji: zgoda na sprawdzanie
     * GitHuba w tle. Bez odpowiedzi nic nie jest sprawdzane; wybor mozna zmienic
     * w Ustawieniach -> Aktualizacje.
     */
    private fun askAboutUpdateChecksOnce() {
        val updates = applicationContext as? AppUpdates ?: return
        if (updates.isCheckFrequencyChosen || isFinishing) return
        AlertDialog
            .Builder(this)
            .setTitle(R.string.update_consent_title)
            .setMessage(R.string.update_consent_message)
            .setPositiveButton(R.string.update_consent_yes) { _, _ -> updates.checkFrequency = UpdateCheckFrequency.Daily }
            .setNegativeButton(R.string.update_consent_no) { _, _ -> updates.checkFrequency = UpdateCheckFrequency.Never }
            .setCancelable(false)
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setSupportActionBar(binding.toolbar.toolbar)

        if (!presenter.isSubscribed) {
            presenter.subscribe(this)
        }

        ensureNotificationsPermission()

        Handler(Looper.getMainLooper()).postDelayed(333) {
            presenter.startListeningForNotifications()
        }

        (binding.navigationView.getChildAt(0) as NavigationMenuView).isVerticalScrollBarEnabled = false
        ViewCompat.setOnApplyWindowInsetsListener(binding.navigationView) { _, windowInsets ->
            drawerTopInset = windowInsets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top
            applyDrawerTopInset()
            windowInsets
        }

        actionBarToggle.drawerArrowDrawable = badgeDrawable
        binding.toolbar.toolbar.tag = binding.toolbar.toolbar.overflowIcon // We want to save original overflow icon drawable into memory.
        navHeader.showDrawerHeader(userManagerApi.isUserAuthorized(), userManagerApi.getUserCredentials())
        applyDrawerTopInset()
        showUsersMenu(userManagerApi.isUserAuthorized())
        // Awatar/tlo zmienione na stronie po zalogowaniu: naglowek szuflady sledzi zapisane dane,
        // a raz na proces sprawdzamy /v3/profile (zapis tylko przy roznicy).
        lifecycleScope.launch {
            userManagerApi.credentialsChanges.drop(1).collect { credentials ->
                navHeader.showDrawerHeader(credentials != null, credentials)
                applyDrawerTopInset()
            }
        }
        userManagerApi.refreshOwnProfileOnce()

        if (savedInstanceState == null) {
            if (intent.hasExtra(TARGET_FRAGMENT_KEY)) {
                when (val target = intent.getStringExtra(TARGET_FRAGMENT_KEY)) {
                    TARGET_NOTIFICATIONS -> openFragment(NotificationsListFragment.newInstance())
                    else -> {
                        // Nazwane zakładki (np. "hot"/"promoted" z syntetycznego
                        // back-stacku deep-linków). Nieznany cel nie może zostawić
                        // pustego ekranu - otwieramy widok domyślny.
                        val menuItem = TAB_TO_MENU_ID[target]?.let { binding.navigationView.menu.findItem(it) }
                        if (menuItem != null) {
                            onNavigationItemSelected(menuItem)
                        } else {
                            openMainFragment()
                        }
                    }
                }
            } else {
                openMainFragment()
            }
        }
        setupNavigation()
        backCallback = onBackPressedDispatcher.addCallback(this) { handleBackPressed() }
        updateBackCallback()
        shortcutsDispatcher.dispatchIntent(
            intent = intent,
            startFragment = ::openFragment,
            startActivity = navigator::openLoginScreen,
            isUserAuthorized = userManagerApi.isUserAuthorized(),
        )
        handleDebugTargetTab(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateBackCallback()
        handleDebugTargetTab(intent)
    }

    private fun handleDebugTargetTab(intent: Intent) {
        val tab = intent.getStringExtra(EXTRA_DEBUG_TARGET_TAB) ?: return
        intent.removeExtra(EXTRA_DEBUG_TARGET_TAB)

        if (tab == "notifications") {
            openFragment(NotificationsListFragment.newInstance())
            Napier.i("debug_target_tab: switched to notifications", tag = TAG)
            return
        }

        val menuItemId = TAB_TO_MENU_ID[tab]
        if (menuItemId != null) {
            val menuItem = binding.navigationView.menu.findItem(menuItemId)
            if (menuItem != null) {
                onNavigationItemSelected(menuItem)
                Napier.i("debug_target_tab: switched to $tab", tag = TAG)
            } else {
                Napier.w("debug_target_tab: menu item not found for tab '$tab'", tag = TAG)
            }
        } else {
            Napier.w(
                "debug_target_tab: unknown tab '$tab'. " +
                    "Valid: ${TAB_TO_MENU_ID.keys.joinToString()}, notifications",
                tag = TAG,
            )
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        actionBarToggle.syncState()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        actionBarToggle.onConfigurationChanged(newConfig)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (actionBarToggle.onOptionsItemSelected(item)) {
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onResume() {
        super.onResume()
        updateBackCallback()
        if (appliedBlacklistMode == null) {
            appliedBlacklistMode = blacklistFiltering.mode.value
        } else if (appliedBlacklistMode != blacklistFiltering.mode.value) {
            applyBlacklistMode()
        }
        if (!presenter.isSubscribed) {
            presenter.subscribe(this)

            Handler(Looper.getMainLooper()).postDelayed(333) {
                presenter.startListeningForNotifications()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        presenter.unsubscribe()
    }

    override fun onDestroy() {
        super.onDestroy()
        editDisposables.clear()
        if (presenter.isSubscribed) presenter.unsubscribe()
    }

    private fun setupNavigation() {
        binding.drawerLayout.addDrawerListener(actionBarToggle)
        binding.drawerLayout.addDrawerListener(
            object : DrawerLayout.SimpleDrawerListener() {
                override fun onDrawerOpened(drawerView: View) = updateBackCallback()

                override fun onDrawerClosed(drawerView: View) = updateBackCallback()
            },
        )
        binding.navigationView.setNavigationItemSelectedListener(this)
        binding.blacklistOpen.setOnClickListener {
            startActivity(BlacklistActivity.createIntent(this))
            closeDrawer()
        }
        binding.blacklistSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked != (blacklistFiltering.mode.value == BlacklistMode.Hide)) {
                setBlacklistMode(blacklistModeForSwitch(checked = isChecked, lastVisibleMode = blacklistFiltering.lastVisibleMode))
            }
        }
    }

    private fun setBlacklistMode(mode: BlacklistMode) {
        blacklistFiltering.setMode(mode)
        val message =
            when (mode) {
                BlacklistMode.Hide -> R.string.blacklist_mode_hide
                BlacklistMode.Collapse -> R.string.blacklist_mode_collapse
                BlacklistMode.Mark -> R.string.blacklist_mode_mark
            }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        applyBlacklistMode()
    }

    private fun applyBlacklistMode() {
        appliedBlacklistMode = blacklistFiltering.mode.value
        renderBlacklistToggle()
        lifecycleScope.launch {
            withContext(AppDispatchers.IO) {
                try {
                    httpCache.evictAll()
                } catch (failure: IOException) {
                    Napier.w("Failed to clear http cache", failure, tag = TAG)
                }
            }
            reloadCurrentFragment()
        }
    }

    private fun reloadCurrentFragment() {
        if (supportFragmentManager.isStateSaved) return
        val current = supportFragmentManager.findFragmentById(R.id.contentView) ?: return
        if (current is BlacklistFilteringAware) {
            current.onBlacklistFilteringChanged()
            return
        }
        val fresh = supportFragmentManager.fragmentFactory.instantiate(classLoader, current.javaClass.name)
        fresh.arguments = current.arguments
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.contentView, fresh)
            .commit()
    }

    private fun renderBlacklistToggle() {
        val enabled = blacklistFiltering.mode.value == BlacklistMode.Hide
        val icon = binding.blacklistToggleIcon
        icon.setImageResource(if (enabled) R.drawable.ic_navi_blacklist else R.drawable.ic_navi_blacklist_off)
        val tint = MaterialColors.getColor(icon, if (enabled) androidx.appcompat.R.attr.colorAccent else R.attr.textColorGrey)
        ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(tint))
        binding.blacklistSwitch.isChecked = enabled
    }

    override fun showUsersMenu(value: Boolean) {
        binding.navigationView.menu.apply {
            setGroupVisible(R.id.nav_user, value)
            findItem(R.id.nav_mojwykop).isVisible = value
            findItem(R.id.login).isVisible = !value
            findItem(R.id.logout).isVisible = value
        }

        binding.blacklistToggle.isVisible = value
        binding.navigationView.getChildAt(0).updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = if (value) resources.getDimensionPixelSize(R.dimen.drawer_footer_height) else 0
        }
        renderBlacklistToggle()

        navHeader.isVisible = value
        applyDrawerTopInset()
        navHeader.apply {
            navHeaderBinding.navNotificationsTag.setOnClickListener {
                deselectItems()
                navigator.openNotificationsListActivity(NotificationsListActivity.PRESELECT_HASHTAGS)
            }

            navHeaderBinding.navNotifications.setOnClickListener {
                deselectItems()
                navigator.openNotificationsListActivity(NotificationsListActivity.PRESELECT_NOTIFICATIONS)
            }
        }
    }

    private fun applyDrawerTopInset() {
        navHeader.setStatusBarInset(drawerTopInset)
        binding.navigationView.updatePadding(top = if (navHeader.isVisible) 0 else drawerTopInset)
    }

    private fun openMainFragment() {
        when (settingsApi.defaultScreen) {
            "mainpage", null -> openFragment(PromotedFragment.newInstance())
            "mikroblog" -> openFragment(HotFragmentV2.newInstance())
            "mywykop" -> openFragment(MyWykopFragment.newInstance())
            "hits" -> openFragment(HitsFragment.newInstance())
        }
    }

    override fun openFragment(fragment: Fragment) {
        supportActionBar?.subtitle = null
        binding.fab.isVisible = false
        binding.fab.setOnClickListener(null)
        binding.fab.isVisible = fragment is BaseNavigationView && userManagerApi.isUserAuthorized()
        val ft = supportFragmentManager.beginTransaction()
        ft.setCustomAnimations(R.anim.fade_in, R.anim.fade_out)
        ft.replace(R.id.contentView, fragment)
        ft.commit()
        closeDrawer()
    }

    private fun closeDrawer() = binding.drawerLayout.closeDrawers()

    private fun deselectItems() {
        val menu = binding.navigationView.menu
        for (i in 0 until menu.size()) {
            menu.getItem(i).isChecked = false
        }
    }

    override fun showNotificationsCount(notifications: Int) {
        badgeDrawable.text = if (notifications > 0) notifications.toString() else null
        navHeader.notificationCount = notifications
    }

    // Czerwona pastylka z licznikiem nieprzeczytanych PM przy pozycji "Wiadomości"
    // (odpowiednik badge'a na hamburgerze dla powiadomień).
    private val messagesBadge by lazy {
        val badge = layoutInflater.inflate(R.layout.drawer_menu_badge, binding.navigationView, false) as TextView
        binding.navigationView.menu.findItem(R.id.messages)?.actionView = badge
        badge
    }

    override fun showMessagesNotificationsCount(messages: Int) {
        messagesBadge.isVisible = messages > 0
        messagesBadge.text = messages.toString()
    }

    override fun showHashNotificationsCount(hashNotifications: Int) {
        navHeader.hashTagsNotificationsCount = hashNotifications
    }

    // Obsluga "wstecz" musi isc przez OnBackPressedDispatcher - przy targetSdk 35+
    // system domyslnie wlacza OnBackInvokedCallback i NIE wola juz przestarzalego
    // onBackPressed(), wiec potwierdzenie wyjscia bylo martwym kodem (aplikacja
    // wychodzila od razu). Callback aktywny tylko gdy musi przechwycic "wstecz";
    // w pozostalych przypadkach system sam przenosi zadanie w tlo.
    private fun updateBackCallback() {
        val isLauncherRoot =
            isTaskRoot && intent?.action == Intent.ACTION_MAIN && intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true
        backCallback?.isEnabled =
            binding.drawerLayout.isDrawerOpen(GravityCompat.START) ||
            !settingsApi.disableExitConfirmation ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !isLauncherRoot
    }

    private fun handleBackPressed() {
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            closeDrawer()
        } else {
            if (settingsApi.disableExitConfirmation || tapDoubleClickedMillis + 2000L > System.currentTimeMillis()) {
                tapDoubleClickedMillis = 0L
                if (!moveTaskToBack(true)) finish()
            } else {
                Toast.makeText(this, R.string.doubleback_to_exit, Toast.LENGTH_SHORT).show()
                tapDoubleClickedMillis = System.currentTimeMillis()
            }
        }
    }

    override fun restartActivity() {
        navigator.openMainActivity()
        finish()
    }

    override fun showNotImplementedToast() {
        Toast.makeText(this, "Nie zaimplementowano", Toast.LENGTH_SHORT).show()
        deselectItems()
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == BaseInputActivity.EDIT_ENTRY && resultCode == RESULT_OK) {
            data?.getLongExtra("entryId", 0L)?.takeIf { it > 0 }?.let(::refreshEditedEntry)
        }
        if (requestCode == NewNavigator.STARTED_FROM_NOTIFICATIONS_CODE) {
            if (!presenter.isSubscribed) {
                presenter.subscribe(this)
                presenter.startListeningForNotifications()
            }
            presenter.checkNotifications(true)
        }
    }

    /**
     * Edycja wpisu z listy wraca tutaj (NewNavigator startuje z kontekstu aktywnosci),
     * a nie do fragmentu - bez tego lista pokazywala stara wersje az do ponownego wejscia.
     */
    private fun refreshEditedEntry(entryId: Long) {
        entriesApi
            .getEntry(entryId)
            .subscribeOn(WykopSchedulers().backgroundThread())
            .observeOn(WykopSchedulers().mainThread())
            .subscribe(
                { entry -> supportFragmentManager.entryEditedListeners().forEach { it.onEntryEdited(entry) } },
                { Napier.w("Failed to refresh edited entry $entryId", it) },
            ).also { editDisposables.add(it) }
    }

    // Listy siedza tez we fragmentach-dzieciach (ViewPager profilu, tagu).
    private fun FragmentManager.entryEditedListeners(): List<EntryEditedListener> =
        fragments.flatMap { fragment ->
            listOfNotNull(fragment as? EntryEditedListener) +
                if (fragment.isAdded) fragment.childFragmentManager.entryEditedListeners() else emptyList()
        }

    private fun openAboutSheet() {
        val dialog = BottomSheetDialog(this)
        val bottomSheetView = AppAboutBottomsheetBinding.inflate(layoutInflater)
        dialog.setContentView(bottomSheetView.root)

        bottomSheetView.apply {
            val versionName = packageManager.getPackageInfo(packageName, 0).versionName
            appVersionTextview.text = getString(R.string.app_version, versionName)
            appVersion.setOnClickListener {
                openBrowser("https://github.com/zar9roc/wykop-android")
                dialog.dismiss()
            }

            appReportBug.setOnClickListener {
                navigator.openTagActivity("owmbugi")
                dialog.dismiss()
            }

            appObserveTag.setOnClickListener {
                navigator.openTagActivity("otwartywykopmobilny3")
                dialog.dismiss()
            }

            license.setOnClickListener {
                openBrowser("https://github.com/zar9roc/wykop-android/blob/master/LICENSE")
                dialog.dismiss()
            }
        }

        val mBehavior = BottomSheetBehavior.from(bottomSheetView.root.parent as View)
        dialog.setOnShowListener {
            mBehavior.peekHeight = bottomSheetView.root.height
        }
        dialog.show()
    }


    override fun forceRefreshNotifications() {
        presenter.checkNotifications(true)
    }
}
