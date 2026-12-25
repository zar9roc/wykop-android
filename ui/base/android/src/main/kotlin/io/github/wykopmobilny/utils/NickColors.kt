package io.github.wykopmobilny.utils

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.util.TypedValue
import androidx.annotation.ColorInt
import io.github.wykopmobilny.kotlin.NickColorPalette

fun Context.isNightTheme(): Boolean {
    val value = TypedValue()
    if (theme.resolveAttribute(androidx.appcompat.R.attr.isLightTheme, value, true) && value.type == TypedValue.TYPE_INT_BOOLEAN) {
        return value.data == 0
    }
    return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

@ColorInt
fun Context.nickColorInt(name: String?): Int? = paletteColorInt(NickColorPalette.hex(name, isNightTheme()))

@ColorInt
fun Context.themedHexColorInt(
    hex: String?,
    hexDark: String?,
): Int? = paletteColorInt((if (isNightTheme()) hexDark ?: hex else hex)?.let { "#" + it.removePrefix("#") })

private fun paletteColorInt(hex: String?): Int? = hex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
