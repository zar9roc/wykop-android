package io.github.wykopmobilny.api.responses.v3.user

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ProfileSettingsResponseV3(
    @field:Json(name = "username") val username: String?,
    @field:Json(name = "gender") val gender: String?,
    @field:Json(name = "avatar") val avatar: String?,
    @field:Json(name = "background") val background: String?,
    @field:Json(name = "name") val name: String?,
    @field:Json(name = "city") val city: String?,
    @field:Json(name = "website") val website: String?,
    @field:Json(name = "about") val about: String?,
    @field:Json(name = "public_email") val publicEmail: String?,
    @field:Json(name = "social_media") val socialMedia: UserSocialMediaResponseV3?,
    @field:Json(name = "can_change_gender") val canChangeGender: Boolean?,
)
