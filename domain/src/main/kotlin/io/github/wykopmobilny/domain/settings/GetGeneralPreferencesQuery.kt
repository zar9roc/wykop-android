package io.github.wykopmobilny.domain.settings

import io.github.aakira.napier.Napier
import io.github.wykopmobilny.api.endpoints.v3.AuthV3RetrofitApi
import io.github.wykopmobilny.api.endpoints.v3.ProfileV3RetrofitApi
import io.github.wykopmobilny.api.requests.v3.auth.AuthRequestV3
import io.github.wykopmobilny.api.requests.v3.common.WykopApiRequestV3
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.domain.navigation.InteropRequest
import io.github.wykopmobilny.domain.navigation.InteropRequestsProvider
import io.github.wykopmobilny.domain.settings.di.SettingsScope
import io.github.wykopmobilny.domain.settings.prefs.GetFilteringPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetNotificationPreferences
import io.github.wykopmobilny.domain.settings.prefs.NotificationsPreferences.RefreshPeriod
import io.github.wykopmobilny.domain.startup.AuthenticateApp
import io.github.wykopmobilny.domain.utils.safe
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import io.github.wykopmobilny.storage.api.UserInfoStorage
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.kotlin.AppScopes
import io.github.wykopmobilny.kotlin.BlacklistMode
import io.github.wykopmobilny.kotlin.ContentFilterMode
import io.github.wykopmobilny.ui.settings.FilteringUi
import io.github.wykopmobilny.ui.settings.GeneralPreferencesUi
import io.github.wykopmobilny.ui.settings.GeneralPreferencesUi.NotificationsUi.RefreshPeriodUi
import io.github.wykopmobilny.ui.settings.GetGeneralPreferences
import io.github.wykopmobilny.ui.settings.ListSetting
import io.github.wykopmobilny.ui.settings.OwnTagUi
import io.github.wykopmobilny.ui.settings.Setting
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

class GetGeneralPreferencesQuery
    @Inject
    internal constructor(
        private val getNotificationPreferences: GetNotificationPreferences,
        private val getFilteringPreferences: GetFilteringPreferences,
        private val userInfoStorage: UserInfoStorage,
        private val blacklistFiltering: BlacklistFilteringStorage,
        private val interopRequests: InteropRequestsProvider,
        private val appScopes: AppScopes,
        private val appStorage: AppStorage,
        private val authenticateApp: AuthenticateApp,
        private val authV3Api: AuthV3RetrofitApi,
        private val profileV3Api: ProfileV3RetrofitApi,
    ) : GetGeneralPreferences {
        override fun invoke() =
            combine(
                notificationsFlow(),
                filteringFlow(),
                advancedFlow(),
                userInfoStorage.loggedUser.map { it != null },
            ) { notifications, filtering, advanced, isLoggedIn ->
                GeneralPreferencesUi(
                    notifications = notifications,
                    filtering = filtering,
                    advanced = advanced,
                    isLoggedIn = isLoggedIn,
                )
            }

        // Sekret celowo NIE trafia do UI - jest write-only (nie do odzyskania z ustawien).
        private fun advancedFlow() =
            appStorage
                .get(UserSettings.customApiKey)
                .map { apiKey ->
                    GeneralPreferencesUi.AdvancedUi(
                        apiKey =
                            GeneralPreferencesUi.AdvancedUi.ApiKeyUi(
                                currentKey = apiKey,
                                testCredentials = ::testApiCredentials,
                                saveAction = ::saveApiCredentials,
                            ),
                    )
                }

        // Proba autoryzacji podana para na serwerze (POST /v3/auth). Wynik NIE jest
        // zapisywany - to tylko walidacja przed zapisem; goscinny token odswieza
        // dopiero saveApiCredentials.
        private suspend fun testApiCredentials(
            key: String,
            secret: String,
        ): Boolean =
            try {
                authV3Api
                    .authenticate(WykopApiRequestV3(data = AuthRequestV3(key = key, secret = secret)))
                    .data
                    ?.token != null
            } catch (e: HttpException) {
                Napier.i("Custom API key test failed with HTTP ${e.code()}", e)
                false
            } catch (e: IOException) {
                Napier.i("Custom API key test failed due to network error", e)
                false
            }

        // Zapis klucza+sekretu (null = powrot do wbudowanych) + od razu swiezy goscinny
        // token na nowych danych - bez tego zmiana dzialalaby dopiero od restartu.
        private fun saveApiCredentials(
            key: String?,
            secret: String?,
        ) {
            appScopes.safe<SettingsScope> {
                appStorage.update(UserSettings.customApiKey, key?.trim()?.takeIf { it.isNotBlank() })
                appStorage.update(UserSettings.customApiSecret, secret?.trim()?.takeIf { it.isNotBlank() })
                authenticateApp()
            }
        }

        private fun notificationsFlow() =
            getNotificationPreferences()
                .map { notifications ->
                    GeneralPreferencesUi.NotificationsUi(
                        notificationsEnabled =
                            Setting(
                                currentValue = notifications.notificationsEnabled,
                                onClicked = { updateUserSetting(UserSettings.notificationsEnabled, !notifications.notificationsEnabled) },
                            ),
                        notificationRefreshPeriod =
                            ListSetting(
                                values = RefreshPeriodUi.entries.toList(),
                                currentValue = notifications.notificationRefreshPeriod.toUi(),
                                isEnabled = notifications.notificationsEnabled,
                                onSelected = { updateUserSetting(UserSettings.notificationsRefreshPeriod, it.toDomain().duration) },
                            ),
                        exitConfirmation =
                            Setting(
                                currentValue = notifications.exitConfirmation,
                                onClicked = { updateUserSetting(UserSettings.exitConfirmation, !notifications.exitConfirmation) },
                            ),
                    )
                }

        private fun filteringFlow() =
            combine(
                getFilteringPreferences(),
                userInfoStorage.loggedUser,
                ownTagsFlow(),
            ) { filtering, loggedUser, ownTags ->
                val manageBlackList: (() -> Unit)? =
                    if (loggedUser == null) {
                        null
                    } else {
                        { appScopes.safe<SettingsScope> { interopRequests.request(InteropRequest.BlackListScreen) } }
                    }
                FilteringUi(
                    showPlus18Content =
                        Setting(
                            currentValue = !filtering.hidePlus18Content,
                            onClicked = { updateUserSetting(UserSettings.hidePlus18Content, !filtering.hidePlus18Content) },
                        ),
                    hideNsfwContent =
                        Setting(
                            currentValue = filtering.hideNsfwContent,
                            onClicked = { updateUserSetting(UserSettings.hideNsfwContent, !filtering.hideNsfwContent) },
                        ),
                    blacklistMode =
                        ListSetting(
                            values = listOf(BlacklistMode.Hide, BlacklistMode.Collapse, BlacklistMode.Mark),
                            currentValue = filtering.blacklistMode,
                            isVisible = loggedUser != null,
                            onSelected = blacklistFiltering::setMode,
                        ),
                    newUserContentMode =
                        ListSetting(
                            values = ContentFilterMode.entries,
                            currentValue = filtering.newUserContentMode,
                            onSelected = { updateUserSetting(UserSettings.newUserContentMode, it) },
                        ),
                    noTagsContentMode =
                        ListSetting(
                            values = ContentFilterMode.entries,
                            currentValue = filtering.noTagsContentMode,
                            onSelected = { updateUserSetting(UserSettings.noTagsContentMode, it) },
                        ),
                    manageBlackList = manageBlackList,
                    ownTags = ownTags,
                    useEmbeddedBrowser =
                        Setting(
                            currentValue = filtering.useEmbeddedBrowser,
                            onClicked = { updateUserSetting(UserSettings.useEmbeddedBrowser, !filtering.useEmbeddedBrowser) },
                        ),
                    clearSearchHistory = { clearSuggestions() },
                )
            }

        private fun ownTagsFlow() =
            userInfoStorage.loggedUser
                .map { it?.id }
                .distinctUntilChanged()
                .transform { username ->
                    emit(emptyList())
                    if (username != null) emit(fetchOwnTags(username))
                }

        private suspend fun fetchOwnTags(username: String): List<OwnTagUi> =
            try {
                profileV3Api
                    .getUserTags(username)
                    .data
                    .orEmpty()
                    .map { tag ->
                        OwnTagUi(
                            name = tag.name,
                            onClicked = { appScopes.safe<SettingsScope> { interopRequests.request(InteropRequest.Tag(tag.name)) } },
                        )
                    }
            } catch (e: HttpException) {
                Napier.i("Own tags fetch failed with HTTP ${e.code()}")
                emptyList()
            } catch (e: IOException) {
                Napier.i("Own tags fetch failed due to network error", e)
                emptyList()
            }

        private fun <T> updateUserSetting(
            key: UserSetting<T>,
            value: T,
        ) {
            appScopes.safe<SettingsScope> { appStorage.update(key, value) }
        }

        private fun clearSuggestions() {
            appScopes.safe<SettingsScope> {
                withContext(AppDispatchers.IO) {
                    appStorage.suggestionsQueries.deleteAll()
                }
                interopRequests.request(InteropRequest.ShowToast("Wyczyszczono historię wyszukiwarki"))
            }
        }
    }

private fun RefreshPeriod.toUi() =
    when (this) {
        RefreshPeriod.OneMinute -> RefreshPeriodUi.OneMinute
        RefreshPeriod.FiveMinutes -> RefreshPeriodUi.FiveMinutes
        RefreshPeriod.FifteenMinutes -> RefreshPeriodUi.FifteenMinutes
        RefreshPeriod.ThirtyMinutes -> RefreshPeriodUi.ThirtyMinutes
        RefreshPeriod.OneHour -> RefreshPeriodUi.OneHour
        RefreshPeriod.TwoHours -> RefreshPeriodUi.TwoHours
        RefreshPeriod.FourHours -> RefreshPeriodUi.FourHours
        RefreshPeriod.EightHours -> RefreshPeriodUi.EightHours
    }

private fun RefreshPeriodUi.toDomain() =
    when (this) {
        RefreshPeriodUi.OneMinute -> RefreshPeriod.OneMinute
        RefreshPeriodUi.FiveMinutes -> RefreshPeriod.FiveMinutes
        RefreshPeriodUi.FifteenMinutes -> RefreshPeriod.FifteenMinutes
        RefreshPeriodUi.ThirtyMinutes -> RefreshPeriod.ThirtyMinutes
        RefreshPeriodUi.OneHour -> RefreshPeriod.OneHour
        RefreshPeriodUi.TwoHours -> RefreshPeriod.TwoHours
        RefreshPeriodUi.FourHours -> RefreshPeriod.FourHours
        RefreshPeriodUi.EightHours -> RefreshPeriod.EightHours
    }
