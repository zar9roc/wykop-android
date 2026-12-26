package io.github.wykopmobilny.storage.android

import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.data.storage.api.PreferenceEntity
import io.github.wykopmobilny.kotlin.BlacklistMode
import io.github.wykopmobilny.kotlin.migrateBlacklistMode
import io.github.wykopmobilny.kotlin.parseBlacklistMode
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executor
import javax.inject.Inject

internal class PreferenceBlacklistFilteringStorage
    @Inject
    constructor(
        private val storage: AppStorage,
        private val executor: Executor,
    ) : BlacklistFilteringStorage {
        private val state by lazy {
            MutableStateFlow(
                parseBlacklistMode(read(KEY_MODE))
                    ?: migrateBlacklistMode(serverFilteringEnabled = read(KEY_LEGACY_ENABLED) != false.toString()),
            )
        }

        private val lastVisible by lazy { MutableStateFlow(parseBlacklistMode(read(KEY_LAST_VISIBLE_MODE))) }

        override val mode: StateFlow<BlacklistMode>
            get() = state

        override val lastVisibleMode: BlacklistMode?
            get() = state.value.takeIf { it != BlacklistMode.Hide } ?: lastVisible.value

        override fun setMode(value: BlacklistMode) {
            if (value != BlacklistMode.Hide) lastVisible.value = value
            state.value = value
            executor.execute {
                write(KEY_MODE, value)
                if (value != BlacklistMode.Hide) write(KEY_LAST_VISIBLE_MODE, value)
            }
        }

        private fun read(key: String) = storage.preferencesQueries.getPreference(key).executeAsOneOrNull()

        private fun write(
            key: String,
            value: BlacklistMode,
        ) = storage.preferencesQueries.insertOrReplace(PreferenceEntity(key = key, value_ = value.name.lowercase()))

        private companion object {
            const val KEY_LEGACY_ENABLED = "blacklist.filtering_enabled"
            const val KEY_MODE = "blacklist.mode"
            const val KEY_LAST_VISIBLE_MODE = "blacklist.last_visible_mode"
        }
    }
