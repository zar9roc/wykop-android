package io.github.wykopmobilny.api.requests.v3.profile

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class UpdateProfileSettingsRequestV3(
    @field:Json(name = "name") val name: String,
    @field:Json(name = "gender") val gender: String?,
    @field:Json(name = "city") val city: String,
    @field:Json(name = "website") val website: String,
    @field:Json(name = "public_email") val publicEmail: String,
    @field:Json(name = "about") val about: String,
    @field:Json(name = "facebook") val facebook: String,
    @field:Json(name = "twitter") val twitter: String,
    @field:Json(name = "instagram") val instagram: String,
)
