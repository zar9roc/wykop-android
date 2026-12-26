package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BlacklistMatchTest {
    @Test
    fun `no match when nothing is blocked`() {
        assertNull(findBlacklistMatch("tekst #polityka", "janek", emptySet(), emptySet()))
    }

    @Test
    fun `finds blocked tags inside a longer body`() {
        val match = findBlacklistMatch("Jakis tekst #polityka i jeszcze\n#heheszki koniec #inne", "janek", setOf("polityka", "heheszki"), emptySet())

        assertEquals(BlacklistMatch(tags = listOf("polityka", "heheszki"), author = null), match)
        assertEquals("Czarna lista: #polityka, #heheszki", match?.reason)
    }

    @Test
    fun `tag match ignores case and handles polish letters`() {
        val match = findBlacklistMatch("#Żółć #WOJNA", null, setOf("żółć", "Wojna"), emptySet())

        assertEquals(listOf("żółć", "wojna"), match?.tags)
    }

    @Test
    fun `tag must be a whole tag and start after whitespace`() {
        assertNull(findBlacklistMatch("#polityka2 abc#polityka http://x.pl/#polityka", null, setOf("polityka"), emptySet()))
    }

    @Test
    fun `blocked tags stored with hash prefix still match`() {
        assertEquals(listOf("nsfw"), findBlacklistMatch("#nsfw", null, setOf("#nsfw"), emptySet())?.tags)
    }

    @Test
    fun `finds blocked author ignoring case and at prefix`() {
        val match = findBlacklistMatch("bez tagow", "@Jan-Kowalski", emptySet(), setOf("jan-kowalski"))

        assertEquals(BlacklistMatch(tags = emptyList(), author = "Jan-Kowalski"), match)
        assertEquals("Czarna lista: autor @Jan-Kowalski", match?.reason)
    }

    @Test
    fun `reports both tags and author`() {
        val match = findBlacklistMatch("#a tekst", "ktos", setOf("a"), setOf("ktos"))

        assertEquals("Czarna lista: #a, autor @ktos", match?.reason)
    }

    @Test
    fun `null or empty body and author give no match`() {
        assertNull(findBlacklistMatch(null, null, setOf("a"), setOf("ktos")))
        assertNull(findBlacklistMatch("", "", setOf("a"), setOf("ktos")))
    }
}
