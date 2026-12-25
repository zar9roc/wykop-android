package io.github.wykopmobilny.utils.api

fun groupIdToColorName(role: Int): String? =
    when (role) {
        0 -> "green"
        1 -> "orange"
        2 -> "burgundy"
        3 -> "purple"
        4 -> "red"
        5 -> "black"
        else -> null
    }
