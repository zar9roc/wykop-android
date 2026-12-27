package io.github.wykopmobilny.wykop.remote

import dagger.BindsInstance
import dagger.Component
import io.github.wykopmobilny.api.WykopApi
import io.github.wykopmobilny.storage.api.BearerTokenStorage
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import io.github.wykopmobilny.storage.api.JwtTokenStorage
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient

@Component(modules = [WykopModule::class])
interface WykopComponent : WykopApi {
    fun httpCache(): Cache

    @Component.Factory
    interface Factory {
        fun create(
            @BindsInstance okHttpClient: OkHttpClient,
            @BindsInstance @BaseUrl
            baseUrl: String,
            @BindsInstance @AppKey
            appKey: () -> String,
            @BindsInstance @SigningInterceptor
            signingInterceptor: Interceptor,
            @BindsInstance jwtTokenStorage: JwtTokenStorage,
            @BindsInstance bearerTokenStorage: BearerTokenStorage,
            @BindsInstance guestTokenRefresher: GuestTokenRefresher,
            @BindsInstance blacklistFilteringStorage: BlacklistFilteringStorage,
            @BindsInstance cache: Cache,
            @BindsInstance @IsDebug
            isDebug: Boolean,
            @BindsInstance @DebugNetworkInterceptor
            debugNetworkInterceptor: Interceptor?,
        ): WykopComponent
    }
}
