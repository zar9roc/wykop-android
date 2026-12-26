package io.github.wykopmobilny.kotlin

private val tagsInBodyRegex = "(^|\\s)#([\\p{L}\\d_-]+)".toRegex(RegexOption.IGNORE_CASE)

fun findTagsInBody(body: String): Set<String> =
    tagsInBodyRegex
        .findAll(body)
        .map { it.groupValues[2].lowercase() }
        .toSet()
