package io.github.wykopmobilny.ui.modules

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.TaskStackBuilder
import androidx.core.content.getSystemService
import io.github.aakira.napier.Napier
import io.github.wykopmobilny.ui.modules.mainnavigation.MainNavigationActivity
import io.github.wykopmobilny.ui.modules.notificationslist.NotificationsListActivity
import io.github.wykopmobilny.utils.linkhandler.WykopLinkHandler

class DeepLinkActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fromNotification = intent.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false)
        val url = intent.dataString
        if (url == null && !fromNotification) return finishAndRemoveTask()
        val activityToOpen =
            if (url != null) {
                WykopLinkHandler.getLinkIntent(url, this)
                    ?: null.also { Napier.e("Invalid deeplink for url=$url") }
            } else {
                Intent(this, NotificationsListActivity::class.java)
            }
        if (!openInExistingTask(activityToOpen)) {
            val main = MainNavigationActivity.getIntent(this, url?.takeUnless { fromNotification }?.mainScreenTarget())
            if (activityToOpen != null) {
                // Syntetyczny back-stack: pod celem ląduje główny ekran (dla wpisu -
                // mikroblog, dla znaleziska - lista linków), żeby "wstecz" prowadziło
                // do aplikacji zamiast ją zamykać (wcześniej cel był rootem taska).
                TaskStackBuilder
                    .create(this)
                    .addNextIntent(main)
                    .addNextIntent(activityToOpen)
                    .startActivities()
            } else {
                startActivity(main)
            }
        }
        overridePendingTransition(0, 0)
        finish()
    }

    private fun openInExistingTask(activityToOpen: Intent?): Boolean =
        runCatching {
            val task =
                getSystemService<ActivityManager>()
                    ?.appTasks
                    ?.firstOrNull { it.taskInfo.persistentTaskId() != taskId && it.taskInfo.numActivities > 0 }
                    ?: return false
            if (activityToOpen != null) {
                task.startActivity(this, activityToOpen, null)
            } else {
                task.moveToFront()
            }
            true
        }.getOrElse {
            Napier.w("Failed to open in existing task", it)
            false
        }

    @Suppress("DEPRECATION")
    private fun ActivityManager.RecentTaskInfo.persistentTaskId() = persistentId

    // Mapowanie typu zasobu na zakładkę głównego ekranu (klucze jak w
    // MainNavigationActivity.navigationTargets).
    private fun String.mainScreenTarget(): String? =
        when (substringAfter("wykop.pl/", missingDelimiterValue = "").substringBefore("/")) {
            "wpis" -> "hot"
            "link" -> "promoted"
            else -> null
        }

    companion object {
        private const val EXTRA_FROM_NOTIFICATION = "from_notification"

        fun notificationIntent(
            context: Context,
            interopUrl: String?,
        ): Intent =
            Intent(context, DeepLinkActivity::class.java)
                .setData(interopUrl?.let(Uri::parse))
                .putExtra(EXTRA_FROM_NOTIFICATION, true)
    }
}
