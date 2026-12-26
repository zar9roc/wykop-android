package io.github.wykopmobilny.api.requests.v3.tags

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class UpdateTagRequestV3(
    @field:Json(name = "description") val description: String?,
    @field:Json(name = "photo") val photo: String? = null,
)

@JsonClass(generateAdapter = true)
data class TagNotificationsRequestV3(
    @field:Json(name = "notifications") val notifications: String,
)
