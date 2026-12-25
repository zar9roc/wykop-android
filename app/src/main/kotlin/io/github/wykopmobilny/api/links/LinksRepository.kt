package io.github.wykopmobilny.api.links

import io.github.wykopmobilny.api.ErrorBodyParserV3
import io.github.wykopmobilny.api.UserTokenRefresher
import io.github.wykopmobilny.api.PhotoSource
import io.github.wykopmobilny.api.WykopImageFile
import io.github.wykopmobilny.api.endpoints.LinksRetrofitApi
import io.github.wykopmobilny.api.endpoints.v3.requireSuccessful
import io.github.wykopmobilny.api.entries.allowImageOnly
import io.github.wykopmobilny.api.errorhandler.ErrorHandlerTransformerV3
import io.github.wykopmobilny.api.exceptions.handleMediaUpload
import io.github.wykopmobilny.api.filters.OWMContentFilter
import io.github.wykopmobilny.api.requests.v3.common.WykopApiRequestV3
import io.github.wykopmobilny.api.requests.v3.entries.CreateUpdateCommentRequestV3
import io.github.wykopmobilny.api.resolveAttachments
import io.github.wykopmobilny.api.requests.v3.links.AddRelatedRequestV3
import io.github.wykopmobilny.api.responses.v3.links.LinkCommentResponseV3
import retrofit2.HttpException
import io.github.wykopmobilny.api.responses.v3.links.LinkResponseV3
import io.github.wykopmobilny.api.responses.v3.links.LinkVoterResponseV3
import io.github.wykopmobilny.api.responses.v3.links.RelatedResponseV3
import io.github.wykopmobilny.api.responses.v3.observed.ObservedItemV3
import io.github.wykopmobilny.models.dataclass.LinkVoteResponsePublishModel
import io.github.wykopmobilny.models.mapper.apiv3.filterLinkV3
import io.github.wykopmobilny.models.mapper.apiv3.filterLinksV3
import io.reactivex.subjects.PublishSubject
import kotlinx.coroutines.rx2.rxSingle
import javax.inject.Inject
import javax.inject.Singleton

// Etykiety powodow zakopu z GET /links/{id}/upvotes/down -> legacy id (1-5)
// uzywane przez DownvoterViewHolder (0 = nieznany, bez etykiety).
private fun String?.toBuryReasonId(): Int =
    when (this) {
        "duplicate" -> 1
        "spam" -> 2
        "fake_info" -> 3
        "wrong_content" -> 4
        "unsuitable_content" -> 5
        else -> 0
    }

@Singleton
class LinksRepository
    @Inject
    constructor(
        private val linksApi: LinksRetrofitApi,
        private val linksApiV3: io.github.wykopmobilny.api.endpoints.v3.LinksV3RetrofitApi,
        private val mediaApiV3: io.github.wykopmobilny.api.endpoints.v3.MediaV3RetrofitApi,
        private val favouritesApiV3: io.github.wykopmobilny.api.endpoints.v3.FavouritesV3RetrofitApi,
        private val userTokenRefresher: UserTokenRefresher,
        private val owmContentFilter: OWMContentFilter,
        private val errorBodyParser: ErrorBodyParserV3,
    ) : LinksApi {
        override val voteRemoveSubject = PublishSubject.create<LinkVoteResponsePublishModel>()
        override val digSubject = PublishSubject.create<LinkVoteResponsePublishModel>()
        override val burySubject = PublishSubject.create<LinkVoteResponsePublishModel>()

        override fun getPromoted(page: String?) =
            rxSingle { linksApiV3.getLinks(page = page, type = "homepage", sort = "newest") }
                .retryWhen(userTokenRefresher)
                .map { response ->
                    response.data.orEmpty().filterLinksV3(owmContentFilter, response.pagination)
                }

        override fun getUpcoming(
            page: String?,
            sortBy: String,
        ) = rxSingle { linksApiV3.getLinks(page = page, type = "upcoming", sort = sortBy) }
            .retryWhen(userTokenRefresher)
            .map { response ->
                response.data.orEmpty().filterLinksV3(owmContentFilter, response.pagination)
            }

        override fun getObserved(page: String?) =
            rxSingle { favouritesApiV3.getFavourites(page) }
                .retryWhen(userTokenRefresher)
                .map { response ->
                    val links =
                        response.data
                            .orEmpty()
                            .filterIsInstance<ObservedItemV3.LinkItem>()
                            .map { it.link }
                    links.filterLinksV3(owmContentFilter, response.pagination)
                }

        override fun getLinkComments(
            linkId: Long,
            sortBy: String,
        ) = rxSingle { linksApiV3.getLinkComments(linkId, sortBy) }
            .retryWhen(userTokenRefresher)
            .compose(ErrorHandlerTransformerV3<List<LinkCommentResponseV3>>(errorBodyParser))
            .map { comments ->
                comments.map { commentResponse ->
                    io.github.wykopmobilny.models.mapper.apiv3.LinkCommentMapperV3.map(
                        commentResponse,
                        owmContentFilter,
                        linkId,
                    )
                }
            }.map { list ->
                list.forEach { comment ->
                    if (
                        comment.parentId == null || comment.id == comment.parentId
                    ) {
                        comment.childCommentCount = list.filter { item -> comment.id == item.parentId }.size - 1
                    }
                }
                list
            }

        override fun getLink(linkId: Long) =
            rxSingle { linksApiV3.getLink(linkId) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<LinkResponseV3>(errorBodyParser))
                .map { link ->
                    link.filterLinkV3(owmContentFilter)
                }

        override fun commentVoteUp(
            linkId: Long,
            commentId: Long,
        ) = rxSingle {
            val response = linksApiV3.voteComment(linkId, commentId, "up")
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun commentVoteDown(
            linkId: Long,
            commentId: Long,
        ) = rxSingle {
            val response = linksApiV3.voteComment(linkId, commentId, "down")
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun relatedVoteUp(
            linkId: Long,
            relatedId: Int,
        ) = rxSingle {
            val response = linksApiV3.voteRelated(linkId, relatedId.toLong(), "up")
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun relatedVoteDown(
            linkId: Long,
            relatedId: Int,
        ) = rxSingle {
            val response = linksApiV3.voteRelated(linkId, relatedId.toLong(), "down")
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun commentVoteCancel(
            linkId: Long,
            commentId: Long,
        ) = rxSingle {
            val response = linksApiV3.removeCommentVote(linkId, commentId)
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun voteUp(
            linkId: Long,
            notifyPublisher: Boolean,
        ) = rxSingle {
            val response = linksApiV3.voteUp(linkId)
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }
            .doOnSuccess {
                if (notifyPublisher) {
                    digSubject.onNext(LinkVoteResponsePublishModel(linkId, "dig"))
                }
            }

        override fun voteDown(
            linkId: Long,
            reason: Int,
            notifyPublisher: Boolean,
        ) = rxSingle {
            val response = linksApiV3.voteDown(linkId, reason)
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }
            .doOnSuccess {
                if (notifyPublisher) {
                    burySubject.onNext(LinkVoteResponsePublishModel(linkId, "bury"))
                }
            }

        override fun voteRemove(
            linkId: Long,
            notifyPublisher: Boolean,
        ) = rxSingle {
            val response = linksApiV3.removeVote(linkId)
            if (!response.isSuccessful) throw HttpException(response)
        }.retryWhen(userTokenRefresher)
            .map { }
            .doOnSuccess {
                if (notifyPublisher) {
                    voteRemoveSubject.onNext(LinkVoteResponsePublishModel(linkId, null))
                }
            }

        override fun commentAdd(
            body: String,
            embed: String?,
            plus18: Boolean,
            linkId: Long,
            embedUrl: String?,
        ) = rxSingle {
            // "embed" (historyczna nazwa) = URL z inputu obrazka - zdjecie albo link
            // medialny; embedUrl = dedykowany slot na link (YouTube itp.).
            val media = mediaApiV3.resolveAttachments(photoUrl = embed, embedUrl = embedUrl)
            linksApiV3.addLinkComment(
                linkId,
                WykopApiRequestV3(
                    CreateUpdateCommentRequestV3(
                        content = body,
                        photo = media.photoKey,
                        embed = media.embedKey,
                        adult = plus18,
                    ),
                ),
            )
        }.retryWhen(userTokenRefresher)
            .compose(ErrorHandlerTransformerV3<LinkCommentResponseV3>(errorBodyParser))
            .map { commentV3 ->
                io.github.wykopmobilny.models.mapper.apiv3.LinkCommentMapperV3.map(
                    commentV3,
                    owmContentFilter,
                    linkId,
                )
            }

        override fun relatedAdd(
            title: String,
            url: String,
            plus18: Boolean,
            linkId: Long,
        ) = rxSingle {
            linksApiV3.addRelated(
                linkId,
                WykopApiRequestV3(
                    AddRelatedRequestV3(
                        title = title,
                        url = url,
                        adult = plus18,
                    ),
                ),
            )
            Unit
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun commentAdd(
            body: String,
            plus18: Boolean,
            inputStream: WykopImageFile,
            linkId: Long,
            embedUrl: String?,
        ) = rxSingle {
            val media = mediaApiV3.resolveAttachments(photoKey = uploadPhotoAndGetKey(inputStream), embedUrl = embedUrl)

            linksApiV3.addLinkComment(
                linkId,
                WykopApiRequestV3(
                    CreateUpdateCommentRequestV3(
                        content = body.allowImageOnly(),
                        photo = media.photoKey,
                        embed = media.embedKey,
                        adult = plus18,
                    ),
                ),
            )
        }.retryWhen(userTokenRefresher)
            .compose(ErrorHandlerTransformerV3<LinkCommentResponseV3>(errorBodyParser))
            .map { commentV3 ->
                io.github.wykopmobilny.models.mapper.apiv3.LinkCommentMapperV3.map(
                    commentV3,
                    owmContentFilter,
                    linkId,
                )
            }

        override fun commentAdd(
            body: String,
            embed: String?,
            plus18: Boolean,
            linkId: Long,
            linkComment: Long,
            embedUrl: String?,
        ) = rxSingle {
            val media = mediaApiV3.resolveAttachments(photoUrl = embed, embedUrl = embedUrl)
            // linkComment = id komentarza otwierajacego watek - odpowiedz musi trafic
            // pod niego, inaczej API tworzy kolejny komentarz glowny.
            linksApiV3.addLinkCommentReply(
                linkId,
                linkComment,
                WykopApiRequestV3(
                    CreateUpdateCommentRequestV3(
                        content = body,
                        photo = media.photoKey,
                        embed = media.embedKey,
                        adult = plus18,
                    ),
                ),
            )
        }.retryWhen(userTokenRefresher)
            .compose(ErrorHandlerTransformerV3<LinkCommentResponseV3>(errorBodyParser))
            .map { commentV3 ->
                io.github.wykopmobilny.models.mapper.apiv3.LinkCommentMapperV3.map(
                    commentV3,
                    owmContentFilter,
                    linkId,
                )
            }

        override fun commentAdd(
            body: String,
            plus18: Boolean,
            inputStream: WykopImageFile,
            linkId: Long,
            linkComment: Long,
            embedUrl: String?,
        ) = rxSingle {
            val media = mediaApiV3.resolveAttachments(photoKey = uploadPhotoAndGetKey(inputStream), embedUrl = embedUrl)

            linksApiV3.addLinkCommentReply(
                linkId,
                linkComment,
                WykopApiRequestV3(
                    CreateUpdateCommentRequestV3(
                        content = body.allowImageOnly(),
                        photo = media.photoKey,
                        embed = media.embedKey,
                        adult = plus18,
                    ),
                ),
            )
        }.retryWhen(userTokenRefresher)
            .compose(ErrorHandlerTransformerV3<LinkCommentResponseV3>(errorBodyParser))
            .map { commentV3 ->
                io.github.wykopmobilny.models.mapper.apiv3.LinkCommentMapperV3.map(
                    commentV3,
                    owmContentFilter,
                    linkId,
                )
            }

        override fun commentEdit(
            body: String,
            linkId: Long,
            commentId: Long,
            photos: List<PhotoSource>,
            plus18: Boolean,
            embedUrl: String?,
        ) = rxSingle {
            val media =
                when (val photo = photos.firstOrNull()) {
                    is PhotoSource.File ->
                        mediaApiV3.resolveAttachments(photoKey = uploadPhotoAndGetKey(photo.file), embedUrl = embedUrl)
                    is PhotoSource.Url -> mediaApiV3.resolveAttachments(photoUrl = photo.url, embedUrl = embedUrl)
                    null -> mediaApiV3.resolveAttachments(embedUrl = embedUrl)
                }
            linksApiV3.editLinkComment(
                linkId,
                commentId,
                WykopApiRequestV3(
                    CreateUpdateCommentRequestV3(
                        content = if (media.photoKey != null) body.allowImageOnly() else body,
                        photo = media.photoKey,
                        embed = media.embedKey,
                        adult = plus18,
                    ),
                ),
            )
            Unit
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun commentDelete(
            linkId: Long,
            commentId: Long,
        ) = rxSingle {
            // 204 No Content - patrz requireSuccessful (Response<Unit> zamiast body).
            linksApiV3.deleteLinkComment(linkId, commentId).requireSuccessful()
        }.retryWhen(userTokenRefresher)
            .map { }

        override fun getDownvoters(linkId: Long) =
            rxSingle { linksApiV3.getDownvoters(linkId) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<List<LinkVoterResponseV3>>(errorBodyParser))
                .map { voters ->
                    voters.map { voter ->
                        io.github.wykopmobilny.models.dataclass.Downvoter(
                            author =
                                io.github.wykopmobilny.models.mapper.apiv3.AuthorMapperV3
                                    .map(voter.user),
                            date = voter.createdAt.orEmpty(),
                            reason = voter.reason.toBuryReasonId(),
                        )
                    }
                }

        override fun getUpvoters(linkId: Long) =
            rxSingle { linksApiV3.getUpvoters(linkId) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<List<LinkVoterResponseV3>>(errorBodyParser))
                .map { voters ->
                    voters.map { voter ->
                        io.github.wykopmobilny.models.dataclass.Upvoter(
                            author =
                                io.github.wykopmobilny.models.mapper.apiv3.AuthorMapperV3
                                    .map(voter.user),
                            date = voter.createdAt.orEmpty(),
                        )
                    }
                }

        override fun getRelated(linkId: Long) =
            rxSingle { linksApiV3.getRelated(linkId) }
                .retryWhen(userTokenRefresher)
                .compose(ErrorHandlerTransformerV3<List<RelatedResponseV3>>(errorBodyParser))
                .map { related ->
                    related.map { relatedResponse ->
                        io.github.wykopmobilny.models.mapper.apiv3.RelatedMapperV3
                            .map(relatedResponse)
                    }
                }

        override fun markFavorite(
            linkId: Long,
            currentlyFavorite: Boolean,
        ) = rxSingle {
            val request =
                WykopApiRequestV3(
                    io.github.wykopmobilny.api.requests.v3.favourites.FavouriteRequestV3(
                        type = "link",
                        sourceId = linkId,
                    ),
                )
            // 204 bez body - patrz requireSuccessful (Response<Unit> zamiast body).
            val response =
                if (currentlyFavorite) {
                    favouritesApiV3.removeFavourite(request)
                } else {
                    favouritesApiV3.addFavourite(request)
                }
            response.requireSuccessful()
        }.retryWhen(userTokenRefresher)
            .map { }

        /**
         * Helper function to upload a photo and extract its key.
         * Reduces code duplication across add/edit operations.
         */
        private suspend fun uploadPhotoAndGetKey(wykopImageFile: WykopImageFile): String? {
            val uploadedPhoto =
                handleMediaUpload {
                    mediaApiV3.uploadPhoto(wykopImageFile.getFileMultipartForV3())
                }
            return uploadedPhoto.key
        }

    }
