package io.github.wykopmobilny.utils.linkhandler.linkparser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DeepLinkParsersTest {
    @Test
    fun `link id is read from every url shape`() {
        listOf(
            "https://wykop.pl/link/8069291",
            "https://wykop.pl/link/8069291/",
            "https://www.wykop.pl/link/8069291/chinczycy-zbudowali-most",
            "https://www.wykop.pl/link/8069291/#comment-139880875",
            "https://www.wykop.pl/link/8069291#comment-139880875",
            "https://wykop.pl/link/8069291/slug#comment-139880875",
            "https://wykop.pl/link/8069291?utm_source=x",
            "https://wykop.pl/link/8069291/slug/komentarz/139880875/",
        ).forEach { url -> assertEquals(8069291L, LinkParser.getLinkId(url), url) }
        assertNull(LinkParser.getLinkId("https://wykop.pl/link/"))
        assertNull(LinkParser.getLinkId("https://wykop.pl/tag/link"))
    }

    @Test
    fun `link comment id is read from anchor and path`() {
        listOf(
            "https://www.wykop.pl/link/8069291/#comment-139880875",
            "https://www.wykop.pl/link/8069291#comment-139880875",
            "https://wykop.pl/link/8069291/slug#comment-139880875",
            "https://wykop.pl/link/8069291/slug/#comment-139880875",
            "https://wykop.pl/link/8069291/slug/komentarz/139880875/",
            "https://wykop.pl/link/8069291/slug/komentarz/139880875",
        ).forEach { url -> assertEquals(139880875L, LinkParser.getLinkCommentId(url), url) }
        assertNull(LinkParser.getLinkCommentId("https://wykop.pl/link/8069291/slug"))
        assertNull(LinkParser.getLinkCommentId("https://wykop.pl/link/8069291/"))
    }

    @Test
    fun `entry id and comment id are read from every url shape`() {
        listOf(
            "https://wykop.pl/wpis/88621277",
            "https://wykop.pl/wpis/88621277/",
            "https://www.wykop.pl/wpis/88621277/slug",
            "https://www.wykop.pl/wpis/88621277/#comment-297797701",
            "https://www.wykop.pl/wpis/88621277#comment-297797701",
            "https://wykop.pl/wpis/88621277/slug/strona/448#297797701",
        ).forEach { url -> assertEquals(88621277L, EntryLinkParser.getEntryId(url), url) }
        listOf(
            "https://www.wykop.pl/wpis/88621277/#comment-297797701",
            "https://www.wykop.pl/wpis/88621277#comment-297797701",
            "https://wykop.pl/wpis/88621277/slug#comment-297797701",
            "https://wykop.pl/wpis/88621277/slug/komentarz/297797701/",
            "https://wykop.pl/wpis/88621277/slug/strona/448#297797701",
        ).forEach { url -> assertEquals(297797701L, EntryLinkParser.getEntryCommentId(url), url) }
        assertNull(EntryLinkParser.getEntryCommentId("https://wykop.pl/wpis/88621277/slug"))
        assertEquals(448, EntryLinkParser.getEntryPage("https://wykop.pl/wpis/88621277/slug/strona/448#297797701"))
    }
}
