package io.github.wykopmobilny.domain.settings

internal enum class FontSize {
    VerySmall,
    Small,
    Normal,
    Large,
    VeryLarge,
}

internal enum class LinkImagePosition {
    Left,
    Right,
    Top,
    Bottom,
}

/** Jasnosc tekstu w motywie AMOLED (procent bieli glownego tekstu). */
internal enum class AmoledTextBrightness {
    Full,
    Normal,
    Dimmed,
    Dim,
}
