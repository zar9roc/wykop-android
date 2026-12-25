package io.github.wykopmobilny.utils.linkhandler.linkparser

object LinkParser {
    private val linkId = Regex("/link/(\\d+)")
    private val anchorCommentId = Regex("#comment-(\\d+)")
    private val pathCommentId = Regex("/komentarz/(\\d+)")

    fun getLinkId(url: String): Long? = linkId.find(url)?.groupValues?.get(1)?.toLongOrNull()

    // Kotwica #comment-{id} albo format sciezkowy ze strony: /link/{id}/{slug}/komentarz/{commentId}/
    fun getLinkCommentId(url: String): Long? =
        (anchorCommentId.find(url) ?: pathCommentId.find(url))?.groupValues?.get(1)?.toLongOrNull()
}
