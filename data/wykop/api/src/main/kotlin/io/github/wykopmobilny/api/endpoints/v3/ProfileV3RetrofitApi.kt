package io.github.wykopmobilny.api.endpoints.v3

import io.github.wykopmobilny.api.responses.v3.common.WykopApiResponseV3
import io.github.wykopmobilny.api.responses.v3.entries.EntryResponseV3
import io.github.wykopmobilny.api.responses.v3.links.LinkResponseV3
import io.github.wykopmobilny.api.responses.v3.observed.ObservedItemV3
import io.github.wykopmobilny.api.responses.v3.profile.BadgeResponseV3
import io.github.wykopmobilny.api.responses.v3.tags.ShortTagResponseV3
import io.github.wykopmobilny.api.responses.v3.user.ProfileSettingsResponseV3
import io.github.wykopmobilny.api.responses.v3.user.UserFullResponseV3
import io.github.wykopmobilny.api.responses.v3.user.UserShortResponseV3
import io.github.wykopmobilny.api.requests.v3.common.WykopApiRequestV3
import io.github.wykopmobilny.api.requests.v3.blacklist.BlacklistUserRequestV3
import io.github.wykopmobilny.api.requests.v3.profile.UpdateProfileSettingsRequestV3
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ProfileV3RetrofitApi {
    @GET("v3/profile")
    suspend fun getProfile(): WykopApiResponseV3<UserFullResponseV3>

    @GET("v3/profile/short")
    suspend fun getProfileShort(): WykopApiResponseV3<UserShortResponseV3>

    @GET("v3/profile/users/{username}")
    suspend fun getUserProfile(
        @Path("username") username: String,
    ): WykopApiResponseV3<UserFullResponseV3>

    @GET("v3/profile/users/{username}/short")
    suspend fun getUserProfileShort(
        @Path("username") username: String,
    ): WykopApiResponseV3<UserShortResponseV3>

    @AnonymousWhenUnfiltered
    @GET("v3/profile/users/{username}/entries/added")
    suspend fun getUserEntriesAdded(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<EntryResponseV3>>

    @GET("v3/profile/users/{username}/entries/voted")
    suspend fun getUserEntriesVoted(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<EntryResponseV3>>

    @AnonymousWhenUnfiltered
    @GET("v3/profile/users/{username}/entries/commented")
    suspend fun getUserEntriesCommented(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<EntryResponseV3>>

    @AnonymousWhenUnfiltered
    @GET("v3/profile/users/{username}/links/added")
    suspend fun getUserLinksAdded(
        @Path("username") username: String,
        @Query("page") page: String? = null,
    ): WykopApiResponseV3<List<LinkResponseV3>>

    @AnonymousWhenUnfiltered
    @GET("v3/profile/users/{username}/links/published")
    suspend fun getUserLinksPublished(
        @Path("username") username: String,
        @Query("page") page: String? = null,
    ): WykopApiResponseV3<List<LinkResponseV3>>

    @GET("v3/profile/users/{username}/links/up")
    suspend fun getUserLinksUp(
        @Path("username") username: String,
        @Query("page") page: String? = null,
    ): WykopApiResponseV3<List<LinkResponseV3>>

    @GET("v3/profile/users/{username}/links/down")
    suspend fun getUserLinksDown(
        @Path("username") username: String,
        @Query("page") page: String? = null,
    ): WykopApiResponseV3<List<LinkResponseV3>>

    @AnonymousWhenUnfiltered
    @GET("v3/profile/users/{username}/links/commented")
    // Znaleziska z komentarzami uzytkownika w comments.items (LinkWithComments).
    suspend fun getUserLinksCommented(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<LinkResponseV3>>

    @AnonymousWhenUnfiltered
    @GET("v3/profile/users/{username}/links/related")
    // Znaleziska z powiazanymi dodanymi przez uzytkownika w related.items (LinkWithRelated).
    suspend fun getUserLinksRelated(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<LinkResponseV3>>

    // Mieszana treść: wpisy (resource="entry") + znaleziska (resource="link").
    // Spec OpenAPI kłamie deklarując tu wyłącznie Entry - stąd ObservedItemV3
    // z dyskryminatorem "resource" (ten sam wzorzec co /v3/links i observed).
    @AnonymousWhenUnfiltered
    @GET("v3/profile/users/{username}/actions")
    suspend fun getUserActions(
        @Path("username") username: String,
        @Query("page") page: Int = 1,
    ): WykopApiResponseV3<List<ObservedItemV3>>

    @GET("v3/profile/users/{username}/badges")
    suspend fun getUserBadges(
        @Path("username") username: String,
    ): WykopApiResponseV3<List<BadgeResponseV3>>

    // Wariant "/observed/tags/menu" ze specy nie istnieje na serwerze
    // (404 "No route found") - dziala goly "/observed/tags".
    @GET("v3/profile/users/{username}/observed/tags")
    suspend fun getObservedTagsMenu(
        @Path("username") username: String,
    ): WykopApiResponseV3<List<ShortTagResponseV3>>

    @GET("v3/profile/users/{username}/observed/tags")
    suspend fun getObservedTags(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<ShortTagResponseV3>>

    @GET("v3/profile/users/{username}/tags")
    suspend fun getUserTags(
        @Path("username") username: String,
    ): WykopApiResponseV3<List<ShortTagResponseV3>>

    @GET("v3/profile/users/{username}/observed/users/followers")
    suspend fun getFollowers(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<UserShortResponseV3>>

    @GET("v3/profile/users/{username}/observed/users/following")
    suspend fun getFollowing(
        @Path("username") username: String,
        @Query("page") page: Int,
    ): WykopApiResponseV3<List<UserShortResponseV3>>

    // Obserwowanie odpowiada pustym body (201/204) - WykopApiResponseV3<Unit>? konczyl
    // sie bledem mimo udanej operacji (dialog bledu + nieodswiezony stan na profilu).
    // Response<Unit> + jawne sprawdzenie kodu, jak przy blockUser.
    @POST("v3/observed/users/{username}")
    suspend fun observeUser(
        @Path("username") username: String,
    ): Response<Unit>

    @DELETE("v3/observed/users/{username}")
    suspend fun unobserveUser(
        @Path("username") username: String,
    ): Response<Unit>

    // Blokada uzytkownika: sciezka /users/{username} zwraca 405 (spec klamie) -
    // dziala kolekcja POST /users z body {data:{username}}. Puste body 201/204 →
    // Response<Unit> (WykopApiResponseV3<Unit> wywalalby parsing).
    @POST("v3/settings/blacklists/users")
    suspend fun blockUser(
        @Body request: WykopApiRequestV3<BlacklistUserRequestV3>,
    ): Response<Unit>

    @DELETE("v3/settings/blacklists/users/{username}")
    suspend fun unblockUser(
        @Path("username") username: String,
    ): Response<Unit>

    @GET("v3/settings/profile")
    suspend fun getProfileSettings(): WykopApiResponseV3<ProfileSettingsResponseV3>

    @PUT("v3/settings/profile")
    suspend fun updateProfileSettings(
        @Body request: WykopApiRequestV3<UpdateProfileSettingsRequestV3>,
    ): Response<Unit>

    @Multipart
    @POST("v3/settings/profile/avatar")
    suspend fun uploadAvatar(
        @Part file: MultipartBody.Part,
    ): Response<Unit>

    @Multipart
    @POST("v3/settings/profile/background")
    suspend fun uploadBackground(
        @Part file: MultipartBody.Part,
    ): Response<Unit>
}
