package io.github.wykopmobilny.domain.settings.di

import dagger.Binds
import dagger.Module
import io.github.wykopmobilny.domain.settings.EditProfileSettings
import io.github.wykopmobilny.domain.settings.GetAppearancePreferencesQuery
import io.github.wykopmobilny.domain.settings.GetGeneralPreferencesQuery
import io.github.wykopmobilny.ui.settings.GetAppearancePreferences
import io.github.wykopmobilny.ui.settings.GetGeneralPreferences
import io.github.wykopmobilny.ui.settings.ProfileSettings

@Module
internal abstract class SettingsModule {
    @Binds
    abstract fun generalPreferences(impl: GetGeneralPreferencesQuery): GetGeneralPreferences

    @Binds
    abstract fun appearancePreferences(impl: GetAppearancePreferencesQuery): GetAppearancePreferences

    @Binds
    abstract fun profileSettings(impl: EditProfileSettings): ProfileSettings
}
