package io.github.wykopmobilny.ui.modules.notificationslist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.core.util.forEach
import io.github.wykopmobilny.R
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.databinding.ActivityNotificationsBinding
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import io.github.wykopmobilny.utils.viewBinding
import javax.inject.Inject

class NotificationsListActivity : BaseActivity() {
    companion object {
        const val EXTRA_PRESELECT_INDEX = "PRESELECT_INDEX"
        const val PRESELECT_NOTIFICATIONS = 0
        const val PRESELECT_HASHTAGS = 1

        fun createIntent(
            context: Context,
            currentIndex: Int = PRESELECT_NOTIFICATIONS,
        ) = Intent(context, NotificationsListActivity::class.java).apply {
            putExtra(EXTRA_PRESELECT_INDEX, currentIndex)
        }
    }

    @Inject
    lateinit var settingsApi: SettingsPreferencesApi

    private val binding by viewBinding(ActivityNotificationsBinding::inflate)

    override val enableSwipeBackLayout: Boolean = true
    private val pagerAdapter by lazy { NotificationsListViewPagerAdapter(resources, supportFragmentManager) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setSupportActionBar(binding.toolbar.toolbar)
        supportActionBar?.setTitle(R.string.notifications_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.pager.offscreenPageLimit = 1
        binding.pager.adapter = pagerAdapter
        binding.pager.setCurrentItem(intent.getIntExtra(EXTRA_PRESELECT_INDEX, PRESELECT_NOTIFICATIONS), false)
        binding.tabLayout.setupWithViewPager(binding.pager)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.notification_list_menu, menu)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val showRead = settingsApi.showReadNotifications
        menu.findItem(R.id.toggleReadNotifications)?.apply {
            setIcon(if (showRead) R.drawable.ic_observe_off else R.drawable.ic_observe)
            setTitle(if (showRead) R.string.notifications_hide_read else R.string.notifications_show_read)
        }
        return super.onPrepareOptionsMenu(menu)
    }

    fun setShowReadNotifications(showRead: Boolean) {
        settingsApi.showReadNotifications = showRead
        Toast
            .makeText(
                this,
                if (showRead) R.string.notifications_read_shown else R.string.notifications_read_hidden,
                Toast.LENGTH_SHORT,
            ).show()
        invalidateOptionsMenu()
        pagerAdapter.registeredFragments.forEach { _, fragment ->
            (fragment as? BaseNotificationsListFragment)?.onReadModeChanged()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> {
                finish()
                return true
            }

            R.id.markAsRead -> {
                (pagerAdapter.registeredFragments.get(binding.pager.currentItem) as? BaseNotificationsListFragment)?.markAsRead()
                return true
            }

            R.id.toggleReadNotifications -> {
                setShowReadNotifications(!settingsApi.showReadNotifications)
                return true
            }
        }
        return super.onOptionsItemSelected(item)
    }
}
