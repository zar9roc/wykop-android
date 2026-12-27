package io.github.wykopmobilny

import dagger.android.AndroidInjector
import dagger.android.support.DaggerApplication
import io.github.wykopmobilny.di.DaggerTestAppComponent
import io.github.wykopmobilny.domain.login.ConnectConfig
import io.github.wykopmobilny.fakes.FakeCookieProvider
import io.github.wykopmobilny.storage.android.DaggerStoragesComponent
import io.github.wykopmobilny.storage.android.StoragesComponent
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.wykop.remote.GuestTokenRefresher
import kotlinx.coroutines.asExecutor
import kotlinx.datetime.Clock
import okhttp3.Cache

internal class TestApp : WykopApp() {
    val cookieProvider = FakeCookieProvider()

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun applicationInjector(): AndroidInjector<out DaggerApplication> =
        DaggerTestAppComponent
            .factory()
            .create(
                instance = this,
                okHttpClient = okHttpClient,
                wykop = wykopApi,
                patrons = patrons,
                storages = storages,
                settingsInterop = domainComponent.settingsApiInterop(),
            )

    override val wykopApi by lazy {
        daggerWykop().create(
            okHttpClient = okHttpClient,
            baseUrl = "http://localhost:8000",
            appKey = { "fixture-app-key" },
            signingInterceptor = { it.proceed(it.request()) },
            jwtTokenStorage = storages.jwtTokenStorage(),
            bearerTokenStorage = storages.bearerTokenStorage(),
            guestTokenRefresher = GuestTokenRefresher { refreshGuestSession() },
            blacklistFilteringStorage = storages.blacklistFilteringStorage(),
            cache = Cache(cacheDir.resolve("tests/okhttp-cache"), maxSize = 10 * 1024 * 1024L),
            isDebug = true,
            debugNetworkInterceptor = null,
        )
    }
    override val patrons by lazy {
        daggerPatrons().create(
            okHttpClient = okHttpClient,
            baseUrl = "http://localhost:8000",
        )
    }

    public override val storages: StoragesComponent by lazy {
        DaggerStoragesComponent.factory().create(
            context = this,
            dbName = null,
            executor = AppDispatchers.IO.asExecutor(),
        )
    }

    override val domainComponent by lazy {
        daggerDomain().create(
            appScopes = this,
            connectConfig = { ConnectConfig("http://localhost:8000/Login/Connect") },
            clock = Clock.System,
            storages = storages,
            wykop = wykopApi,
            framework = framework,
            applicationCache = applicationCache,
            appConfig = appConfig,
            work = work,
            notifications = notifications,
        )
    }

    companion object {
        lateinit var instance: TestApp
    }
}
