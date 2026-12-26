package io.github.wykopmobilny.api.filters

import io.github.wykopmobilny.api.patrons.PatronsApi
import io.github.wykopmobilny.api.patrons.getBadgeFor
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.kotlin.BlacklistMatch
import io.github.wykopmobilny.kotlin.ContentFilterMode
import io.github.wykopmobilny.kotlin.VisibilityModes
import io.github.wykopmobilny.kotlin.decideVisibility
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
                val decision =
                    decide(
                        match = author.markBlacklisted(body),
                        isNewUser = author.group == 0,
                        hasNoTags = !isDeleted && !body.bodyContainsTags(),
                        isDeleted = isDeleted,
                    )
                visibility = decision.visibility
                blockReason = decision.reason
            }

        fun filterEntryComment(comment: EntryComment) =
            comment.apply {
                author.badge = patronsApi.getBadgeFor(author)
                val decision =
                    decide(
                        match = author.markBlacklisted(body),
                        isNewUser = author.group == 0,
                        isDeleted = deletedReason != null,
                    )
                visibility = decision.visibility
                blockReason = decision.reason
            }

        fun filterLinkComment(comment: LinkCommentV3Item) =
            comment.apply {
                author.badge = patronsApi.getBadgeFor(author)
                val decision =
                    decide(
                        match = author.markBlacklisted(body),
                        isNewUser = author.group == 0,
                        isDeleted = deletedReason != null,
                    )
                visibility = decision.visibility
                blockReason = decision.reason
            }

        fun filterLink(link: Link) =
            link.apply {
                gotSelected = appStorage.linksQueries.contains(linkId = id).executeAsOne() > 0
                val decision = decide(match = matchBlacklist(tags, author), isNewUser = author?.group == 0)
                visibility = decision.visibility
                blockReason = decision.reason
            }

        private fun decide(
            match: BlacklistMatch?,
            isNewUser: Boolean,
            hasNoTags: Boolean = false,
            isDeleted: Boolean = false,
        ) = decideVisibility(
            blacklistSubject = match?.subject,
            isNewUser = isNewUser,
            hasNoTags = hasNoTags,
            modes =
                VisibilityModes(
                    blacklist = blacklistFiltering.mode.value,
                    newUser = if (isNewUser) settingsPreferencesApi.newUserContentMode else ContentFilterMode.Show,
                    noTags = if (hasNoTags) settingsPreferencesApi.noTagsContentMode else ContentFilterMode.Show,
                ),
            isDeleted = isDeleted,
        )

        private fun String.bodyContainsTags() = findTagsInBody(this.removeHtml()).isNotEmpty()

        private fun Author.markBlacklisted(body: String?): BlacklistMatch? {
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
            return match
        }

        private fun matchBlacklist(
            body: String?,
            author: Author?,
        ): BlacklistMatch? =
            if (author != null) {
                author.markBlacklisted(body)
            } else {
                findBlacklistMatch(
                    body = body?.removeHtml(),
                    authorNick = null,
                    blockedTags = appStorage.blacklistQueries.allTags().executeAsList(),
                    blockedUsers = emptyList(),
                )
            }
    }
