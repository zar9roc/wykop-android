package io.github.wykopmobilny.models.dataclass

import io.github.wykopmobilny.kotlin.ContentVisibility
import io.github.wykopmobilny.kotlin.decideThread

/**
 * Wiersz listy mieszanej wpisow i komentarzy. Komentarze ("najlepsze komentarze"
 * przy wpisie na listach, komentarze uzytkownika na profilu) sa osobnymi wierszami
 * adaptera renderowanymi tym samym szablonem co odpowiedzi pod wpisem - dzieki temu
 * lista czyta sie jak fragment dyskusji.
 */
sealed interface EntryListRow {
    data class EntryRow(
        val entry: Entry,
        val folded: List<EntryListRow> = emptyList(),
    ) : EntryListRow

    data class CommentRow(
        val comment: EntryComment,
    ) : EntryListRow

    /**
     * Komentarz znaleziska na liscie mieszanej (profil). [isReply] = odpowiedz w watku
     * (szablon odpowiedzi z wcieciem), inaczej komentarz glowny.
     */
    data class LinkCommentRow(
        val comment: LinkCommentV3Item,
        val isReply: Boolean,
        val folded: List<EntryListRow> = emptyList(),
    ) : EntryListRow

    /** Powiazane dodane do znaleziska [linkId] (profil > Znaleziska > Powiazane). */
    data class RelatedRow(
        val related: Related,
        val linkId: Long,
    ) : EntryListRow

    /** Wiersz list mieszanych wpis+znalezisko (MyWykop, profil > Akcje). */
    data class LinkRow(
        val entryLink: EntryLink,
        val folded: List<EntryListRow> = emptyList(),
    ) : EntryListRow
}

/** Wpis + jego komentarze jako kolejne wiersze listy. */
fun Entry.toRows(includeComments: Boolean): List<EntryListRow> =
    if (includeComments) {
        listOf(EntryListRow.EntryRow(this)) + comments.map(EntryListRow::CommentRow)
    } else {
        listOf(EntryListRow.EntryRow(this))
    }

/**
 * Regula watku na listach: zwiniety rodzic (wpis albo komentarz glowny znaleziska) chowa
 * pod soba swoje komentarze, ukryty znika razem z nimi. Watek komentarzy znaleziska
 * z odpowiedzia zalogowanego zostaje rozwiniety pod zwinietym rodzicem.
 */
fun List<EntryListRow>.applyThreadRule(ownNick: String? = null): List<EntryListRow> {
    val result = mutableListOf<EntryListRow>()
    var index = 0
    while (index < size) {
        val head = this[index]
        val children = subList(index + 1, size).takeWhile(head::isThreadHeadOf)
        index += 1 + children.size
        val visibility = head.visibility
        if (visibility == null) {
            result += head
            continue
        }
        val shown = children.filterNot { it.visibility == ContentVisibility.Hide }
        val thread =
            decideThread(
                rootVisibility = visibility,
                isRootRevealed = false,
                isManuallyCollapsed = false,
                isProtected =
                    ownNick != null &&
                        head is EntryListRow.LinkCommentRow &&
                        children.any { it is EntryListRow.LinkCommentRow && it.comment.author.nick == ownNick },
                isDetails = false,
            )
        when {
            thread.root == ContentVisibility.Hide -> Unit

            thread.repliesVisible -> {
                if (thread.root == ContentVisibility.Collapse && head is EntryListRow.LinkCommentRow) {
                    head.comment.visibility = ContentVisibility.Collapse
                }
                result += head
                result += shown
            }

            else -> result += head.withFolded(shown)
        }
    }
    return result
}

/** Wiersz po odslonieciu: on sam, a pod nim wiersze, ktore chowal. */
fun EntryListRow.unfolded(): List<EntryListRow> = listOf(withFolded(emptyList())) + folded

val EntryListRow.folded: List<EntryListRow>
    get() =
        when (this) {
            is EntryListRow.EntryRow -> folded
            is EntryListRow.LinkCommentRow -> folded
            is EntryListRow.LinkRow -> folded
            is EntryListRow.CommentRow, is EntryListRow.RelatedRow -> emptyList()
        }

private fun EntryListRow.withFolded(rows: List<EntryListRow>): EntryListRow =
    when (this) {
        is EntryListRow.EntryRow -> copy(folded = rows)
        is EntryListRow.LinkCommentRow -> copy(folded = rows)
        is EntryListRow.LinkRow -> copy(folded = rows)
        is EntryListRow.CommentRow, is EntryListRow.RelatedRow -> this
    }

private val EntryListRow.visibility: ContentVisibility?
    get() =
        when (this) {
            is EntryListRow.EntryRow -> entry.visibility
            is EntryListRow.CommentRow -> comment.visibility
            is EntryListRow.LinkCommentRow -> comment.visibility
            is EntryListRow.LinkRow -> entryLink.entry?.visibility
            is EntryListRow.RelatedRow -> null
        }

private fun EntryListRow.isThreadHeadOf(row: EntryListRow): Boolean =
    when (this) {
        is EntryListRow.EntryRow -> row is EntryListRow.CommentRow
        is EntryListRow.LinkRow -> entryLink.entry != null && row is EntryListRow.CommentRow
        is EntryListRow.LinkCommentRow -> !isReply && row is EntryListRow.LinkCommentRow && row.isReply
        is EntryListRow.CommentRow, is EntryListRow.RelatedRow -> false
    }
