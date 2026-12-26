package io.github.wykopmobilny.ui.settings.android

import io.github.wykopmobilny.kotlin.BlacklistMode
import io.github.wykopmobilny.kotlin.ContentFilterMode
import io.github.wykopmobilny.screenshots.BaseScreenshotTest
import io.github.wykopmobilny.screenshots.unboundedHeight
import io.github.wykopmobilny.ui.settings.FilteringUi
import io.github.wykopmobilny.ui.settings.GeneralPreferencesUi
import io.github.wykopmobilny.ui.settings.GeneralPreferencesUi.NotificationsUi.RefreshPeriodUi
import org.junit.Test

internal class AppearancePreferencesFragmentTest : BaseScreenshotTest() {
    override fun createFragment() = GeneralPreferencesFragment()

    @Test
    fun withoutBlacklist() {
        registerSettings(
            general = {
                GeneralPreferencesUi(
                    notifications =
                        GeneralPreferencesUi.NotificationsUi(
                            notificationsEnabled = stubSetting(value = true),
                            notificationRefreshPeriod = stubListSetting(value = RefreshPeriodUi.FifteenMinutes),
                            exitConfirmation = stubSetting(value = true),
                        ),
                    filtering =
                        FilteringUi(
                            showPlus18Content = stubSetting(value = true),
                            hideNsfwContent = stubSetting(value = true),
                            blacklistMode = stubListSetting(value = BlacklistMode.Hide),
                            newUserContentMode = stubListSetting(value = ContentFilterMode.Hide),
                            noTagsContentMode = stubListSetting(value = ContentFilterMode.Hide),
                            manageBlackList = null,
                            ownTags = emptyList(),
                            useEmbeddedBrowser = stubSetting(value = true),
                            clearSearchHistory = { },
                        ),
                    advanced = stubAdvanced(),
                    isLoggedIn = true,
                )
            },
        )
        record(size = unboundedHeight())
    }

    @Test
    fun withBlacklist() {
        registerSettings(
            general = {
                GeneralPreferencesUi(
                    notifications =
                        GeneralPreferencesUi.NotificationsUi(
                            notificationsEnabled = stubSetting(value = false),
                            notificationRefreshPeriod = stubListSetting(value = RefreshPeriodUi.TwoHours),
                            exitConfirmation = stubSetting(value = false),
                        ),
                    filtering =
                        FilteringUi(
                            showPlus18Content = stubSetting(value = false),
                            hideNsfwContent = stubSetting(value = false),
                            blacklistMode = stubListSetting(value = BlacklistMode.Mark),
                            newUserContentMode = stubListSetting(value = ContentFilterMode.Show),
                            noTagsContentMode = stubListSetting(value = ContentFilterMode.Show),
                            manageBlackList = { },
                            ownTags = emptyList(),
                            useEmbeddedBrowser = stubSetting(value = false),
                            clearSearchHistory = { },
                        ),
                    advanced = stubAdvanced(),
                    isLoggedIn = true,
                )
            },
        )
        record(size = unboundedHeight())
    }

    private fun stubAdvanced() =
        GeneralPreferencesUi.AdvancedUi(
            apiKey =
                GeneralPreferencesUi.AdvancedUi.ApiKeyUi(
                    currentKey = null,
                    testCredentials = { _, _ -> true },
                    saveAction = { _, _ -> },
                ),
        )
}
