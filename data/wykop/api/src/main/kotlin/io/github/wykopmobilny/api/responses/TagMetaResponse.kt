package io.github.wykopmobilny.api.responses

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import io.github.wykopmobilny.api.responses.v3.user.UserShortResponseV3

@JsonClass(generateAdapter = true)
data class TagMetaResponse(
    @field:Json(name = "tag") val tag: String,
    @field:Json(name = "is_observed") var isObserved: Boolean,
    @field:Json(name = "is_blocked") var isBlocked: Boolean,
    @field:Json(name = "is_own") val isPersonal: Boolean,
    @field:Json(name = "description") val description: String?,
    @field:Json(name = "background") val background: String?,
    @field:Json(name = "can_edit") val canEdit: Boolean = false,
    @field:Json(name = "author") val author: UserShortResponseV3? = null,
)
