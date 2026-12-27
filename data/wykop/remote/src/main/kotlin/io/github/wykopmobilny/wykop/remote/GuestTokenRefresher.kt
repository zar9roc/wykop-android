package io.github.wykopmobilny.wykop.remote

fun interface GuestTokenRefresher {
    suspend fun refresh()
}
