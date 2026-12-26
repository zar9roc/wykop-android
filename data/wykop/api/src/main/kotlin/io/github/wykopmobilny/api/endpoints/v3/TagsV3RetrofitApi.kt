package io.github.wykopmobilny.api.endpoints.v3

import io.github.wykopmobilny.api.responses.v3.common.WykopApiResponseV3
import io.github.wykopmobilny.api.responses.v3.entries.EntryResponseV3
import io.github.wykopmobilny.api.responses.v3.links.LinkResponseV3
import io.github.wykopmobilny.api.responses.v3.observed.ObservedItemV3
import io.github.wykopmobilny.api.responses.v3.tags.TagDetailsResponseV3
import io.github.wykopmobilny.api.responses.v3.tags.TagNotificationsResponseV3
import io.github.wykopmobilny.api.responses.v3.user.UserShortResponseV3
import io.github.wykopmobilny.api.requests.v3.tags.TagNotificationsRequestV3
import io.github.wykopmobilny.api.requests.v3.tags.UpdateTagRequestV3
import io.github.wykopmobilny.api.requests.v3.common.WykopApiRequestV3
import io.github.wykopmobilny.api.requests.v3.blacklist.BlacklistTagRequestV3
import retrofit2.http.Body
import retrofit2.Response
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface TagsV3RetrofitApi {
    @AnonymousWhenUnfiltered
    @GET("v3/tags/{tagName}/stream")
    suspend fun getTagEntries(
        @Path("tagName") tagName: String,
        @Query("page") page: String? = null,
        @Query("sort") sort: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("multimedia") multimedia: Boolean? = null,
        @Query("type") type: String = "entry",
    ): WykopApiResponseV3<List<EntryResponseV3>>

    @AnonymousWhenUnfiltered
    @GET("v3/tags/{tagName}/stream")
    suspend fun getTagLinks(
        @Path("tagName") tagName: String,
        @Query("page") page: String? = null,
        @Query("sort") sort: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("multimedia") multimedia: Boolean? = null,
        @Query("type") type: String = "link",
    ): WykopApiResponseV3<List<LinkResponseV3>>

    @GET("v3/tags/{tagName}/stream")
    suspend fun getTagStream(
        @Path("tagName") tagName: String,
        @Query("type") type: String,
        @Query("page") page: String? = null,
        @Query("sort") sort: String? = null,
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null,
        @Query("multimedia") multimedia: Boolean? = null,
    ): WykopApiResponseV3<List<ObservedItemV3>>

    @GET("v3/tags/{tagName}")
    suspend fun getTagDetails(
        @Path("tagName") tagName: String,
    ): WykopApiResponseV3<TagDetailsResponseV3>

    // Endpointy stanu zwracaja 204 bez body - deklaracja typu z body konczy sie
    // KotlinNullPointerException z Retrofita (nullability suspend fun jest ignorowana).
    @POST("v3/observed/tags/{tagName}")
    suspend fun observeTag(
        @Path("tagName") tagName: String,
    ): Response<Unit>

    @DELETE("v3/observed/tags/{tagName}")
    suspend fun unobserveTag(
        @Path("tagName") tagName: String,
    ): Response<Unit>

    // Blokada tagu: sciezka /tags/{tag} zwraca 405 (spec klamie) - dziala kolekcja
    // POST /tags z body {data:{tag}}. Odblokowanie dziala per-tag (DELETE /tags/{tag}).
    @POST("v3/settings/blacklists/tags")
    suspend fun blockTag(
        @Body request: WykopApiRequestV3<BlacklistTagRequestV3>,
    ): Response<Unit>

    @DELETE("v3/settings/blacklists/tags/{tag}")
    suspend fun unblockTag(
        @Path("tag") tag: String,
    ): Response<Unit>

    @PUT("v3/tags/{tagName}")
    suspend fun updateTag(
        @Path("tagName") tagName: String,
        @Body request: WykopApiRequestV3<UpdateTagRequestV3>,
    ): Response<Unit>

    @GET("v3/tags/{tagName}/users")
    suspend fun getTagUsers(
        @Path("tagName") tagName: String,
    ): WykopApiResponseV3<List<UserShortResponseV3>>

    @POST("v3/tags/{tagName}/users/{username}")
    suspend fun addTagUser(
        @Path("tagName") tagName: String,
        @Path("username") username: String,
    ): Response<Unit>

    @DELETE("v3/tags/{tagName}/users/{username}")
    suspend fun removeTagUser(
        @Path("tagName") tagName: String,
        @Path("username") username: String,
    ): Response<Unit>

    @GET("v3/tags/{tagName}/pinned")
    suspend fun getTagPinned(
        @Path("tagName") tagName: String,
    ): WykopApiResponseV3<List<ObservedItemV3>>

    @DELETE("v3/tags/{tagName}/unpin/{resource}/{id}")
    suspend fun unpinFromTag(
        @Path("tagName") tagName: String,
        @Path("resource") resource: String,
        @Path("id") id: Long,
    ): Response<Unit>

    @GET("v3/tags/{tagName}/notifications")
    suspend fun getTagNotifications(
        @Path("tagName") tagName: String,
    ): WykopApiResponseV3<TagNotificationsResponseV3>

    @PUT("v3/tags/{tagName}/notifications")
    suspend fun setTagNotifications(
        @Path("tagName") tagName: String,
        @Body request: WykopApiRequestV3<TagNotificationsRequestV3>,
    ): Response<Unit>
}
