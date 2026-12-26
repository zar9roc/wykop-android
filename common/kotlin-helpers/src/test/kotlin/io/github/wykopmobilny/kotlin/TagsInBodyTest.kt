package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TagsInBodyTest {
    @Test
    fun `finds tags anywhere in the body as lowercase names`() {
        assertEquals(setOf("a", "b-c", "d2"), findTagsInBody("#A tekst #b-c\ndalej\n#d2 koniec"))
    }

    @Test
    fun `finds nsfw tag inside a longer comment`() {
        assertTrue("nsfw" in findTagsInBody("patrzcie na to #nsfw #heheszki"))
    }

    @Test
    fun `handles polish letters and upper case`() {
        assertEquals(setOf("żółć", "wojna"), findTagsInBody("#Żółć oraz #WOJNA"))
    }

    @Test
    fun `returns only tag names without hash or whitespace`() {
        assertEquals(setOf("tag"), findTagsInBody("  #tag  "))
    }

    @Test
    fun `ignores hash not preceded by whitespace`() {
        assertEquals(emptySet<String>(), findTagsInBody("abc#tag http://x.pl/#kotwica"))
    }

    @Test
    fun `body without tags gives empty set`() {
        assertEquals(emptySet<String>(), findTagsInBody("zwykly tekst"))
        assertEquals(emptySet<String>(), findTagsInBody(""))
    }
}
