package io.github.wykopmobilny.api.filters

import io.github.wykopmobilny.api.patrons.PatronsApi
import io.github.wykopmobilny.api.patrons.getBadgeFor
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.kotlin.findBlacklistMatch
import io.github.wykopmobilny.kotlin.findTagsInBody
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.models.dataclass.Entry
import io.github.wykopmobilny.models.dataclass.EntryComment
import io.github.wykopmobilny.models.dataclass.Link
import io.github.wykopmobilny.models.dataclass.LinkCommentV3Item
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import io.github.wykopmobilny.utils.textview.removeHtml
import javax.inject.Inject

class OWMContentFilter
    @Inject
    constructor(
        private val appStorage: AppStorage,
        private val settingsPreferencesApi: SettingsPreferencesApi,
        private val patronsApi: PatronsApi,
        private val blacklistFiltering: BlacklistFilteringStorage,
    ) {
        fun filterEntry(entry: Entry) =
            entry.apply {
                author.badge = patronsApi.getBadgeFor(author)
                isBlocked =
                    isBlocked ||
                    author.markBlacklisted(body) ||
                    (settingsPreferencesApi.hideLowRangeAuthors && author.group == 0) ||
                    (settingsPreferencesApi.hideContentWithoutTags && !body.bodyContainsTags())
            }

        fun filterEntryComment(comment: EntryComment) =
            comment.apply {
                author.badge = patronsApi.getBadgeFor(author)
                isBlocked =
                    isBlocked ||
                    author.markBlacklisted(body) ||
                    (settingsPreferencesApi.hideLowRangeAuthors && author.group == 0)
            }

        fun filterLinkComment(comment: LinkCommentV3Item) =
            comment.apply {
                author.badge = patronsApi.getBadgeFor(author)
                isBlocked =
                    isBlocked ||
                    author.markBlacklisted(body) ||
                    (settingsPreferencesApi.hideLowRangeAuthors && author.group == 0)
            }

        fun filterLink(link: Link) =
            link.apply {
                gotSelected = appStorage.linksQueries.contains(linkId = id).executeAsOne() > 0
                isBlocked =
                    isBlocked ||
                    matchesBlacklist(tags, author) ||
                    (settingsPreferencesApi.hideLowRangeAuthors && author?.group == 0)
            }

        private fun String.bodyContainsTags() = findTagsInBody(this.removeHtml()).isNotEmpty()

        private fun Author.markBlacklisted(body: String?): Boolean {
            val blockedTags = appStorage.blacklistQueries.allTags().executeAsList()
            val blockedUsers = appStorage.blacklistQueries.allProfiles().executeAsList()
            val match =
                findBlacklistMatch(
                    body = body?.takeIf { blockedTags.isNotEmpty() }?.removeHtml(),
                    authorNick = nick,
                    blockedTags = blockedTags,
                    blockedUsers = blockedUsers,
                )
            blacklistReason = match?.reason
            return match != null && blacklistFiltering.enabled.value
        }

        private fun matchesBlacklist(
            body: String?,
            author: Author?,
        ): Boolean =
            author?.markBlacklisted(body)
                ?: (
                    blacklistFiltering.enabled.value &&
                        findBlacklistMatch(
                            body = body?.removeHtml(),
                            authorNick = null,
                            blockedTags = appStorage.blacklistQueries.allTags().executeAsList(),
                            blockedUsers = emptyList(),
                        ) != null
                )
    }
