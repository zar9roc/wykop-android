package io.github.wykopmobilny.ui.settings

import java.io.File

interface ProfileSettings {
    suspend fun load(): ProfileSettingsUi?

    suspend fun save(profile: ProfileSettingsUi): ProfileSettingsResult

    suspend fun uploadAvatar(
        file: File,
        mimeType: String?,
    ): ProfileSettingsResult

    suspend fun uploadBackground(
        file: File,
        mimeType: String?,
    ): ProfileSettingsResult
}

data class ProfileSettingsUi(
    val name: String,
    val gender: String,
    val canChangeGender: Boolean,
    val city: String,
    val website: String,
    val publicEmail: String,
    val about: String,
    val facebook: String,
    val twitter: String,
    val instagram: String,
)

sealed class ProfileSettingsResult {
    object Success : ProfileSettingsResult()

    data class Failure(
        val message: String?,
    ) : ProfileSettingsResult()
}
