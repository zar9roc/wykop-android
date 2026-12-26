package io.github.wykopmobilny.storage.api

import kotlinx.coroutines.flow.StateFlow

interface BlacklistFilteringStorage {
    val enabled: StateFlow<Boolean>

    fun setEnabled(value: Boolean)
}
