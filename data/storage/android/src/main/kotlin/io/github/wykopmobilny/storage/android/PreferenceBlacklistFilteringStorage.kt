package io.github.wykopmobilny.storage.android

import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.data.storage.api.PreferenceEntity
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
            MutableStateFlow(storage.preferencesQueries.getPreference(KEY).executeAsOneOrNull() != false.toString())
        }

        override val enabled: StateFlow<Boolean>
            get() = state

        override fun setEnabled(value: Boolean) {
            state.value = value
            executor.execute {
                storage.preferencesQueries.insertOrReplace(PreferenceEntity(key = KEY, value_ = value.toString()))
            }
        }

        private companion object {
            const val KEY = "blacklist.filtering_enabled"
        }
    }
