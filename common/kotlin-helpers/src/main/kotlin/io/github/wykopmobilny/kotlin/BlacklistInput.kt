package io.github.wykopmobilny.kotlin

private val domainRegex = Regex("^([\\p{L}\\p{N}]([\\p{L}\\p{N}-]{0,61}[\\p{L}\\p{N}])?\\.)+\\p{L}{2,}$")
private val schemeRegex = Regex("^[a-z][a-z0-9+.-]*://")

fun blacklistNameKey(raw: String): String =
    raw
        .trim()
        .removePrefix("@")
        .removePrefix("#")
        .trim()
        .lowercase()

fun isOnBlacklist(
    name: String,
    blocked: Collection<String>,
): Boolean {
    val key = blacklistNameKey(name)
    return key.isNotEmpty() && blocked.any { blacklistNameKey(it) == key }
}

fun shouldOfferTypedBlacklistName(
    typed: String,
    suggestions: Collection<String>,
): Boolean = !isOnBlacklist(typed, suggestions)

fun normalizeBlacklistDomain(raw: String): String? {
    val host =
        raw
            .trim()
            .lowercase()
            .replace(schemeRegex, "")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
            .substringBefore(':')
            .removePrefix("www.")
            .trimEnd('.')
    return host.takeIf { it.length <= 253 && domainRegex.matches(it) }
}
