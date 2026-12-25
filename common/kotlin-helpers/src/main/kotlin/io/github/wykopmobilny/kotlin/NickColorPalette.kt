package io.github.wykopmobilny.kotlin

object NickColorPalette {
    data class Hex(
        val light: String,
        val dark: String,
    )

    private val fallback =
        mapOf(
            "black" to Hex(light = "000000", dark = "ffffff"),
            "burgundy" to Hex(light = "990000", dark = "bb1111"),
            "green" to Hex(light = "339933", dark = "339933"),
            "orange" to Hex(light = "ff5917", dark = "ff5917"),
            "purple" to Hex(light = "593787", dark = "694797"),
            "red" to Hex(light = "d81e04", dark = "d81e04"),
        )

    @Volatile
    private var colors: Map<String, Hex> = fallback

    fun apply(newColors: Map<String, Hex>) {
        if (newColors.isNotEmpty()) {
            colors = fallback + newColors
        }
    }

    fun reset() {
        colors = fallback
    }

    fun hex(
        name: String?,
        isDark: Boolean,
    ): String? {
        val hex = colors[name] ?: return null
        return "#" + (if (isDark) hex.dark else hex.light).removePrefix("#")
    }
}
