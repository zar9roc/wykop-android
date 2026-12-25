package io.github.wykopmobilny.domain.history

import io.github.wykopmobilny.api.responses.v3.entries.EntryResponseV3
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.domain.profile.LinkInfo
import io.github.wykopmobilny.domain.profile.UserInfo
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.kotlin.toPlainPreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.net.URI
import javax.inject.Inject

internal class VisitHistoryRecorder
    @Inject
    constructor(
        private val appStorage: AppStorage,
    ) {
        suspend fun recordLink(link: LinkInfo) =
            record(
                type = TYPE_LINK,
                id = link.id,
                title = link.title.toPlainPreview(MAX_LINK_TITLE_LENGTH),
                authorNick = link.author.profileId,
                authorColor = link.author.color.toHistoryColor(),
                avatarUrl = link.author.avatarUrl,
                thumbnailUrl = link.previewImageUrl,
                domain = link.sourceUrl.toDomain(),
            )

        suspend fun recordEntry(entry: EntryResponseV3) {
            if (entry.deleted == true) return
            val preview = entry.content.orEmpty().toPlainPreview()
            record(
                type = TYPE_ENTRY,
                id = entry.id,
                title = preview,
                authorNick = entry.author.username,
                authorColor = entry.author.status?.takeIf { it == COLOR_BANNED || it == COLOR_REMOVED } ?: entry.author.color,
                avatarUrl = entry.author.avatar,
                thumbnailUrl = null,
                domain = null,
            )
        }

        private suspend fun record(
            type: String,
            id: Long,
            title: String,
            authorNick: String?,
            authorColor: String?,
            avatarUrl: String?,
            thumbnailUrl: String?,
            domain: String?,
        ) {
            try {
                withContext(AppDispatchers.IO) {
                    appStorage.historyQueries.transaction {
                        appStorage.historyQueries.upsert(
                            type = type,
                            id = id,
                            title = title,
                            authorNick = authorNick,
                            authorColor = authorColor,
                            avatarUrl = avatarUrl,
                            thumbnailUrl = thumbnailUrl,
                            domain = domain,
                            visitedAt = System.currentTimeMillis(),
                        )
                        appStorage.historyQueries.trim(keep = MAX_ROWS)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (ignored: Exception) {
                Unit
            }
        }

        private fun String.toDomain(): String? =
            runCatching { URI(this).host }
                .getOrNull()
                ?.removePrefix("www.")
                ?.takeIf { it.isNotBlank() }

        private fun UserInfo.Color.toHistoryColor(): String? =
            when (this) {
                UserInfo.Color.Green -> "green"
                UserInfo.Color.Orange -> "orange"
                UserInfo.Color.Claret -> "burgundy"
                UserInfo.Color.Admin -> "black"
                UserInfo.Color.Purple -> "purple"
                UserInfo.Color.Red -> "red"
                UserInfo.Color.Banned -> COLOR_BANNED
                UserInfo.Color.Deleted -> COLOR_REMOVED
                UserInfo.Color.Client, UserInfo.Color.Unknown -> null
            }

        companion object {
            const val TYPE_LINK = "link"
            const val TYPE_ENTRY = "entry"
            private const val COLOR_BANNED = "banned"
            private const val COLOR_REMOVED = "removed"
            private const val MAX_ROWS = 1000L
            private const val MAX_LINK_TITLE_LENGTH = 200
        }
    }
