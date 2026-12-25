package io.github.wykopmobilny.models.dataclass

data class TagStream(
    val items: List<EntryLink>,
    val nextPage: String? = null,
)
