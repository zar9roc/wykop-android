package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NickColorPaletteTest {
    @AfterEach
    fun tearDown() {
        NickColorPalette.reset()
    }

    @Test
    fun `black is black by day and white by night`() {
        assertEquals("#000000", NickColorPalette.hex("black", isDark = false))
        assertEquals("#ffffff", NickColorPalette.hex("black", isDark = true))
    }

    @Test
    fun `fallback covers every config color with night variant`() {
        assertEquals("#990000", NickColorPalette.hex("burgundy", isDark = false))
        assertEquals("#bb1111", NickColorPalette.hex("burgundy", isDark = true))
        assertEquals("#593787", NickColorPalette.hex("purple", isDark = false))
        assertEquals("#694797", NickColorPalette.hex("purple", isDark = true))
        assertEquals("#d81e04", NickColorPalette.hex("red", isDark = true))
        assertEquals("#339933", NickColorPalette.hex("green", isDark = false))
        assertEquals("#ff5917", NickColorPalette.hex("orange", isDark = true))
    }

    @Test
    fun `unknown or missing name has no color`() {
        assertNull(NickColorPalette.hex("pink", isDark = false))
        assertNull(NickColorPalette.hex(null, isDark = true))
    }

    @Test
    fun `config overrides fallback and keeps missing names`() {
        NickColorPalette.apply(
            mapOf(
                "black" to NickColorPalette.Hex(light = "111111", dark = "eeeeee"),
                "pink" to NickColorPalette.Hex(light = "ff00ff", dark = "ff88ff"),
            ),
        )

        assertEquals("#eeeeee", NickColorPalette.hex("black", isDark = true))
        assertEquals("#ff88ff", NickColorPalette.hex("pink", isDark = true))
        assertEquals("#bb1111", NickColorPalette.hex("burgundy", isDark = true))
    }
}
