package io.github.wykopmobilny.domain.navigation

import dagger.Binds
import dagger.Module
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.domain.settings.AmoledTextBrightness
import io.github.wykopmobilny.domain.settings.FontSize
import io.github.wykopmobilny.domain.settings.LinkImagePosition
import io.github.wykopmobilny.domain.settings.UserSetting
import io.github.wykopmobilny.domain.settings.UserSettings
import io.github.wykopmobilny.domain.settings.contentFilterMode
import io.github.wykopmobilny.domain.settings.get
import io.github.wykopmobilny.domain.settings.prefs.GetMediaPreferences
import io.github.wykopmobilny.domain.settings.prefs.MainScreen
import io.github.wykopmobilny.domain.settings.prefs.MikroblogScreen
import io.github.wykopmobilny.domain.settings.update
import io.github.wykopmobilny.kotlin.ContentFilterMode
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject
import javax.inject.Singleton

@Module
internal abstract class InteropModule {
    @Binds
    abstract fun navigationRequestsController(impl: InMemoryInteropRequestService): InteropRequestsProvider

    @Binds
    abstract fun navigationRequestsInterop(impl: InMemoryInteropRequestService): InteropRequestService

    @Binds
    abstract fun settingsPreferencesApi(impl: InteropSettingPreferencesApi): SettingsPreferencesApi
}

@Singleton
internal class InteropSettingPreferencesApi
    @Inject
    constructor(
        private val appStorage: AppStorage,
        private val getMediaPreferences: GetMediaPreferences,
    ) : SettingsPreferencesApi {
        override val hotEntriesScreen: String?
            get() =
                when (interop(UserSettings.mikroblogScreen)) {
                    MikroblogScreen.Active -> "active"
                    MikroblogScreen.Newest -> "newest"
                    MikroblogScreen.SixHours -> "6"
                    MikroblogScreen.TwelveHours -> "12"
                    MikroblogScreen.TwentyFourHours -> "24"
                    null -> null
                }
        override val defaultScreen: String?
            get() =
                when (interop(UserSettings.defaultScreen)) {
                    MainScreen.Promoted -> "mainpage"
                    MainScreen.Mikroblog -> "mikroblog"
                    MainScreen.MyWykop -> "mywykop"
                    MainScreen.Hits -> "hits"
                    null -> null
                }
        override val linkImagePosition: String
            get() =
                when (interop(UserSettings.imagePosition)) {
                    LinkImagePosition.Left, null -> "left"
                    LinkImagePosition.Right -> "right"
                    LinkImagePosition.Top -> "top"
                    LinkImagePosition.Bottom -> "bottom"
                }
        override val linkShowImage: Boolean
            get() = interop(UserSettings.showLinkThumbnail) ?: true
        override val linkSimpleList: Boolean
            get() = interop(UserSettings.useSimpleList) ?: false
        override val linkShowAuthor: Boolean
            get() = interop(UserSettings.showAuthor) ?: false
        override val showAdultContent: Boolean
            get() = (interop(UserSettings.hidePlus18Content) ?: true).not()
        override val hideNsfw: Boolean
            get() = interop(UserSettings.hideNsfwContent) ?: true
        override val showMinifiedImages: Boolean
            get() = interop(UserSettings.showMinifiedImages) ?: false
        override val cutLongEntries: Boolean
            get() = interop(UserSettings.cutLongEntries) ?: true
        override val showTopComments: Boolean
            get() = interop(UserSettings.showTopComments) ?: false
        override val cutImages: Boolean
            get() = interop(UserSettings.cutImages) ?: true
        override val openSpoilersDialog: Boolean
            // Domyslnie inline; popup opcjonalnie (opt-in).
            get() = interop(UserSettings.openSpoilersInDialog) ?: false
        override val newUserContentMode: ContentFilterMode
            get() = runBlocking { appStorage.contentFilterMode(UserSettings.newUserContentMode, UserSettings.hideNewUserContent).first() }
        override val noTagsContentMode: ContentFilterMode
            get() = runBlocking { appStorage.contentFilterMode(UserSettings.noTagsContentMode, UserSettings.hideContentWithNoTags).first() }
        override val cutImageProportion: Int?
            get() = interop(UserSettings.cutImagesProportion)?.toInt()
        override val fontSize: String
            get() =
                when (interop(UserSettings.font)) {
                    FontSize.VerySmall -> "tiny"
                    FontSize.Small -> "small"
                    FontSize.Normal -> "normal"
                    FontSize.Large -> "large"
                    FontSize.VeryLarge -> "huge"
                    null -> "normal"
                }
        override val amoledTextBrightness: String
            get() =
                when (interop(UserSettings.amoledTextBrightness)) {
                    AmoledTextBrightness.Full -> "100"
                    AmoledTextBrightness.Dimmed -> "75"
                    AmoledTextBrightness.Dim -> "65"
                    AmoledTextBrightness.Normal, null -> "85"
                }
        override val hideLinkCommentsByDefault: Boolean
            get() = interop(UserSettings.hideLinkComments) ?: false
        override val enableYoutubePlayer: Boolean
            get() = runBlocking { getMediaPreferences().first().useYoutubePlayer }
        override val enableEmbedPlayer: Boolean
            get() = interop(UserSettings.useEmbeddedPlayer) ?: true
        override val autoplayGifs: Boolean
            get() = interop(UserSettings.autoplayGifs) ?: false
        override val fullscreenMode: Boolean
            get() = interop(UserSettings.fullscreenMode) ?: false
        override val useBuiltInBrowser: Boolean
            get() = interop(UserSettings.useEmbeddedBrowser) ?: true
        override var groupNotifications: Boolean
            get() = interop(UserSettings.groupNotifications) ?: true
            set(value) {
                runBlocking { appStorage.update(UserSettings.groupNotifications, value) }
            }
        override var showReadNotifications: Boolean
            get() = interop(UserSettings.showReadNotifications) ?: false
            set(value) {
                runBlocking { appStorage.update(UserSettings.showReadNotifications, value) }
            }
        override val disableExitConfirmation: Boolean
            // Ustawienie "Wyłącz potwierdzenie wyjścia": TRUE = potwierdzenie wylaczone.
            // Domyslnie FALSE - potwierdzenie (double-back) wlaczone od startu; wczesniej
            // domyslne true wylaczalo je, wiec prompt "nie dzialal" bez tykania ustawien.
            get() = interop(UserSettings.exitConfirmation) ?: false

        private fun <T : Enum<T>> interop(setting: UserSetting<T>): T? =
            runBlocking {
                appStorage.get(setting).first()
            }

        @JvmName("interopBoolean")
        private fun interop(setting: UserSetting<Boolean>): Boolean? =
            runBlocking {
                appStorage.get(setting).first()
            }

        @JvmName("interopLong")
        private fun interop(setting: UserSetting<Long>): Long? =
            runBlocking {
                appStorage.get(setting).first()
            }
    }
