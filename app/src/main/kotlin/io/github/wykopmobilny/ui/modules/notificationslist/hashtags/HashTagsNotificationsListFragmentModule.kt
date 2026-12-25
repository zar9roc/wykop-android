package io.github.wykopmobilny.ui.modules.notificationslist.hashtags

import dagger.Module
import dagger.Provides
import io.github.wykopmobilny.api.notifications.NotificationsApi
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi

@Module
class HashTagsNotificationsListFragmentModule {
    @Provides
    fun providesHashTagsNotificationsListPresenter(
        schedulers: Schedulers,
        notificationsApi: NotificationsApi,
        settingsApi: SettingsPreferencesApi,
    ) = HashTagsNotificationsListPresenter(schedulers, notificationsApi, settingsApi)
}
