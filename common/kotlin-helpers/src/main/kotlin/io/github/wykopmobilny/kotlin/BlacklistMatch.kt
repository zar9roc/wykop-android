package io.github.wykopmobilny.kotlin

data class BlacklistMatch(
    val tags: List<String>,
    val author: String?,
) {
    val reason: String
        get() = "Czarna lista: " + (tags.map { "#$it" } + listOfNotNull(author?.let { "autor @$it" })).joinToString(", ")

    val subject: String
        get() = (tags.map { "#$it" } + listOfNotNull(author?.let { "autor" })).joinToString(", ")
}

fun findBlacklistMatch(
    body: String?,
    authorNick: String?,
    blockedTags: Collection<String>,
    blockedUsers: Collection<String>,
): BlacklistMatch? {
    val tags =
        if (body.isNullOrEmpty() || blockedTags.isEmpty()) {
            emptyList()
        } else {
            val blockedLower = blockedTags.map { it.removePrefix("#").lowercase() }.toSet()
            findTagsInBody(body).filter { it in blockedLower }
        }
    val nick = authorNick?.removePrefix("@")?.takeIf { it.isNotEmpty() }
    val author = nick?.takeIf { candidate -> blockedUsers.any { it.removePrefix("@").equals(candidate, ignoreCase = true) } }
    return if (tags.isEmpty() && author == null) null else BlacklistMatch(tags = tags, author = author)
}
