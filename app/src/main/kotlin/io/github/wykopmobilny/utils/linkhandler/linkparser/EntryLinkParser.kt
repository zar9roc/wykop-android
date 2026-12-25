package io.github.wykopmobilny.utils.linkhandler.linkparser

object EntryLinkParser {
    private val entryId = Regex("/wpis/(\\d+)")
    private val anchorCommentId = Regex("#comment-(\\d+)")
    private val pathCommentId = Regex("/komentarz/(\\d+)")

    fun getEntryId(url: String): Long? = entryId.find(url)?.groupValues?.get(1)?.toLongOrNull()

    fun getEntryCommentId(url: String): Long? {
        // Kotwica #comment-{id} albo format sciezkowy ze strony: /wpis/{id}/{slug}/komentarz/{commentId}/
        (anchorCommentId.find(url) ?: pathCommentId.find(url))?.let { return it.groupValues[1].toLongOrNull() }
        // Format z powiadomien: goly fragment #<commentId>
        // (np. /wpis/57976055/slug/strona/448#297797701)
        if (url.contains("#")) {
            return url.substringAfterLast("#").toLongOrNull()
        }
        return null
    }

    // Numer strony komentarzy z URL-a (/wpis/{id}/{slug}/strona/{NNN}) - pozwala
    // ekranowi wpisu startowac od wlasciwej strony zamiast ladowac wszystkie.
    fun getEntryPage(url: String): Int? {
        if (url.contains("/strona/")) {
            return url
                .substringAfter("/strona/")
                .substringBefore("/")
                .substringBefore("#")
                .toIntOrNull()
        }
        return null
    }
}
