package io.github.wykopmobilny.api.tag

import io.github.wykopmobilny.api.requests.v3.blacklist.BlacklistTagRequestV3
import io.github.wykopmobilny.api.requests.v3.common.WykopApiRequestV3
import io.github.wykopmobilny.api.ErrorBodyParserV3
import io.github.wykopmobilny.api.UserTokenRefresher
import io.github.wykopmobilny.api.WykopImageFile
import io.github.wykopmobilny.api.endpoints.v3.MediaV3RetrofitApi
import io.github.wykopmobilny.api.endpoints.v3.ProfileV3RetrofitApi
import io.github.wykopmobilny.api.endpoints.v3.TagsV3RetrofitApi
import io.github.wykopmobilny.api.errorhandler.ErrorHandlerTransformerV3
import io.github.wykopmobilny.api.errorhandler.WykopExceptionParser
import io.github.wykopmobilny.api.errorhandler.toReadableMessage
import io.github.wykopmobilny.api.exceptions.handleMediaUpload
import io.github.wykopmobilny.api.requests.v3.tags.TagNotificationsRequestV3
import io.github.wykopmobilny.api.requests.v3.tags.UpdateTagRequestV3
import io.github.wykopmobilny.api.responses.v3.observed.ObservedItemV3
import io.github.wykopmobilny.api.responses.v3.tags.TagNotificationsResponseV3
import io.github.wykopmobilny.api.responses.v3.user.UserShortResponseV3
import io.github.wykopmobilny.models.mapper.apiv3.AuthorMapperV3
import io.github.wykopmobilny.api.filters.OWMContentFilter
import io.github.wykopmobilny.api.responses.ObserveStateResponse
import io.github.wykopmobilny.api.responses.ObservedTagResponse
import io.github.wykopmobilny.api.responses.TagMetaResponse
import io.github.wykopmobilny.api.responses.v3.tags.TagDetailsResponseV3
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.models.dataclass.EntryLink
import io.github.wykopmobilny.models.dataclass.TagEntries
import io.github.wykopmobilny.models.dataclass.TagLinks
import io.github.wykopmobilny.models.dataclass.TagStream
import io.github.wykopmobilny.models.mapper.apiv3.filterEntryV3
import io.github.wykopmobilny.models.mapper.apiv3.filterLinkV3
import io.github.wykopmobilny.models.mapper.apiv3.toEntryLink
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.reactivex.Completable
import io.reactivex.Single
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.rx2.rxCompletable
import kotlinx.coroutines.rx2.rxSingle
import retrofit2.HttpException
import retrofit2.Response
import javax.inject.Inject

class TagRepository
    @Inject
    constructor(
        private val tagsApiV3: TagsV3RetrofitApi,
        private val mediaApiV3: MediaV3RetrofitApi,
        private val profileApiV3: ProfileV3RetrofitApi,
        private val userTokenRefresher: UserTokenRefresher,
        private val owmContentFilter: OWMContentFilter,
        private val appStorage: AppStorage,
        private val userManager: UserManagerApi,
        private val errorBodyParser: ErrorBodyParserV3,
    ) : TagApi {
        override fun getTagEntries(
            tag: String,
            page: String?,
            sort: String?,
            year: Int?,
            month: Int?,
            multimedia: Boolean,
        ) = rxSingle { tagsApiV3.getTagEntries(tag, page, sort, year, month, multimedia.takeIf { it }) }
            .retryWhen(userTokenRefresher)
            .map { response ->
                TagEntries(
                    entries = response.data.orEmpty().map { it.filterEntryV3(owmContentFilter) },
                    nextPage = response.pagination?.next,
                )
            }

        override fun getTagLinks(
            tag: String,
            page: String?,
            sort: String?,
            year: Int?,
            month: Int?,
            multimedia: Boolean,
        ) = rxSingle { tagsApiV3.getTagLinks(tag, page, sort, year, month, multimedia.takeIf { it }) }
            .retryWhen(userTokenRefresher)
            .map { response ->
                TagLinks(
                    entries = response.data.orEmpty().map { it.filterLinkV3(owmContentFilter) },
                    nextPage = response.pagination?.next,
                )
            }

        override fun getTagStream(
            tag: String,
            type: String,
            page: String?,
            sort: String?,
            year: Int?,
            month: Int?,
            multimedia: Boolean,
        ) = rxSingle { tagsApiV3.getTagStream(tag, type, page, sort, year, month, multimedia.takeIf { it }) }
            .retryWhen(userTokenRefresher)
            .map { response ->
                TagStream(
                    items = response.data.orEmpty().map { it.toEntryLink(owmContentFilter) },
                    nextPage = response.pagination?.next,
                )
            }

        override fun getTagDetails(tag: String): Single<TagMetaResponse> =
            rxSingle { tagsApiV3.getTagDetails(tag) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<TagDetailsResponseV3>(errorBodyParser))
                .map { details ->
                    TagMetaResponse(
                        tag = details.name,
                        isObserved = details.follow ?: false,
                        isBlocked = details.blacklist ?: false,
                        isPersonal = details.personal ?: false,
                        description = details.description,
                        background = details.media?.photo?.url,
                        canEdit = details.editable ?: false,
                        author = details.author,
                    )
                }

        override fun getObservedTags(): Single<List<ObservedTagResponse>> {
            val username =
                userManager.getUserCredentials()?.login
                    ?: return Single.just(emptyList())
            return rxSingle { profileApiV3.getObservedTagsMenu(username) }
                .retryWhen(userTokenRefresher)
                .map { response ->
                    response.data.orEmpty().map { tag ->
                        ObservedTagResponse(tag = tag.name)
                    }
                }
        }

        override fun observe(tag: String) =
            rxSingle { tagsApiV3.observeTag(tag).requireStateChanged() }
                .retryWhen(userTokenRefresher)
                .map { ObserveStateResponse(isObserved = true, isBlocked = false) }

        override fun unobserve(tag: String) =
            rxSingle { tagsApiV3.unobserveTag(tag).requireStateChanged() }
                .retryWhen(userTokenRefresher)
                .map { ObserveStateResponse(isObserved = false, isBlocked = false) }

        override fun block(tag: String) =
            rxSingle {
                tagsApiV3
                    .blockTag(WykopApiRequestV3(BlacklistTagRequestV3(tag = tag.removePrefix("#"))))
                    .requireStateChanged()
            }.retryWhen(userTokenRefresher)
                .map {
                    appStorage.blacklistQueries.insertOrReplaceTag(tag.removePrefix("#"))
                    ObserveStateResponse(isObserved = false, isBlocked = true)
                }

        override fun unblock(tag: String) =
            rxSingle { tagsApiV3.unblockTag(tag).requireStateChanged() }
                .retryWhen(userTokenRefresher)
                .map {
                    appStorage.blacklistQueries.deleteTag(tag.removePrefix("#"))
                    ObserveStateResponse(isObserved = false, isBlocked = false)
                }

        override fun updateTagDescription(
            tag: String,
            description: String,
        ) = stateChange { tagsApiV3.updateTag(tag, WykopApiRequestV3(UpdateTagRequestV3(description = description))) }

        override fun updateTagPhoto(
            tag: String,
            description: String?,
            photo: WykopImageFile,
        ) = stateChange {
            val uploaded =
                handleMediaUpload {
                    mediaApiV3.uploadPhoto(photo.getFileMultipartForV3(), TAG_PHOTO_UPLOAD_TYPE)
                }
            val key = uploaded.key ?: error("Brak klucza zdjęcia w odpowiedzi serwera")
            tagsApiV3.updateTag(tag, WykopApiRequestV3(UpdateTagRequestV3(description = description, photo = key)))
        }

        override fun getTagUsers(tag: String): Single<List<Author>> =
            rxSingle { tagsApiV3.getTagUsers(tag) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<List<UserShortResponseV3>>(errorBodyParser))
                .map { users -> users.map(AuthorMapperV3::map) }

        override fun addTagUser(
            tag: String,
            username: String,
        ) = stateChange { tagsApiV3.addTagUser(tag, username) }

        override fun removeTagUser(
            tag: String,
            username: String,
        ) = stateChange { tagsApiV3.removeTagUser(tag, username) }

        override fun getTagPinned(tag: String): Single<List<EntryLink>> =
            rxSingle { tagsApiV3.getTagPinned(tag) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<List<ObservedItemV3>>(errorBodyParser))
                .map { items -> items.map { it.toEntryLink(owmContentFilter) } }

        override fun unpinFromTag(
            tag: String,
            resource: String,
            id: Long,
        ) = stateChange { tagsApiV3.unpinFromTag(tag, resource, id) }

        override fun getTagNotifications(tag: String): Single<String> =
            rxSingle { tagsApiV3.getTagNotifications(tag) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<TagNotificationsResponseV3>(errorBodyParser))
                .map { it.notifications ?: TAG_NOTIFICATIONS_ALL }

        override fun setTagNotifications(
            tag: String,
            mode: String,
        ) = stateChange { tagsApiV3.setTagNotifications(tag, WykopApiRequestV3(TagNotificationsRequestV3(mode))) }

        private fun stateChange(block: suspend () -> Response<Unit>): Completable =
            rxCompletable {
                val response = block()
                if (!response.isSuccessful) throw HttpException(response)
            }.retryWhen(userTokenRefresher)
                .onErrorResumeNext { Completable.error(readableError(it)) }

        private fun readableError(throwable: Throwable): Throwable {
            val errorBody = (throwable as? HttpException)?.response()?.errorBody() ?: return throwable
            val parsed = runCatching { runBlocking { errorBodyParser.parse(errorBody) } }.getOrNull()
            val details = parsed?.error ?: return throwable
            return WykopExceptionParser.WykopApiException(code = parsed.code, message = details.toReadableMessage())
        }

        companion object {
            const val TAG_PHOTO_UPLOAD_TYPE = "settings"
            const val TAG_NOTIFICATIONS_ALL = "all"
            const val TAG_NOTIFICATIONS_ONLY_AUTHOR = "only_author"
            const val PINNED_RESOURCE_ENTRY = "entry"
            const val PINNED_RESOURCE_LINK = "link"
        }
    }

// 409 = stan juz osiagniety (np. tag juz obserwowany po rozjechaniu sie UI) -
// traktujemy jak sukces, zeby przycisk moc sie zsynchronizowac.
private fun Response<Unit>.requireStateChanged() {
    if (!isSuccessful && code() != 409) throw HttpException(this)
}
