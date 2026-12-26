package io.github.wykopmobilny.domain.settings.prefs

import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.domain.settings.UserSettings
import io.github.wykopmobilny.domain.settings.contentFilterMode
import io.github.wykopmobilny.domain.settings.get
import io.github.wykopmobilny.kotlin.BlacklistMode
import io.github.wykopmobilny.kotlin.ContentFilterMode
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject

internal class GetFilteringPreferences
    @Inject
    constructor(
        private val appStorage: AppStorage,
        private val blacklistFiltering: BlacklistFilteringStorage,
    ) {
        operator fun invoke() =
            combine(
                combine(
                    appStorage.get(UserSettings.hidePlus18Content),
                    appStorage.get(UserSettings.hideNsfwContent),
                    appStorage.get(UserSettings.useEmbeddedBrowser),
                ) { items -> items },
                appStorage.contentFilterMode(UserSettings.newUserContentMode, UserSettings.hideNewUserContent),
                appStorage.contentFilterMode(UserSettings.noTagsContentMode, UserSettings.hideContentWithNoTags),
                blacklistFiltering.mode,
            ) { items, newUserContentMode, noTagsContentMode, blacklistMode ->
                FilteringPreferences(
                    hidePlus18Content = items[0] ?: true,
                    hideNsfwContent = items[1] ?: true,
                    newUserContentMode = newUserContentMode,
                    noTagsContentMode = noTagsContentMode,
                    blacklistMode = blacklistMode,
                    useEmbeddedBrowser = items[2] ?: true,
                )
            }.distinctUntilChanged()
    }

internal data class FilteringPreferences(
    val hidePlus18Content: Boolean,
    val hideNsfwContent: Boolean,
    val newUserContentMode: ContentFilterMode,
    val noTagsContentMode: ContentFilterMode,
    val blacklistMode: BlacklistMode,
    val useEmbeddedBrowser: Boolean,
)
