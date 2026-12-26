package io.github.wykopmobilny.domain.settings

import io.github.aakira.napier.Napier
import io.github.wykopmobilny.api.ErrorBodyParserV3
import io.github.wykopmobilny.api.endpoints.v3.ProfileV3RetrofitApi
import io.github.wykopmobilny.api.requests.v3.common.WykopApiRequestV3
import io.github.wykopmobilny.api.requests.v3.profile.UpdateProfileSettingsRequestV3
import io.github.wykopmobilny.storage.api.UserInfoStorage
import io.github.wykopmobilny.ui.settings.ProfileSettings
import io.github.wykopmobilny.ui.settings.ProfileSettingsResult
import io.github.wykopmobilny.ui.settings.ProfileSettingsUi
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import javax.inject.Inject

class EditProfileSettings
    @Inject
    internal constructor(
        private val profileV3Api: ProfileV3RetrofitApi,
        private val errorBodyParser: ErrorBodyParserV3,
        private val userInfoStorage: UserInfoStorage,
    ) : ProfileSettings {
        override suspend fun load(): ProfileSettingsUi? =
            try {
                profileV3Api.getProfileSettings().data?.let { profile ->
                    ProfileSettingsUi(
                        name = profile.name.orEmpty(),
                        gender = profile.gender.orEmpty(),
                        canChangeGender = profile.canChangeGender != false,
                        city = profile.city.orEmpty(),
                        website = profile.website.orEmpty(),
                        publicEmail = profile.publicEmail.orEmpty(),
                        about = profile.about.orEmpty(),
                        facebook = profile.socialMedia?.facebook.orEmpty(),
                        twitter = profile.socialMedia?.twitter.orEmpty(),
                        instagram = profile.socialMedia?.instagram.orEmpty(),
                    )
                }
            } catch (e: HttpException) {
                Napier.i("Profile settings fetch failed with HTTP ${e.code()}")
                null
            } catch (e: IOException) {
                Napier.i("Profile settings fetch failed due to network error", e)
                null
            }

        override suspend fun save(profile: ProfileSettingsUi) =
            request {
                profileV3Api.updateProfileSettings(
                    WykopApiRequestV3(
                        data =
                            UpdateProfileSettingsRequestV3(
                                name = profile.name,
                                gender = profile.gender.takeIf { it.isNotEmpty() },
                                city = profile.city,
                                website = profile.website,
                                publicEmail = profile.publicEmail,
                                about = profile.about,
                                facebook = profile.facebook,
                                twitter = profile.twitter,
                                instagram = profile.instagram,
                            ),
                    ),
                )
            }

        override suspend fun uploadAvatar(
            file: File,
            mimeType: String?,
        ) = upload { profileV3Api.uploadAvatar(file.toPart(mimeType)) }

        override suspend fun uploadBackground(
            file: File,
            mimeType: String?,
        ) = upload { profileV3Api.uploadBackground(file.toPart(mimeType)) }

        private suspend fun upload(call: suspend () -> Response<Unit>): ProfileSettingsResult {
            val result = request(call)
            if (result is ProfileSettingsResult.Success) refreshOwnProfile()
            return result
        }

        private suspend fun refreshOwnProfile() {
            try {
                val profile = profileV3Api.getProfile().data ?: return
                val current = userInfoStorage.loggedUser.first() ?: return
                if (!current.id.equals(profile.username, ignoreCase = true)) return
                userInfoStorage.updateLoggedUser(
                    current.copy(avatarUrl = profile.avatar.orEmpty(), backgroundUrl = profile.background),
                )
            } catch (e: HttpException) {
                Napier.i("Own profile refresh failed with HTTP ${e.code()}")
            } catch (e: IOException) {
                Napier.i("Own profile refresh failed due to network error", e)
            }
        }

        private suspend fun request(call: suspend () -> Response<Unit>): ProfileSettingsResult =
            try {
                val response = call()
                if (response.isSuccessful) {
                    ProfileSettingsResult.Success
                } else {
                    Napier.i("Profile settings update failed with HTTP ${response.code()}")
                    ProfileSettingsResult.Failure(response.errorMessage())
                }
            } catch (e: HttpException) {
                Napier.i("Profile settings update failed with HTTP ${e.code()}")
                ProfileSettingsResult.Failure(null)
            } catch (e: IOException) {
                Napier.i("Profile settings update failed due to network error", e)
                ProfileSettingsResult.Failure(null)
            }

        private suspend fun Response<Unit>.errorMessage(): String? {
            val error = errorBody()?.let { errorBodyParser.parse(it) }?.error ?: return null
            val details =
                error.data
                    .orEmpty()
                    .entries
                    .joinToString { (field, codes) -> "$field: ${codes.joinToString()}" }
            return listOf(error.message, details).filter { it.isNotBlank() }.joinToString(separator = "\n").takeIf { it.isNotBlank() }
        }

        private fun File.toPart(mimeType: String?) =
            MultipartBody.Part.createFormData("file", name, asRequestBody(mimeType?.toMediaTypeOrNull()))
    }
