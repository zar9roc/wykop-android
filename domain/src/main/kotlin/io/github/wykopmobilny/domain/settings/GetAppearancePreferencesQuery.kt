package io.github.wykopmobilny.domain.settings

import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.domain.settings.di.SettingsScope
import io.github.wykopmobilny.domain.settings.prefs.GetAppearanceSectionPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetImagesPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetImagesPreferences.Companion.CUT_IMAGES_RANGE_FROM
import io.github.wykopmobilny.domain.settings.prefs.GetImagesPreferences.Companion.CUT_IMAGES_RANGE_TO
import io.github.wykopmobilny.domain.settings.prefs.GetLinksPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetMediaPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetMikroblogPreferences
import io.github.wykopmobilny.domain.settings.prefs.MainScreen
import io.github.wykopmobilny.domain.settings.prefs.MikroblogScreen
import io.github.wykopmobilny.domain.styles.AppThemePreference
import io.github.wykopmobilny.domain.utils.safe
import io.github.wykopmobilny.kotlin.AppScopes
import io.github.wykopmobilny.ui.settings.AmoledTextBrightnessUi
import io.github.wykopmobilny.ui.settings.AppThemeUi
import io.github.wykopmobilny.ui.settings.AppearancePreferencesUi
import io.github.wykopmobilny.ui.settings.AppearancePreferencesUi.AppearanceSectionUi
import io.github.wykopmobilny.ui.settings.AppearancePreferencesUi.ImagesSectionUi
import io.github.wykopmobilny.ui.settings.AppearancePreferencesUi.LinksSectionUi
import io.github.wykopmobilny.ui.settings.AppearancePreferencesUi.MediaPlayerSectionUi
import io.github.wykopmobilny.ui.settings.AppearancePreferencesUi.MikroblogSectionUi
import io.github.wykopmobilny.ui.settings.FontSizeUi
import io.github.wykopmobilny.ui.settings.GetAppearancePreferences
import io.github.wykopmobilny.ui.settings.LinkImagePositionUi
import io.github.wykopmobilny.ui.settings.ListSetting
import io.github.wykopmobilny.ui.settings.MainScreenUi
import io.github.wykopmobilny.ui.settings.MikroblogScreenUi
import io.github.wykopmobilny.ui.settings.Setting
import io.github.wykopmobilny.ui.settings.SliderSetting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class GetAppearancePreferencesQuery
    @Inject
    internal constructor(
        private val appStorage: AppStorage,
        private val getMediaPreferences: GetMediaPreferences,
        private val getMikroblogPreferences: GetMikroblogPreferences,
        private val getAppearanceSectionPreferences: GetAppearanceSectionPreferences,
        private val getLinksPreferences: GetLinksPreferences,
        private val getImagesPreferences: GetImagesPreferences,
        private val appScopes: AppScopes,
    ) : GetAppearancePreferences {
        override fun invoke() =
            combine(
                appearanceFlow(),
                mediaPlayerFlow(),
                mikroblogFlow(),
                linksFlow(),
                imagesFlow(),
            ) { appearance, mediaPlayer, mikroblog, links, images ->
                AppearancePreferencesUi(
                    appearance = appearance,
                    mediaPlayerSection = mediaPlayer,
                    mikroblogSection = mikroblog,
                    linksSection = links,
                    imagesSection = images,
                )
            }

        private fun appearanceFlow(): Flow<AppearanceSectionUi> =
            getAppearanceSectionPreferences().map { appearance ->
                AppearanceSectionUi(
                    userThemeSetting =
                        ListSetting(
                            values = AppThemeUi.entries.toList(),
                            currentValue = appearance.appThemePreference.toUi(),
                            onSelected = { updateUserSetting(UserSettings.appTheme, it.toDomain()) },
                        ),
                    useAmoledTheme =
                        Setting(
                            currentValue = appearance.isAmoledTheme,
                            isEnabled =
                                when (appearance.appThemePreference) {
                                    AppThemePreference.Auto,
                                    AppThemePreference.Dark,
                                    -> true

                                    AppThemePreference.Light -> false
                                },
                            onClicked = { updateUserSetting(UserSettings.useAmoledTheme, !appearance.isAmoledTheme) },
                        ),
                    // Tylko gdy AMOLED faktycznie moze dzialac (wlaczony i motyw nie jest jasny).
                    amoledTextBrightness =
                        ListSetting(
                            values = AmoledTextBrightnessUi.entries.toList(),
                            currentValue = appearance.amoledTextBrightness.toUi(),
                            isVisible =
                                appearance.isAmoledTheme &&
                                    appearance.appThemePreference != AppThemePreference.Light,
                            onSelected = { updateUserSetting(UserSettings.amoledTextBrightness, it.toDomain()) },
                        ),
                    fontSize =
                        ListSetting(
                            values = FontSizeUi.entries.toList(),
                            currentValue = appearance.defaultFont.toUi(),
                            onSelected = { updateUserSetting(UserSettings.font, it.toDomain()) },
                        ),
                    startScreen =
                        ListSetting(
                            values = MainScreenUi.entries.toList(),
                            currentValue = appearance.defaultScreen.toUi(),
                            onSelected = { updateUserSetting(UserSettings.defaultScreen, it.toDomain()) },
                        ),
                    disableEdgeSlide =
                        Setting(
                            currentValue = appearance.disableEdgeSlide,
                            onClicked = { updateUserSetting(UserSettings.disableEdgeSlide, !appearance.disableEdgeSlide) },
                        ),
                    fullscreenMode =
                        Setting(
                            currentValue = appearance.fullscreenMode,
                            onClicked = { updateUserSetting(UserSettings.fullscreenMode, !appearance.fullscreenMode) },
                        ),
                )
            }

        private fun mediaPlayerFlow() =
            getMediaPreferences().map {
                MediaPlayerSectionUi(
                    enableYoutubePlayer =
                        Setting(
                            currentValue = it.useYoutubePlayer,
                            // Wbudowany player YT oparty jest o martwe API Google
                            // (wymaga klucza, zwykle pada przy inicjalizacji) -
                            // opcja wyszarzona do czasu wymiany playera.
                            isEnabled = false,
                            onClicked = { updateUserSetting(UserSettings.useYoutubePlayer, !it.useYoutubePlayer) },
                        ),
                    enableEmbedPlayer =
                        Setting(
                            currentValue = it.useEmbeddedPlayer,
                            onClicked = { updateUserSetting(UserSettings.useEmbeddedPlayer, !it.useEmbeddedPlayer) },
                        ),
                    autoplayGifs =
                        Setting(
                            currentValue = it.autoplayGifs,
                            onClicked = { updateUserSetting(UserSettings.autoplayGifs, !it.autoplayGifs) },
                        ),
                )
            }

        private fun mikroblogFlow() =
            getMikroblogPreferences().map {
                MikroblogSectionUi(
                    mikroblogScreen =
                        ListSetting(
                            values = MikroblogScreenUi.entries.toList(),
                            currentValue = it.defaultScreen.toUi(),
                            onSelected = { updateUserSetting(UserSettings.mikroblogScreen, it.toDomain()) },
                        ),
                    cutLongEntries =
                        Setting(
                            currentValue = it.cutLongEntries,
                            onClicked = { updateUserSetting(UserSettings.cutLongEntries, !it.cutLongEntries) },
                        ),
                    openSpoilersInDialog =
                        Setting(
                            currentValue = it.openSpoilersInDialog,
                            onClicked = { updateUserSetting(UserSettings.openSpoilersInDialog, !it.openSpoilersInDialog) },
                        ),
                    showTopComments =
                        Setting(
                            currentValue = it.showTopComments,
                            onClicked = { updateUserSetting(UserSettings.showTopComments, !it.showTopComments) },
                        ),
                )
            }

        private fun linksFlow() =
            getLinksPreferences().map {
                LinksSectionUi(
                    useSimpleList =
                        Setting(
                            currentValue = it.useSimpleList,
                            onClicked = { updateUserSetting(UserSettings.useSimpleList, !it.useSimpleList) },
                        ),
                    showLinkThumbnail =
                        Setting(
                            isEnabled = !it.useSimpleList,
                            currentValue = it.showLinkThumbnail,
                            onClicked = { updateUserSetting(UserSettings.showLinkThumbnail, !it.showLinkThumbnail) },
                        ),
                    imagePosition =
                        ListSetting(
                            values = LinkImagePositionUi.entries.toList(),
                            isEnabled = !it.useSimpleList && it.showLinkThumbnail,
                            currentValue = it.imagePosition.toUi(),
                            onSelected = { updateUserSetting(UserSettings.imagePosition, it.toDomain()) },
                        ),
                    showAuthor =
                        Setting(
                            currentValue = it.showAuthor,
                            isEnabled = !it.useSimpleList && it.showLinkThumbnail,
                            onClicked = { updateUserSetting(UserSettings.showAuthor, !it.showAuthor) },
                        ),
                    hideLinkComments =
                        Setting(
                            currentValue = it.hideLinkComments,
                            onClicked = { updateUserSetting(UserSettings.hideLinkComments, !it.hideLinkComments) },
                        ),
                )
            }

        private fun imagesFlow() =
            getImagesPreferences().map {
                ImagesSectionUi(
                    showMinifiedImages =
                        Setting(
                            currentValue = it.showMinifiedImages,
                            onClicked = { updateUserSetting(UserSettings.showMinifiedImages, !it.showMinifiedImages) },
                        ),
                    cutImages =
                        Setting(
                            currentValue = it.cutImages,
                            onClicked = { updateUserSetting(UserSettings.cutImages, !it.cutImages) },
                        ),
                    cutImagesProportion =
                        SliderSetting(
                            values = CUT_IMAGES_RANGE_FROM..CUT_IMAGES_RANGE_TO,
                            currentValue = it.cutImagesProportion,
                            isEnabled = it.cutImages,
                            onChanged = { updateUserSetting(UserSettings.cutImagesProportion, it.toLong()) },
                        ),
                )
            }

        private fun <T> updateUserSetting(
            key: UserSetting<T>,
            value: T,
        ) {
            appScopes.safe<SettingsScope> { appStorage.update(key, value) }
        }
    }

private fun AppThemePreference.toUi() =
    when (this) {
        AppThemePreference.Auto -> AppThemeUi.Automatic
        AppThemePreference.Light -> AppThemeUi.Light
        AppThemePreference.Dark -> AppThemeUi.Dark
    }

private fun AppThemeUi.toDomain() =
    when (this) {
        AppThemeUi.Automatic -> AppThemePreference.Auto
        AppThemeUi.Light -> AppThemePreference.Light
        AppThemeUi.Dark -> AppThemePreference.Dark
    }

private fun MainScreen.toUi() =
    when (this) {
        MainScreen.Promoted -> MainScreenUi.Promoted
        MainScreen.Mikroblog -> MainScreenUi.Mikroblog
        MainScreen.MyWykop -> MainScreenUi.MyWykop
        MainScreen.Hits -> MainScreenUi.Hits
    }

private fun MainScreenUi.toDomain() =
    when (this) {
        MainScreenUi.Promoted -> MainScreen.Promoted
        MainScreenUi.Mikroblog -> MainScreen.Mikroblog
        MainScreenUi.MyWykop -> MainScreen.MyWykop
        MainScreenUi.Hits -> MainScreen.Hits
    }

private fun MikroblogScreenUi.toDomain() =
    when (this) {
        MikroblogScreenUi.Active -> MikroblogScreen.Active
        MikroblogScreenUi.Newest -> MikroblogScreen.Newest
        MikroblogScreenUi.SixHours -> MikroblogScreen.SixHours
        MikroblogScreenUi.TwelveHours -> MikroblogScreen.TwelveHours
        MikroblogScreenUi.TwentyFourHours -> MikroblogScreen.TwentyFourHours
    }

private fun MikroblogScreen.toUi() =
    when (this) {
        MikroblogScreen.Active -> MikroblogScreenUi.Active
        MikroblogScreen.Newest -> MikroblogScreenUi.Newest
        MikroblogScreen.SixHours -> MikroblogScreenUi.SixHours
        MikroblogScreen.TwelveHours -> MikroblogScreenUi.TwelveHours
        MikroblogScreen.TwentyFourHours -> MikroblogScreenUi.TwentyFourHours
    }

private fun AmoledTextBrightnessUi.toDomain() =
    when (this) {
        AmoledTextBrightnessUi.Full -> AmoledTextBrightness.Full
        AmoledTextBrightnessUi.Normal -> AmoledTextBrightness.Normal
        AmoledTextBrightnessUi.Dimmed -> AmoledTextBrightness.Dimmed
        AmoledTextBrightnessUi.Dim -> AmoledTextBrightness.Dim
    }

private fun AmoledTextBrightness.toUi() =
    when (this) {
        AmoledTextBrightness.Full -> AmoledTextBrightnessUi.Full
        AmoledTextBrightness.Normal -> AmoledTextBrightnessUi.Normal
        AmoledTextBrightness.Dimmed -> AmoledTextBrightnessUi.Dimmed
        AmoledTextBrightness.Dim -> AmoledTextBrightnessUi.Dim
    }

private fun FontSizeUi.toDomain() =
    when (this) {
        FontSizeUi.VerySmall -> FontSize.VerySmall
        FontSizeUi.Small -> FontSize.Small
        FontSizeUi.Normal -> FontSize.Normal
        FontSizeUi.Large -> FontSize.Large
        FontSizeUi.VeryLarge -> FontSize.VeryLarge
    }

private fun FontSize.toUi() =
    when (this) {
        FontSize.VerySmall -> FontSizeUi.VerySmall
        FontSize.Small -> FontSizeUi.Small
        FontSize.Normal -> FontSizeUi.Normal
        FontSize.Large -> FontSizeUi.Large
        FontSize.VeryLarge -> FontSizeUi.VeryLarge
    }

private fun LinkImagePositionUi.toDomain() =
    when (this) {
        LinkImagePositionUi.Left -> LinkImagePosition.Left
        LinkImagePositionUi.Right -> LinkImagePosition.Right
        LinkImagePositionUi.Top -> LinkImagePosition.Top
        LinkImagePositionUi.Bottom -> LinkImagePosition.Bottom
    }

private fun LinkImagePosition.toUi() =
    when (this) {
        LinkImagePosition.Left -> LinkImagePositionUi.Left
        LinkImagePosition.Right -> LinkImagePositionUi.Right
        LinkImagePosition.Top -> LinkImagePositionUi.Top
        LinkImagePosition.Bottom -> LinkImagePositionUi.Bottom
    }
