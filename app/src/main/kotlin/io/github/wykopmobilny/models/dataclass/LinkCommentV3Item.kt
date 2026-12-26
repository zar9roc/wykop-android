package io.github.wykopmobilny.models.dataclass

import io.github.wykopmobilny.api.responses.v3.links.LinkCommentResponseV3
import io.github.wykopmobilny.kotlin.BlockReason
import io.github.wykopmobilny.kotlin.ContentVisibility
import io.github.wykopmobilny.utils.toPrettyDate
import kotlinx.datetime.Instant

class LinkCommentV3Item(
    val response: LinkCommentResponseV3,
    val linkId: Long,
    val author: Author,
    var embed: Embed?,
    var body: String?,
    var isCollapsed: Boolean = false,
    var isParentCollapsed: Boolean = false,
    var childCommentCount: Int = 0,
    var isNsfw: Boolean = false,
    var visibility: ContentVisibility = ContentVisibility.Show,
    var blockReason: BlockReason? = null,
) {
    val id: Long get() = response.id
    val isBlocked: Boolean get() = visibility != ContentVisibility.Show
    val parentId: Long? get() = response.parentId
    val deletedReason: String? get() = response.deleted
    val slug: String? get() = response.slug

    // Uprawnienia zalogowanego z API v3 (backend uwzglednia autorstwo); null = brak uprawnienia.
    val editable: Boolean? get() = response.editable
    val deletable: Boolean? get() = response.deletable
    var voteCountPlus: Int = response.votes.up
    var voteCountMinus: Int = response.votes.down
    var voteCount: Int = voteCountPlus - voteCountMinus
    var userVote: Int = response.voted ?: 0
    val app: String? get() = response.device
    val fullDate: Instant get() = response.createdAt
    val canVote: Boolean = true
    val favorite: Boolean = false

    // v3 nie zwraca violation_url - adres strony komentarza; zgłoszenie idzie
    // przez WebView z sesją (ReportWebViewActivity).
    val violationUrl: String? get() = url
    val url: String get() = "https://www.wykop.pl/link/$linkId/#comment-$id"

    val date: String
        get() = fullDate.toPrettyDate()
}
