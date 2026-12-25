package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlainPreviewTest {
    @Test
    fun `html tags and markdown markers are removed`() {
        assertEquals(
            "Ala ma kota i psa #koty",
            "<b>Ala</b> ma **kota**<br />\n\n> i `psa` #koty".toPlainPreview(),
        )
    }

    @Test
    fun `markdown link keeps only its label`() {
        assertEquals(
            "zobacz to zrodlo teraz",
            "zobacz [to zrodlo](https://example.com/a?b=1) teraz".toPlainPreview(),
        )
    }

    @Test
    fun `long content is cut to limit with ellipsis`() {
        val preview = "a".repeat(300).toPlainPreview()
        assertEquals("a".repeat(120) + "…", preview)
    }

    @Test
    fun `short content is returned unchanged`() {
        assertEquals("krotki wpis", "  krotki   wpis ".toPlainPreview())
    }
}
