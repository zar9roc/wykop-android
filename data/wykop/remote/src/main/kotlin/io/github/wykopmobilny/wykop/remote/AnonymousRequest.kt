package io.github.wykopmobilny.wykop.remote

import io.github.wykopmobilny.api.endpoints.v3.AnonymousWhenUnfiltered
import io.github.wykopmobilny.kotlin.BlacklistMode
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import okhttp3.Request
import retrofit2.Invocation

internal object AnonymousRequest

internal fun Request.shouldGoAnonymous(filtering: BlacklistFilteringStorage): Boolean =
    filtering.mode.value != BlacklistMode.Hide &&
        tag(Invocation::class.java)?.method()?.isAnnotationPresent(AnonymousWhenUnfiltered::class.java) == true

internal val Request.isAnonymous: Boolean
    get() = tag(AnonymousRequest::class.java) != null
