package io.github.wykopmobilny.utils.usermanager

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import io.github.aakira.napier.Napier
import io.github.wykopmobilny.api.endpoints.v3.ProfileV3RetrofitApi
import io.github.wykopmobilny.api.responses.LoginResponse
import io.github.wykopmobilny.debug.DiagnosticCheckpoint
import io.github.wykopmobilny.storage.api.JwtToken
import io.github.wykopmobilny.storage.api.JwtTokenStorage
import io.github.wykopmobilny.storage.api.LoggedUserInfo
import io.github.wykopmobilny.storage.api.UserInfoStorage
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.kotlin.AppScopes
import io.github.wykopmobilny.ui.dialogs.userNotLoggedInDialog
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * Odswieza goscinny (aplikacyjny) token JWT. Implementacja deleguje do domeny
 * (POST /v3/auth) - patrz provider w AppModule.
 */
fun interface GuestSessionRefresher {
    suspend fun refresh()
}

data class UserCredentials(
    val login: String,
    val avatarUrl: String,
    val backgroundUrl: String?,
    val userKey: String,
)

interface SimpleUserManagerApi {
    fun getUserCredentials(): UserCredentials?
}

interface UserManagerApi : SimpleUserManagerApi {
    suspend fun logoutUser()

    suspend fun saveCredentials(credentials: LoginResponse)

    suspend fun getJwtToken(): JwtToken?

    suspend fun isJwtAuthorized(): Boolean

    fun runIfLoggedIn(
        context: Context,
        callback: () -> Unit,
    )

    /** Dane zalogowanego uzytkownika na zywo - np. naglowek szuflady po zmianie awatara. */
    val credentialsChanges: Flow<UserCredentials?>

    /**
     * Awatar/tlo zapisujemy tylko przy logowaniu, a uzytkownik moze je potem zmienic na
     * stronie. Porownujemy z tym, co wlasnie przyszlo z serwera, i nadpisujemy przy roznicy.
     * Darmowe - wolane z odpowiedzi, ktora i tak pobralismy (np. wlasny profil).
     */
    fun syncOwnProfile(
        username: String,
        avatarUrl: String?,
        backgroundUrl: String?,
    )

    /** Raz na proces: GET /v3/profile i [syncOwnProfile]. Bledy polykane (to tylko odswiezenie). */
    fun refreshOwnProfileOnce()
}

fun UserManagerApi.isUserAuthorized() = getUserCredentials() != null

@Singleton
class UserManager
    @Inject
    constructor(
        private val userInfoStorage: UserInfoStorage,
        private val jwtTokenStorage: JwtTokenStorage,
        private val appScopes: AppScopes,
        private val guestSessionRefresher: GuestSessionRefresher,
        private val profileApiV3: ProfileV3RetrofitApi,
    ) : UserManagerApi {
        private val ownProfileRefreshed = AtomicBoolean(false)

        private val userInfo =
            userInfoStorage.loggedUser
                .stateIn(appScopes.applicationScope, SharingStarted.Eagerly, null)

        override suspend fun logoutUser() {
            userInfoStorage.updateLoggedUser(null)
            jwtTokenStorage.updateJwtToken(null)
            clearWebViewSession()
            userInfo.first { it == null }
            // Po wylogowaniu API v3 dziala w trybie goscia na tokenie aplikacyjnym -
            // ten ze startu procesu mogl juz wygasnac, wiec pobieramy swiezy.
            // Bledy sieci polykane w implementacji - wylogowanie nie moze na nich polec.
            guestSessionRefresher.refresh()
        }

        // Sesja wykop.pl zyje tez w cookies/localStorage WebView z ekranu logowania -
        // bez wyczyszczenia strona connect loguje ponownie bez pytania o haslo.
        private suspend fun clearWebViewSession() =
            withContext(Dispatchers.Main) {
                suspendCoroutine { continuation ->
                    CookieManager.getInstance().removeAllCookies {
                        CookieManager.getInstance().flush()
                        continuation.resume(Unit)
                    }
                }
                WebStorage.getInstance().deleteAllData()
            }

        override suspend fun saveCredentials(credentials: LoginResponse) {
            userInfoStorage.updateLoggedUser(
                value =
                    LoggedUserInfo(
                        id = credentials.profile.id,
                        userToken = credentials.userkey,
                        avatarUrl = credentials.profile.avatar,
                        backgroundUrl = credentials.profile.background,
                    ),
            )
        }

        override suspend fun getJwtToken(): JwtToken? = jwtTokenStorage.jwtToken.first()

        override suspend fun isJwtAuthorized(): Boolean = jwtTokenStorage.jwtToken.first() != null

        override fun getUserCredentials(): UserCredentials? = userInfo.value?.toCredentials()

        private fun LoggedUserInfo.toCredentials() =
            UserCredentials(
                login = id,
                avatarUrl = avatarUrl,
                backgroundUrl = backgroundUrl,
                userKey = userToken,
            )

        override val credentialsChanges: Flow<UserCredentials?> =
            userInfo.map { it?.toCredentials() }.distinctUntilChanged()

        override fun syncOwnProfile(
            username: String,
            avatarUrl: String?,
            backgroundUrl: String?,
        ) {
            appScopes.applicationScope.launch {
                val current = userInfoStorage.loggedUser.first() ?: return@launch
                // Tylko wlasny profil (login bez rozrozniania wielkosci liter).
                if (!current.id.equals(username, ignoreCase = true)) return@launch
                val newAvatar = avatarUrl.orEmpty()
                if (current.avatarUrl == newAvatar && current.backgroundUrl == backgroundUrl) return@launch
                userInfoStorage.updateLoggedUser(current.copy(avatarUrl = newAvatar, backgroundUrl = backgroundUrl))
                DiagnosticCheckpoint.log(
                    "OwnProfileSync",
                    "avatar changed=${current.avatarUrl != newAvatar}, background changed=${current.backgroundUrl != backgroundUrl}",
                )
            }
        }

        override fun refreshOwnProfileOnce() {
            if (!ownProfileRefreshed.compareAndSet(false, true)) return
            appScopes.applicationScope.launch {
                if (userInfoStorage.loggedUser.first() == null) return@launch
                runCatching { profileApiV3.getProfile().data }
                    .onSuccess { profile -> profile?.let { syncOwnProfile(it.username, it.avatar, it.background) } }
                    .onFailure {
                        // Nastepna proba przy kolejnym starcie procesu.
                        Napier.w("Own profile refresh failed", it)
                        ownProfileRefreshed.set(false)
                    }
            }
        }

        override fun runIfLoggedIn(
            context: Context,
            callback: () -> Unit,
        ) {
            appScopes.applicationScope.launch(Dispatchers.Main, start = CoroutineStart.UNDISPATCHED) {
                val isLoggedIn = jwtTokenStorage.jwtToken.first()
                if (isLoggedIn != null) {
                    callback.invoke()
                } else {
                    withContext(AppDispatchers.Main) {
                        userNotLoggedInDialog(context)?.show()
                    }
                }
            }
        }
    }
