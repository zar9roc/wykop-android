package io.github.wykopmobilny.models.dataclass

import io.github.wykopmobilny.kotlin.BlockReason
import io.github.wykopmobilny.kotlin.ContentVisibility
import io.github.wykopmobilny.utils.toPrettyDate
import kotlinx.datetime.Instant

class Entry(
    val id: Long,
    val author: Author,
    var body: String,
    val fullDate: Instant,
    var isVoted: Boolean,
    var isFavorite: Boolean,
    var survey: Survey?,
    var embed: Embed?,
    var voteCount: Int,
    val commentsCount: Int,
    val comments: MutableList<EntryComment>,
    val app: String?,
    val violationUrl: String?,
    var isNsfw: Boolean = false,
    var visibility: ContentVisibility = ContentVisibility.Show,
    var blockReason: BlockReason? = null,
    val isDeleted: Boolean = false,
    var collapsed: Boolean = true,
    val isCommentingPossible: Boolean,
    // Czy zalogowany obserwuje dyskusje (mutowalne - toggle z menu wpisu).
    var isObservedDiscussion: Boolean = false,
    // Wszystkie zalaczniki (do 4 zdjec + embed). Gdy jest ich wiecej niz jeden,
    // WykopEmbedView pokazuje galerie zamiast samego [embed].
    var attachments: List<Embed> = emptyList(),
    // Uprawnienia zalogowanego z API v3 - backend sam uwzglednia autorstwo.
    // Menu pokazuje edycje/usuwanie tylko przy true (null = brak uprawnienia).
    val editable: Boolean? = null,
    val deletable: Boolean? = null,
) {
    val isBlocked: Boolean
        get() = visibility != ContentVisibility.Show

    override fun equals(other: Any?): Boolean =
        if (other !is Entry) {
            false
        } else {
            (other.hashCode() == hashCode())
        }

    override fun hashCode(): Int = (id + author.group + body.length).hashCode()

    val url: String
        get() = "https://www.wykop.pl/wpis/$id"

    val date: String
        get() = this.fullDate.toPrettyDate()
}
