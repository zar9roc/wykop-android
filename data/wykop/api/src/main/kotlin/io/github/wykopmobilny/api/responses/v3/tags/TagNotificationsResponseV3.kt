package io.github.wykopmobilny.api.responses.v3.tags

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TagNotificationsResponseV3(
    @field:Json(name = "notifications") val notifications: String?,
)
