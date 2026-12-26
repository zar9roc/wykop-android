package io.github.wykopmobilny.storage.api

import io.github.wykopmobilny.data.storage.api.AppStorage

interface Storages {
    fun sessionStorage(): SessionStorage

    fun userInfoStorage(): UserInfoStorage

    fun jwtTokenStorage(): JwtTokenStorage

    fun bearerTokenStorage(): BearerTokenStorage

    fun blacklistFilteringStorage(): BlacklistFilteringStorage

    fun storage(): AppStorage
}
