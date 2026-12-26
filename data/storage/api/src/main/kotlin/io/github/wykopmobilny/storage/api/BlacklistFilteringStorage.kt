package io.github.wykopmobilny.storage.api

import io.github.wykopmobilny.kotlin.BlacklistMode
import kotlinx.coroutines.flow.StateFlow

interface BlacklistFilteringStorage {
    val mode: StateFlow<BlacklistMode>

    val lastVisibleMode: BlacklistMode?

    fun setMode(value: BlacklistMode)
}
