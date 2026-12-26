package io.github.wykopmobilny.storage.api

import io.github.wykopmobilny.kotlin.ContentFilterMode

interface SettingsPreferencesApi {
    val hotEntriesScreen: String?
    val defaultScreen: String?
    val linkImagePosition: String
    val linkShowImage: Boolean
    val linkSimpleList: Boolean
    val linkShowAuthor: Boolean
    val showAdultContent: Boolean
    val hideNsfw: Boolean
    val showMinifiedImages: Boolean
    val cutLongEntries: Boolean
    val showTopComments: Boolean
    val cutImages: Boolean
    val openSpoilersDialog: Boolean
    val newUserContentMode: ContentFilterMode
    val noTagsContentMode: ContentFilterMode
    val cutImageProportion: Int?
    val fontSize: String?

    /** Jasnosc tekstu AMOLED: "100" / "85" (domyslnie) / "75" / "65". */
    val amoledTextBrightness: String
    val enableYoutubePlayer: Boolean
    val enableEmbedPlayer: Boolean
    val autoplayGifs: Boolean
    val fullscreenMode: Boolean
    val useBuiltInBrowser: Boolean
    var groupNotifications: Boolean
    var showReadNotifications: Boolean
    val disableExitConfirmation: Boolean
    val hideLinkCommentsByDefault: Boolean
}
