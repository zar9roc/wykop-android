package io.github.wykopmobilny.ui.modules.notificationslist.notification

import dagger.Module
import dagger.Provides
import io.github.wykopmobilny.api.notifications.NotificationsApi
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi

@Module
class NotificationsListFragmentModule {
    @Provides
    fun providesNotificationsListPresenter(
        schedulers: Schedulers,
        notificationsApi: NotificationsApi,
        settingsApi: SettingsPreferencesApi,
    ) = NotificationsListPresenter(schedulers, notificationsApi, settingsApi)
}
