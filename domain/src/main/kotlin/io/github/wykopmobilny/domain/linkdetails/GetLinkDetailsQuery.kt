package io.github.wykopmobilny.domain.linkdetails

import org.mobilenativefoundation.store.store5.Store
import org.mobilenativefoundation.store.store5.StoreReadRequest
import org.mobilenativefoundation.store.store5.impl.extensions.fresh
import io.github.wykopmobilny.data.cache.api.EmbedType
import io.github.wykopmobilny.data.cache.api.UserVote
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsScope
import io.github.wykopmobilny.domain.navigation.ClipboardService
import io.github.wykopmobilny.domain.navigation.InteropRequest
import io.github.wykopmobilny.domain.navigation.InteropRequestsProvider
import io.github.wykopmobilny.domain.navigation.WykopTextUtils
import io.github.wykopmobilny.domain.profile.LinkInfo
import io.github.wykopmobilny.domain.profile.UserInfo
import io.github.wykopmobilny.domain.profile.toPrettyString
import io.github.wykopmobilny.domain.profile.toUi
import io.github.wykopmobilny.domain.profile.wykopUrl
import io.github.wykopmobilny.domain.repositories.LinksRepository
import io.github.wykopmobilny.domain.settings.CommentsDefaultSort
import io.github.wykopmobilny.domain.settings.UserSettings
import io.github.wykopmobilny.domain.settings.prefs.GetFilteringPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetImagesPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetLinksPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetMediaPreferences
import io.github.wykopmobilny.domain.settings.prefs.GetMikroblogPreferences
import io.github.wykopmobilny.domain.settings.prefs.MediaPlayerPreferences
import io.github.wykopmobilny.domain.settings.update
import io.github.wykopmobilny.domain.strings.Strings
import io.github.wykopmobilny.domain.utils.combine
import io.github.wykopmobilny.domain.utils.commentparsing.copyableText
import io.github.wykopmobilny.domain.utils.commentparsing.toCommentBody
import io.github.wykopmobilny.domain.utils.safeKeyed
import io.github.wykopmobilny.links.details.CommentsSectionUi
import io.github.wykopmobilny.links.details.GetLinkDetails
import io.github.wykopmobilny.links.details.LinkCommentUi
import io.github.wykopmobilny.links.details.LinkDetailsHeaderUi
import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsKey
import io.github.wykopmobilny.links.details.LinkDetailsUi
import io.github.wykopmobilny.links.details.LinkLoadErrorUi
import io.github.wykopmobilny.links.details.ParentCommentUi
import io.github.wykopmobilny.links.details.RelatedLinkUi
import io.github.wykopmobilny.links.details.RelatedLinksSectionUi
import io.github.wykopmobilny.storage.api.Blacklist
import io.github.wykopmobilny.storage.api.BlacklistFilteringStorage
import io.github.wykopmobilny.storage.api.LoggedUserInfo
import io.github.wykopmobilny.storage.api.UserInfoStorage
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.kotlin.AppScopes
import io.github.wykopmobilny.kotlin.decodeHtmlEntities
import io.github.wykopmobilny.kotlin.BlacklistMode
import io.github.wykopmobilny.kotlin.ContentFilterMode
import io.github.wykopmobilny.kotlin.ContentVisibility
import io.github.wykopmobilny.kotlin.VisibilityModes
import io.github.wykopmobilny.kotlin.decideThread
import io.github.wykopmobilny.kotlin.decideVisibility
import io.github.wykopmobilny.kotlin.findBlacklistMatch
import io.github.wykopmobilny.kotlin.findTagsInBody
import io.github.wykopmobilny.ui.base.FailedAction
import io.github.wykopmobilny.ui.base.Resource
import io.github.wykopmobilny.ui.base.components.ContextMenuOptionUi
import io.github.wykopmobilny.ui.base.components.Drawable
import io.github.wykopmobilny.ui.base.components.ErrorDialogUi
import io.github.wykopmobilny.ui.base.components.InfoDialogUi
import io.github.wykopmobilny.ui.base.components.OptionPickerUi
import io.github.wykopmobilny.ui.base.components.SwipeRefreshUi
import io.github.wykopmobilny.ui.components.widgets.Button
import io.github.wykopmobilny.ui.components.widgets.ColorConst
import io.github.wykopmobilny.ui.components.widgets.EmbedMediaUi
import io.github.wykopmobilny.ui.components.widgets.MessageBodyUi
import io.github.wykopmobilny.ui.components.widgets.TagUi
import io.github.wykopmobilny.ui.components.widgets.ToggleButtonUi
import io.github.wykopmobilny.ui.components.widgets.TwoActionsCounterUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.periodUntil
import java.io.IOException
import java.net.URL
import javax.inject.Inject
import kotlin.math.roundToInt

internal class GetLinkDetailsQuery
    @Inject
    constructor(
        private val key: LinkDetailsKey,
        private val linkStore: Store<Long, LinkInfo>,
        private val commentsStore: Store<Long, Map<LinkComment, List<LinkComment>>>,
        private val relatedLinksStore: Store<Long, List<RelatedLink>>,
        private val getLinksPreferences: GetLinksPreferences,
        private val getFilteringPreferences: GetFilteringPreferences,
        private val getImagePreferences: GetImagesPreferences,
        private val getMikroblogPreferences: GetMikroblogPreferences,
        private val getMediaPreferences: GetMediaPreferences,
        private val userInfoStorage: UserInfoStorage,
        private val viewStateStorage: LinkDetailsViewStateStorage,
        private val appScopes: AppScopes,
        private val appStorage: AppStorage,
        private val clock: Clock,
        private val interopRequests: InteropRequestsProvider,
        private val blacklistStore: Store<Unit, Blacklist>,
        private val blacklistFiltering: BlacklistFilteringStorage,
        private val linksRepository: LinksRepository,
        private val textUtils: WykopTextUtils,
        private val clipboardService: ClipboardService,
    ) : GetLinkDetails {
        override fun invoke() =
            combine(
                detailsFlow(),
                viewStateStorage.state,
                commentsFlow(),
                relatedLinksFlow(),
                userInfoStorage.loggedUser,
                getLinksPreferences(),
            ) { link, viewState, (comments, toggleCommentsAction, linkBlacklistReason), relatedLinks, loggedUser, linkpreferences ->
                val header =
                    if (link == null) {
                        LinkDetailsHeaderUi.Loading
                    } else {
                        LinkDetailsHeaderUi.WithData(
                            title = link.title.decodeHtmlEntities(),
                            body = link.description.decodeHtmlEntities(),
                            domain =
                                link.sourceUrl
                                    .takeIf { it.isNotEmpty() }
                                    ?.let { URL(it).host.removePrefix("www.") }
                                    .orEmpty(),
                            badge = ColorConst.LinkBadgeHot.takeIf { link.isHot },
                            voteCount =
                                TwoActionsCounterUi(
                                    // Wynik = wykopy - zakopy, spojnie z listami (LinkMapperV3). Liczniki
                                    // w cache trzymamy osobno, wiec zakop od razu obniza wynik.
                                    count = link.voteCount - link.buryCount,
                                    color =
                                        when (link.userAction) {
                                            UserVote.Up -> ColorConst.CounterUpvoted
                                            UserVote.Down -> ColorConst.CounterDownvoted
                                            null -> null
                                        },
                                    upvoteAction =
                                        safeCallback {
                                            when (link.userAction) {
                                                UserVote.Up -> linksRepository.removeVote(link.id)

                                                UserVote.Down,
                                                null,
                                                -> linksRepository.voteUp(link.id)
                                            }
                                        },
                                    downvoteAction =
                                        safeCallback {
                                            when (link.userAction) {
                                                UserVote.Down -> {
                                                    linksRepository.removeVote(link.id)
                                                }

                                                UserVote.Up,
                                                null,
                                                -> {
                                                    viewStateStorage.update { viewState ->
                                                        viewState.copy(
                                                            picker =
                                                                OptionPickerUi(
                                                                    title = Strings.Link.BURY_REASON_TITLE,
                                                                    reasons =
                                                                        VoteDownReason.entries.map { reason ->
                                                                            OptionPickerUi.Option(
                                                                                label = reason.label,
                                                                                clickAction =
                                                                                    safeCallback {
                                                                                        linksRepository.voteDown(
                                                                                            link.id,
                                                                                            reason,
                                                                                        )
                                                                                    },
                                                                            )
                                                                        },
                                                                    dismissAction =
                                                                        safeCallback {
                                                                            viewStateStorage.update {
                                                                                it.copy(
                                                                                    picker = null,
                                                                                )
                                                                            }
                                                                        },
                                                                ),
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                ),
                            upvotePercentage = link.upvotePercentage,
                            previewImageUrl = link.fullImageUrl,
                            commentsCount =
                                Button(
                                    label = link.commentsCount.toString(),
                                    icon = Drawable.Comments,
                                    clickAction = toggleCommentsAction,
                                ),
                            postedAgo =
                                link.postedAt
                                    .periodUntil(
                                        clock.now(),
                                        TimeZone.currentSystemDefault(),
                                    ).toPrettyString(suffix = "temu"),
                            author =
                                link.author.toUi(
                                    onClicked = safeCallback { interopRequests.request(InteropRequest.Profile(link.author.profileId)) },
                                ),
                            tags =
                                link.tags.map { tag ->
                                    TagUi(
                                        name = tag,
                                        onClick = safeCallback { interopRequests.request(InteropRequest.Tag(tag)) },
                                    )
                                },
                            blacklistReason = linkBlacklistReason,
                            viewLinkAction = safeCallback { interopRequests.request(InteropRequest.WebBrowser(link.sourceUrl)) },
                            favoriteButton =
                                ToggleButtonUi(
                                    isToggled = link.userFavorite,
                                    clickAction = safeCallback { linksRepository.toggleFavorite(link.id, link.userFavorite) },
                                    isVisible = loggedUser != null,
                                ),
                            moreAction =
                                safeCallback {
                                    viewStateStorage.update { viewState ->
                                        viewState.copy(
                                            picker =
                                                OptionPickerUi(
                                                    title = Strings.Link.MORE_TITLE_LINK,
                                                    reasons =
                                                        listOfNotNull(
                                                            // "Zakop" jako pierwsza pozycja - jak w widoku listy znalezisk:
                                                            // otwiera picker z powodami i wola v3 LinksRepository.voteDown(reason).
                                                            // Juz zakopane -> "Cofnij zakopanie" (removeVote), jak strzalka w naglowku.
                                                            if (link.userAction == UserVote.Down) {
                                                                OptionPickerUi.Option(
                                                                    label = Strings.Link.MORE_OPTION_UNBURY,
                                                                    icon = Drawable.Bury,
                                                                    clickAction = safeCallback { linksRepository.removeVote(link.id) },
                                                                )
                                                            } else {
                                                                OptionPickerUi.Option(
                                                                    label = Strings.Link.MORE_OPTION_BURY,
                                                                    icon = Drawable.Bury,
                                                                    clickAction =
                                                                        safeCallback {
                                                                            viewStateStorage.update { viewState ->
                                                                                viewState.copy(
                                                                                    picker =
                                                                                        OptionPickerUi(
                                                                                            title = Strings.Link.BURY_REASON_TITLE,
                                                                                            reasons =
                                                                                                VoteDownReason.entries.map { reason ->
                                                                                                    OptionPickerUi.Option(
                                                                                                        label = reason.label,
                                                                                                        clickAction =
                                                                                                            safeCallback {
                                                                                                                linksRepository.voteDown(
                                                                                                                    link.id,
                                                                                                                    reason,
                                                                                                                )
                                                                                                            },
                                                                                                    )
                                                                                                },
                                                                                            dismissAction =
                                                                                                safeCallback {
                                                                                                    viewStateStorage.update {
                                                                                                        it.copy(
                                                                                                            picker = null,
                                                                                                        )
                                                                                                    }
                                                                                                },
                                                                                        ),
                                                                                )
                                                                            }
                                                                        },
                                                                )
                                                            },
                                                            OptionPickerUi.Option(
                                                                label = Strings.Link.MORE_OPTION_SHARE,
                                                                icon = Drawable.Share,
                                                                clickAction =
                                                                    safeCallback {
                                                                        interopRequests.request(
                                                                            InteropRequest.Share(link.wykopUrl),
                                                                        )
                                                                    },
                                                            ),
                                                            OptionPickerUi.Option(
                                                                label = Strings.Link.MORE_OPTION_COPY,
                                                                icon = Drawable.Copy,
                                                                clickAction =
                                                                    safeCallback {
                                                                        clipboardService.copy(
                                                                            """
                                                                            ${link.title.copyableText(textUtils)}
                                                                            
                                                                            ${link.description.copyableText(textUtils)}
                                                                            """.trimIndent(),
                                                                        )
                                                                        showSnackbar(Strings.COPIED_TO_CLIPBOARD)
                                                                    },
                                                            ),
                                                            OptionPickerUi.Option(
                                                                label = Strings.Link.moreOptionUpvotersList(link.voteCount),
                                                                icon = Drawable.Upvoters,
                                                                clickAction =
                                                                    safeCallback {
                                                                        interopRequests.request(
                                                                            InteropRequest.UpvotersList(link.id),
                                                                        )
                                                                    },
                                                            ),
                                                            OptionPickerUi.Option(
                                                                label = Strings.Link.moreOptionDownvotersList(link.buryCount),
                                                                icon = Drawable.Downvoters,
                                                                clickAction =
                                                                    safeCallback {
                                                                        interopRequests.request(
                                                                            InteropRequest.DownvotersList(link.id),
                                                                        )
                                                                    },
                                                            ),
                                                            // Zgloszenie - formularz webowy (POST /v3/reports/reports zwraca jego adres).
                                                            OptionPickerUi
                                                                .Option(
                                                                    label = Strings.Link.MORE_OPTION_REPORT,
                                                                    icon = Drawable.Report,
                                                                    clickAction =
                                                                        safeCallback {
                                                                            interopRequests.request(
                                                                                InteropRequest.Report(
                                                                                    type = "link",
                                                                                    id = link.id.toString(),
                                                                                ),
                                                                            )
                                                                        },
                                                                ).takeIf { loggedUser != null },
                                                            OptionPickerUi.Option(
                                                                label = Strings.Link.MORE_OPTION_OPEN_IN_BROWSER,
                                                                icon = Drawable.Browser,
                                                                clickAction =
                                                                    safeCallback {
                                                                        interopRequests.request(
                                                                            InteropRequest.WebBrowser(url = link.wykopUrl, force = true),
                                                                        )
                                                                    },
                                                            ),
                                                        ),
                                                    dismissAction = safeCallback { viewStateStorage.update { it.copy(picker = null) } },
                                                ),
                                        )
                                    }
                                },
                            commentsSort =
                                Button(
                                    label = linkpreferences.commentsSort.label,
                                    icon = Drawable.Sort,
                                    clickAction =
                                        safeCallback {
                                            viewStateStorage.update { viewState ->
                                                viewState.copy(
                                                    picker =
                                                        OptionPickerUi(
                                                            title = Strings.Link.COMMENTS_SORT_TITLE,
                                                            reasons =
                                                                CommentsDefaultSort.entries.map { option ->
                                                                    OptionPickerUi.Option(
                                                                        label = Strings.Link.commentsSortOption(option.label),
                                                                        clickAction =
                                                                            safeCallback {
                                                                                appStorage.update(
                                                                                    UserSettings.commentsSort,
                                                                                    option,
                                                                                )
                                                                            },
                                                                    )
                                                                },
                                                            dismissAction =
                                                                safeCallback {
                                                                    viewStateStorage.update {
                                                                        it.copy(
                                                                            picker = null,
                                                                        )
                                                                    }
                                                                },
                                                        ),
                                                )
                                            }
                                        },
                                ),
                            currentUser = loggedUser?.toUi(onClicked = null),
                            addCommentAction = safeCallback { TODO("Not supported") },
                            relatedCountAction = safeCallback { interopRequests.request(InteropRequest.RelatedLinks(link.id)) },
                        )
                    }
                val commentsSection =
                    CommentsSectionUi(
                        comments = comments,
                        isLoading = comments.isEmpty() && viewState.generalResource.isLoading,
                    )
                val relatedSection =
                    if (link == null) {
                        null
                    } else {
                        val resource = viewState.relatedResource
                        if (resource.isLoading) {
                            RelatedLinksSectionUi.Loading
                        } else if (resource.failedAction != null) {
                            RelatedLinksSectionUi.FullWidthError(
                                retryAction =
                                    safeCallback {
                                        resource.failedAction
                                            ?.retryAction
                                            .let(::checkNotNull)
                                            .invoke()
                                    },
                            )
                        } else if (!relatedLinks.isNullOrEmpty()) {
                            val addLinkAction = safeCallback { TODO() }
                            RelatedLinksSectionUi.WithData(
                                links = relatedLinks.map { related -> related.toUi(linkId = link.id, canReport = loggedUser != null) },
                                addLinkAction = addLinkAction,
                            )
                        } else {
                            null
                        }
                    }

                val swipeRefresh =
                    SwipeRefreshUi(
                        isRefreshing = viewState.generalResource.isLoading && link != null,
                        refreshAction =
                            safeCallback {
                                coroutineScope {
                                    viewStateStorage.update { it.copy(generalResource = Resource.loading()) }
                                    val linkRefresh = async { linkStore.fresh(key = key.linkId) }
                                    val commentsRefresh = async { commentsStore.fresh(key = key.linkId) }
                                    val relatedRefresh = async { relatedLinksStore.fresh(key = key.linkId) }

                                    runCatching { awaitAll(linkRefresh, commentsRefresh, relatedRefresh) }
                                        .onSuccess {
                                            viewStateStorage.update {
                                                it.copy(
                                                    generalResource = Resource.idle(),
                                                    forciblyShownBlockedComments = emptySet(),
                                                    allowedNsfwImages = emptySet(),
                                                    expandedComments = emptySet(),
                                                )
                                            }
                                        }.onFailure { failure ->
                                            viewStateStorage.update {
                                                it.copy(
                                                    generalResource = Resource.error(FailedAction(cause = failure)),
                                                    forciblyShownBlockedComments = emptySet(),
                                                    allowedNsfwImages = emptySet(),
                                                    expandedComments = emptySet(),
                                                )
                                            }
                                        }
                                }
                            },
                    )

                LinkDetailsUi(
                    swipeRefresh = swipeRefresh,
                    header = header,
                    relatedSection = relatedSection,
                    commentsSection = commentsSection,
                    isInitialLoading = link == null && viewState.generalResource.isLoading,
                    loadError =
                        viewState.generalResource.failedAction?.takeIf { link == null }?.let { error ->
                            LinkLoadErrorUi(
                                message =
                                    if (error.cause is IOException) {
                                        "Brak połączenia z internetem. Sprawdź sieć i spróbuj ponownie."
                                    } else {
                                        error.cause.message ?: error.cause.toString()
                                    },
                                retryAction = error.retryAction ?: swipeRefresh.refreshAction,
                            )
                        },
                    errorDialog =
                        viewState.generalResource.failedAction?.takeIf { link != null }?.let { error ->
                            ErrorDialogUi(
                                error = error.cause,
                                retryAction = error.retryAction,
                                dismissAction = safeCallback { viewStateStorage.update { it.copy(generalResource = Resource.idle()) } },
                            )
                        },
                    infoDialog =
                        viewState.spoilerDialog?.let {
                            InfoDialogUi(
                                title = Strings.Comment.SPOILER_DIALOG_TITLE,
                                message = it,
                                dismissAction = safeCallback { viewStateStorage.update { it.copy(spoilerDialog = null) } },
                            )
                        } ?: viewState.deletedContentDialog?.let {
                            InfoDialogUi(
                                title = Strings.Comment.DELETED_CONTENT_DIALOG_TITLE,
                                message = it,
                                dismissAction = safeCallback { viewStateStorage.update { it.copy(deletedContentDialog = null) } },
                            )
                        },
                    contextMenuOptions =
                        listOfNotNull(
                            link?.wykopUrl?.let { shareUrl ->
                                ContextMenuOptionUi(
                                    icon = Drawable.Share,
                                    label = Strings.SHARE_TITLE,
                                    onClick = safeCallback { interopRequests.request(InteropRequest.Share(url = shareUrl)) },
                                )
                            },
                        ),
                    picker = viewState.picker,
                    snackbar = viewState.snackbar,
                )
            }

        private fun RelatedLink.toUi(
            linkId: Long,
            canReport: Boolean,
        ) = RelatedLinkUi(
            author = author?.toUi(onClicked = null),
            upvotesCount =
                TwoActionsCounterUi(
                    count = voteCount,
                    color =
                        when (userVote) {
                            UserVote.Up -> ColorConst.CounterUpvoted
                            UserVote.Down -> ColorConst.CounterDownvoted
                            null -> null
                        },
                    upvoteAction =
                        when (userVote) {
                            UserVote.Up -> null

                            UserVote.Down,
                            null,
                            -> safeCallback { linksRepository.relatedVoteUp(linkId = linkId, relatedId = id) }
                        },
                    downvoteAction =
                        when (userVote) {
                            UserVote.Down -> null

                            UserVote.Up,
                            null,
                            -> safeCallback { linksRepository.relatedVoteDown(linkId = linkId, relatedId = id) }
                        },
                ),
            title = title,
            domain = url.takeIf { it.isNotEmpty() }?.let { URL(it).host.removePrefix("www.") }.orEmpty(),
            url = url,
            previewImageUrl = previewImageUrl,
            clickAction = safeCallback { interopRequests.request(InteropRequest.WebBrowser(url)) },
            shareAction = safeCallback { interopRequests.request(InteropRequest.Share(url)) },
            reportAction =
                if (canReport) {
                    safeCallback {
                        interopRequests.request(
                            InteropRequest.Report(type = "link_related", id = id.toString(), parentId = linkId),
                        )
                    }
                } else {
                    null
                },
        )

        private fun commentsFlow() =
            combine(
                commentsStore
                    .stream(StoreReadRequest.cached(key = key.linkId, refresh = false))
                    .map { it.dataOrNull() }
                    .distinctUntilChanged(),
                getCommentPreferences(),
                userInfoStorage.loggedUser,
                detailsFlow(),
                blacklistStore
                    .stream(StoreReadRequest.cached(key = Unit, refresh = false))
                    .map { it.dataOrNull() }
                    .filterNotNull()
                    .combine(blacklistFiltering.mode) { blacklist, mode -> BlacklistState(all = blacklist, mode = mode) }
                    .distinctUntilChanged(),
                viewStateStorage.state,
            ) { comments, commentPreferences, loggedUser, link, blacklist, viewState ->
                val comparator: Comparator<LinkComment> =
                    when (commentPreferences.sort) {
                        CommentsDefaultSort.Best -> compareByDescending { it.totalCount }
                        CommentsDefaultSort.New -> compareByDescending { it.postedAt }
                        CommentsDefaultSort.Old -> compareBy { it.postedAt }
                    }
                link ?: return@combine Triple(emptyMap<ParentCommentUi, List<LinkCommentUi>>(), null, null)

                // `key` w ponizszej lambdzie to komentarz glowny - id docelowego bierzemy wczesniej.
                val initialCommentId = key.initialCommentId
                val commentsUi =
                    comments
                        .orEmpty()
                        .toSortedMap(comparator.thenComparing(compareBy { it.id }))
                        .map { (key, value) ->
                            // "Zwijaj wszystkie komentarze": domyslnie zwiniete watki, a collapsedIds
                            // trzyma watki PRZELACZONE wzgledem domyslu. Watek wskazany przez
                            // initialCommentId (powiadomienie/link do komentarza) zostaje rozwiniety.
                            val isTargetThread =
                                key.id == initialCommentId || value.any { it.id == initialCommentId }
                            val collapsedByDefault = commentPreferences.collapseByDefault && !isTargetThread
                            val isToggled = viewState.collapsedIds.contains(key.id)
                            val isProtected =
                                isTargetThread || value.any { it.author.profileId == loggedUser?.id }
                            val rootData = key.toUi(loggedUser, link, commentPreferences, blacklist, viewState)
                            val thread =
                                decideThread(
                                    rootVisibility =
                                        if (rootData is LinkCommentUi.Hidden) ContentVisibility.Collapse else ContentVisibility.Show,
                                    isRootRevealed = false,
                                    isManuallyCollapsed = isToggled != collapsedByDefault,
                                    isProtected = isProtected,
                                    isDetails = true,
                                )
                            val isCollapsed = !thread.repliesVisible
                            val isFoldedByFilter = rootData is LinkCommentUi.Hidden && !isProtected
                            val revealThreadAction =
                                safeCallback {
                                    viewStateStorage.update {
                                        it.copy(
                                            forciblyShownBlockedComments = it.forciblyShownBlockedComments + key.id,
                                            collapsedIds =
                                                if (collapsedByDefault) it.collapsedIds + key.id else it.collapsedIds - key.id,
                                        )
                                    }
                                }

                            val replies =
                                value
                                    .sortedBy { it.postedAt }
                                    .map { reply -> reply.toUi(loggedUser, link, commentPreferences, blacklist, viewState) }
                            val awaitsReplies = value.isEmpty() && key.repliesCount > 0
                            val visibleRepliesCount = if (awaitsReplies) key.repliesCount else replies.size
                            val parent =
                                ParentCommentUi(
                                    collapsedCount = if (isCollapsed && visibleRepliesCount > 0) "+$visibleRepliesCount" else null,
                                    isCollapsed = isCollapsed,
                                    awaitsReplies = awaitsReplies,
                                    isLoadingReplies =
                                        !isCollapsed && awaitsReplies && viewState.loadingReplyThreads.contains(key.id),
                                    toggleExpansionStateAction =
                                        when {
                                            visibleRepliesCount <= 0 -> null
                                            isFoldedByFilter -> revealThreadAction
                                            else ->
                                                safeCallback {
                                                    viewStateStorage.update {
                                                        val updated =
                                                            if (isToggled) it.collapsedIds - key.id else it.collapsedIds + key.id
                                                        it.copy(collapsedIds = updated)
                                                    }
                                                }
                                        },
                                    data =
                                        if (rootData is LinkCommentUi.Hidden && isFoldedByFilter) {
                                            rootData.copy(onClicked = revealThreadAction)
                                        } else {
                                            rootData
                                        },
                                )

                            parent to replies.takeUnless { isCollapsed }.orEmpty()
                        }.toMap()
                val allComments = comments.orEmpty().flatMap { it.value.map { it.id } + it.key.id }.toSet()
                // "Zwin/rozwin wszystkie": stan docelowy wyrazamy przez collapsedIds jako przelaczenia
                // wzgledem domyslu (pusty zbior = domysl dla wszystkich watkow).
                val collapseByDefault = commentPreferences.collapseByDefault
                val allCollapsed =
                    if (collapseByDefault) viewState.collapsedIds.isEmpty() else viewState.collapsedIds.size == allComments.size
                val commentsAction =
                    if (allCollapsed == collapseByDefault) {
                        safeCallback { viewStateStorage.update { it.copy(collapsedIds = allComments) } }
                    } else {
                        safeCallback { viewStateStorage.update { it.copy(collapsedIds = emptySet()) } }
                    }
                val linkBlacklistReason =
                    findBlacklistMatch(
                        body = link.tags.joinToString(" ") { "#$it" },
                        authorNick = link.author.profileId,
                        blockedTags = blacklist.all.tags,
                        blockedUsers = blacklist.all.users,
                    )?.reason
                Triple(commentsUi, commentsAction, linkBlacklistReason)
            }

        private fun getCommentPreferences(): Flow<CommentPreferences> =
            combine(
                getLinksPreferences(),
                getFilteringPreferences(),
                getImagePreferences(),
                getMikroblogPreferences(),
                getMediaPreferences(),
            ) { links, filtering, image, mikroblog, media ->
                CommentPreferences(
                    newUserContentMode = filtering.newUserContentMode,
                    hideNsfwContent = filtering.hideNsfwContent,
                    hidePlus18Content = filtering.hidePlus18Content,
                    sort = links.commentsSort,
                    collapseByDefault = links.hideLinkComments,
                    openSpoilersInDialog = mikroblog.openSpoilersInDialog,
                    cutLongComments = mikroblog.cutLongEntries,
                    showMinifiedImages = image.showMinifiedImages,
                    mediaPreferences = media,
                )
            }.distinctUntilChanged()

        private fun relatedLinksFlow() =
            relatedLinksStore
                .stream(StoreReadRequest.cached(key = key.linkId, refresh = false))
                .map { it.dataOrNull() }
                // Podczas swipe-refresh Store5 fresh() przejsciowo czysci SoT i emituje PUSTA
                // liste, a pasywny stream nie odtwarza pozniejszego zapisu (choc DB konczy z danymi
                // - re-open pokazuje komplet). Trzymamy ostatnia NIEPUSTA liste; pusta i null i tak
                // oba chowaja sekcje, wiec ich scalenie jest bezpieczne.
                .scan(null as List<RelatedLink>?) { previous, next ->
                    next?.takeIf { it.isNotEmpty() } ?: previous
                }.distinctUntilChanged()

        private fun detailsFlow() =
            linkStore
                .stream(StoreReadRequest.cached(key = key.linkId, refresh = false))
                .map { it.dataOrNull() }
                .onStart { emit(null) }
                .distinctUntilChanged()

        private suspend fun LinkComment.toUi(
            loggedUser: LoggedUserInfo?,
            link: LinkInfo,
            commentPreferences: CommentPreferences,
            blacklist: BlacklistState,
            viewState: LinkDetailsViewState,
        ): LinkCommentUi {
            val color =
                when {
                    id == key.initialCommentId -> ColorConst.CommentLinked
                    author.profileId == loggedUser?.id -> ColorConst.CommentCurrentUser
                    author.profileId == link.author.profileId -> ColorConst.CommentOriginalPoster
                    else -> null
                }
            val blacklistMatch = withContext(AppDispatchers.Default) { blacklistMatch(blacklist.all) }
            val decision =
                decideVisibility(
                    blacklistSubject = blacklistMatch?.subject,
                    isNewUser = author.color == UserInfo.Color.Green,
                    hasNoTags = false,
                    modes =
                        VisibilityModes(
                            blacklist = blacklist.mode,
                            newUser = commentPreferences.newUserContentMode,
                            noTags = ContentFilterMode.Show,
                        ),
                    isDeleted = deletedReason != null,
                )
            val isExempt = id == key.initialCommentId || author.profileId == loggedUser?.id
            val blockReason = decision.reason.takeUnless { isExempt }
            return if (blockReason != null && !viewState.forciblyShownBlockedComments.contains(id)) {
                LinkCommentUi.Hidden(
                    id = id,
                    badge = color,
                    reason = blockReason,
                    blacklistReason = blacklistMatch?.reason,
                    author =
                        author.toUi(
                            onClicked = null,
                        ),
                    onClicked =
                        safeCallback {
                            viewStateStorage.update { it.copy(forciblyShownBlockedComments = it.forciblyShownBlockedComments + id) }
                        },
                )
            } else {
                val hasNsfwTag = usedTags.contains("nsfw")
                val isConsideredNsfw = hasNsfwTag && commentPreferences.hideNsfwContent
                val isConsideredPlus18 = embed?.hasAdultContent == true && commentPreferences.hidePlus18Content
                val couldHaveOverlay = isConsideredNsfw || isConsideredPlus18
                val showOverlay = couldHaveOverlay && !viewState.allowedNsfwImages.contains(embed?.id)
                // #nsfw -> placeholder nsfw; adult bez #nsfw -> placeholder 18+.
                val overlay =
                    when {
                        !showOverlay -> null
                        hasNsfwTag -> EmbedMediaUi.Overlay.Nsfw
                        else -> EmbedMediaUi.Overlay.Plus18
                    }

                LinkCommentUi.Normal(
                    id = id,
                    postedAgo = postedAt.periodUntil(clock.now(), TimeZone.currentSystemDefault()).toPrettyString(suffix = "temu"),
                    app = app,
                    body =
                        MessageBodyUi(
                            content =
                                if (deletedReason != null && body.isBlank()) {
                                    // Usuniety komentarz przychodzi z API z pusta trescia -
                                    // bez adnotacji wiersz wygladal jak pusty wpis.
                                    // Kursywa jak w klasycznym "usuniety przez autora".
                                    // Logika jak w mikroblogu (EntryCommentViewHolder.setupDeletedBody):
                                    // nick osoby usuwajacej w nawiasie, gdy go znamy; moderatora API
                                    // nie ujawnia. "host" = autor znaleziska.
                                    val notice =
                                        when (deletedReason) {
                                            "host" ->
                                                link.author.profileId
                                                    .takeIf { it.isNotBlank() }
                                                    ?.let(Strings.Link::commentDeletedByHost)
                                                    ?: Strings.Link.COMMENT_DELETED_BY_HOST

                                            "moderator" -> Strings.Link.COMMENT_DELETED_BY_MODERATOR
                                            "author" ->
                                                author.profileId
                                                    .takeIf { it.isNotBlank() }
                                                    ?.let(Strings.Link::commentDeletedByOwnAuthor)
                                                    ?: Strings.Link.COMMENT_DELETED_BY_AUTHOR

                                            else -> Strings.Link.COMMENT_DELETED
                                        }
                                    // Nick z API trafia do HTML - escapujemy na wszelki wypadek.
                                    textUtils.parseHtml("<i>${notice.htmlEscaped()}</i>")
                                } else {
                                    body.toCommentBody(
                                        textUtils = textUtils,
                                        showsSpoilersInDialog = commentPreferences.openSpoilersInDialog,
                                        showSpoilerDialog =
                                            safeCallback { content ->
                                                val contentParsed = content()
                                                viewStateStorage.update { it.copy(spoilerDialog = contentParsed) }
                                            },
                                        onNavigation = safeCallback { request -> interopRequests.request(request) },
                                    )
                                },
                            maxLines =
                                if (commentPreferences.cutLongComments &&
                                    !viewState.expandedComments.contains(id)
                                ) {
                                    8
                                } else {
                                    Int.MAX_VALUE
                                },
                            viewMoreAction =
                                safeCallback {
                                    viewStateStorage.update {
                                        it.copy(
                                            expandedComments = it.expandedComments + id,
                                        )
                                    }
                                },
                            // Tapniecie w "Komentarz usuniety" pokazuje slug (tresc oryginalu) - jak w mikroblogu.
                            clickAction =
                                deletedContent?.let { content ->
                                    safeCallback { viewStateStorage.update { it.copy(deletedContentDialog = content) } }
                                },
                        ),
                    author =
                        author.toUi(
                            onClicked = safeCallback { interopRequests.request(InteropRequest.Profile(profileId = author.profileId)) },
                        ),
                    plusCount =
                        Button(
                            color = if (userAction == UserVote.Up) ColorConst.CounterUpvoted else null,
                            label = plusCount.toString(),
                            icon = Drawable.Plus,
                            // Niezalogowany nie moze glosowac - null wylacza reakcje na dotyk
                            // (setOnClick(null) -> isClickable=false), liczniki dalej widoczne.
                            clickAction =
                                if (loggedUser == null) {
                                    null
                                } else {
                                    safeCallback {
                                        if (userAction == UserVote.Up) {
                                            linksRepository.removeCommentVote(linkId = link.id, commentId = id)
                                        } else {
                                            linksRepository.commentVoteUp(linkId = link.id, commentId = id)
                                        }
                                    }
                                },
                        ),
                    minusCount =
                        Button(
                            color = if (userAction == UserVote.Down) ColorConst.CounterDownvoted else null,
                            label = minusCount.toString(),
                            icon = Drawable.Minus,
                            clickAction =
                                if (loggedUser == null) {
                                    null
                                } else {
                                    safeCallback {
                                        if (userAction == UserVote.Down) {
                                            linksRepository.removeCommentVote(linkId = link.id, commentId = id)
                                        } else {
                                            linksRepository.commentVoteDown(linkId = link.id, commentId = id)
                                        }
                                    }
                                },
                        ),
                    badge = color,
                    embed =
                        embed?.let { embed ->
                            embed.toUi(
                                useLowQualityImage = commentPreferences.showMinifiedImages,
                                clickAction =
                                    safeCallback {
                                        if (showOverlay) {
                                            viewStateStorage.update { it.copy(allowedNsfwImages = it.allowedNsfwImages + embed.id) }
                                        } else {
                                            interopRequests.openMedia(
                                                embed = embed,
                                                preferences = commentPreferences.mediaPreferences,
                                                onUnknown = { showError("Unsupported image type. (${embed.id})") },
                                            )
                                        }
                                    },
                                overlay = overlay,
                                widthToHeightRatio = embed.ratio,
                            )
                        },
                    showsOption = viewState.optionsVisibleIds.contains(id),
                    favoriteButton =
                        ToggleButtonUi(
                            isToggled = userFavorite,
                            clickAction =
                                safeCallback {
                                    linksRepository.toggleCommentFavorite(
                                        linkId = link.id,
                                        commentId = id,
                                        currentlyFavorite = userFavorite,
                                    )
                                },
                        ),
                    shareAction = safeCallback { interopRequests.request(InteropRequest.Share(url = wykopUrl(linkId = link.id))) },
                    blacklistReason = blacklistMatch?.reason,
                    clickAction =
                        safeCallback {
                            viewStateStorage.update {
                                val updated = if (it.optionsVisibleIds.contains(id)) emptySet() else setOf(id)
                                it.copy(optionsVisibleIds = updated)
                            }
                        },
                    moreAction =
                        safeCallback {
                            viewStateStorage.update { viewState ->
                                viewState.copy(
                                    picker =
                                        OptionPickerUi(
                                            title = Strings.Link.MORE_TITLE_COMMENT,
                                            reasons =
                                                listOfNotNull(
                                                    // Notatka o autorze - tylko dla zalogowanych (edycja idzie do /notes).
                                                    OptionPickerUi
                                                        .Option(
                                                            label = Strings.Link.MORE_OPTION_NOTE,
                                                            icon = Drawable.Note,
                                                            clickAction =
                                                                safeCallback {
                                                                    interopRequests.request(
                                                                        InteropRequest.EditNote(username = author.profileId),
                                                                    )
                                                                },
                                                        ).takeIf { loggedUser != null },
                                                    OptionPickerUi.Option(
                                                        label = Strings.Link.MORE_OPTION_SHARE,
                                                        icon = Drawable.Share,
                                                        clickAction =
                                                            safeCallback {
                                                                interopRequests.request(
                                                                    InteropRequest.Share(url = wykopUrl(linkId = link.id)),
                                                                )
                                                            },
                                                    ),
                                                    OptionPickerUi.Option(
                                                        label = Strings.Link.MORE_OPTION_COPY,
                                                        icon = Drawable.Copy,
                                                        clickAction =
                                                            safeCallback {
                                                                // Usuniety komentarz ma pusta tresc - kopiujemy slug (jak w mikroblogu).
                                                                clipboardService.copy(deletedContent ?: body.copyableText(textUtils))
                                                                showSnackbar(Strings.COPIED_TO_CLIPBOARD)
                                                            },
                                                    ),
                                                    // Edycja/usuwanie: decyduje backend (editable/deletable - uwzglednia
                                                    // autorstwo i wygasanie edycji). Brak flagi = nie. Usuniety komentarz
                                                    // nie ma juz akcji.
                                                    OptionPickerUi
                                                        .Option(
                                                            label = Strings.Link.MORE_OPTION_EDIT,
                                                            icon = Drawable.Edit,
                                                            clickAction =
                                                                safeCallback {
                                                                    interopRequests.request(
                                                                        InteropRequest.EditLinkComment(
                                                                            linkId = link.id,
                                                                            commentId = id,
                                                                            body = body,
                                                                            photoUrl = embed?.takeIf { it.type != EmbedType.Video }?.id,
                                                                            embedUrl = externalEmbedUrl,
                                                                            adult = embed?.hasAdultContent == true,
                                                                        ),
                                                                    )
                                                                },
                                                        ).takeIf { deletedReason == null && editable == true },
                                                    OptionPickerUi
                                                        .Option(
                                                            label = Strings.Link.MORE_OPTION_DELETE,
                                                            icon = Drawable.Delete,
                                                            clickAction =
                                                                safeCallback {
                                                                    viewStateStorage.update {
                                                                        it.copy(picker = deleteConfirmationPicker(linkId = link.id, commentId = id))
                                                                    }
                                                                },
                                                        ).takeIf { deletedReason == null && deletable == true },
                                                    OptionPickerUi
                                                        .Option(
                                                            label = Strings.Link.MORE_OPTION_REPORT,
                                                            icon = Drawable.Report,
                                                            clickAction =
                                                                safeCallback {
                                                                    interopRequests.request(
                                                                        InteropRequest.Report(
                                                                            type = "link_comment",
                                                                            id = id.toString(),
                                                                            parentId = link.id,
                                                                        ),
                                                                    )
                                                                },
                                                        ).takeIf { loggedUser != null && deletedReason == null },
                                                    OptionPickerUi.Option(
                                                        label = Strings.Link.MORE_OPTION_OPEN_IN_BROWSER,
                                                        icon = Drawable.Browser,
                                                        clickAction =
                                                            safeCallback {
                                                                interopRequests.request(
                                                                    InteropRequest.WebBrowser(wykopUrl(linkId = link.id), force = true),
                                                                )
                                                            },
                                                    ),
                                                ),
                                            dismissAction = safeCallback { viewStateStorage.update { it.copy(picker = null) } },
                                        ),
                                )
                            }
                        },
                )
            }
        }

        // Potwierdzenie usuniecia jako drugi picker (zamiast dialogu z UI) - jedno tapniecie
        // w "Usun" w menu nie kasuje komentarza bez pytania.
        private fun deleteConfirmationPicker(
            linkId: Long,
            commentId: Long,
        ) = OptionPickerUi(
            title = Strings.Link.DELETE_COMMENT_CONFIRM_TITLE,
            reasons =
                listOf(
                    OptionPickerUi.Option(
                        label = Strings.Link.DELETE_COMMENT_CONFIRM,
                        icon = Drawable.Delete,
                        clickAction =
                            safeCallback {
                                linksRepository.deleteComment(linkId = linkId, commentId = commentId)
                                showSnackbar(Strings.Link.COMMENT_DELETED_SNACKBAR)
                            },
                    ),
                    OptionPickerUi.Option(
                        label = Strings.Link.DELETE_COMMENT_CANCEL,
                        clickAction = safeCallback { },
                    ),
                ),
            dismissAction = safeCallback { viewStateStorage.update { it.copy(picker = null) } },
        )

        private fun showError(message: String) {
            viewStateStorage.update {
                it.copy(generalResource = Resource.error(failedAction = FailedAction(cause = IllegalArgumentException(message))))
            }
        }

        private suspend fun showSnackbar(copiedToClipboard: String) {
            delay(100)
            viewStateStorage.update { it.copy(snackbar = copiedToClipboard) }
            delay(2500)
            viewStateStorage.update { it.copy(snackbar = null) }
        }

        private fun safeCallback(function: suspend CoroutineScope.() -> Unit): () -> Unit =
            {
                appScopes.safeKeyed<LinkDetailsScope>(id = key) {
                    runCatching { function() }
                        .onFailure { failure ->
                            viewStateStorage.update { it.copy(generalResource = Resource.error(FailedAction(failure))) }
                        }
                }
            }

        private fun <T> safeCallback(function: suspend CoroutineScope.(T) -> Unit): (T) -> Unit =
            {
                appScopes.safeKeyed<LinkDetailsScope>(id = key) {
                    runCatching { function(it) }
                        .onFailure { failure ->
                            viewStateStorage.update { it.copy(generalResource = Resource.error(FailedAction(failure))) }
                        }
                }
            }
    }

private val VoteDownReason.label: String
    get() =
        when (this) {
            VoteDownReason.Duplicate -> Strings.Link.BURY_REASON_DUPLICATE
            VoteDownReason.Spam -> Strings.Link.BURY_REASON_SPAM
            VoteDownReason.FakeInfo -> Strings.Link.BURY_REASON_FAKE_INFO
            VoteDownReason.WrongContent -> Strings.Link.BURY_REASON_WRONG_CONTENT
            VoteDownReason.UnsuitableContent -> Strings.Link.BURY_REASON_UNSUITABLE_CONTENT
        }

private val CommentsDefaultSort.label: String
    get() =
        when (this) {
            CommentsDefaultSort.Best -> Strings.Link.COMMENTS_SORT_BEST
            CommentsDefaultSort.New -> Strings.Link.COMMENTS_SORT_NEW
            CommentsDefaultSort.Old -> Strings.Link.COMMENTS_SORT_OLD
        }

private val LinkInfo.upvotePercentage: String?
    get() {
        val sum = voteCount + buryCount

        return if (sum > 0) {
            (100f * voteCount / sum).roundToInt()
        } else {
            null
        }?.let(Strings.Link::upvotesPercentage)
    }
private val LinkComment.usedTags
    get() = findTagsInBody(body)

private fun LinkComment.blacklistMatch(blacklist: Blacklist) =
    findBlacklistMatch(
        body = body,
        authorNick = author.profileId,
        blockedTags = blacklist.tags,
        blockedUsers = blacklist.users,
    )

private data class BlacklistState(
    val all: Blacklist,
    val mode: BlacklistMode,
)

private data class CommentPreferences(
    val newUserContentMode: ContentFilterMode,
    val hideNsfwContent: Boolean,
    val sort: CommentsDefaultSort,
    val collapseByDefault: Boolean,
    val hidePlus18Content: Boolean,
    val openSpoilersInDialog: Boolean,
    val showMinifiedImages: Boolean,
    val cutLongComments: Boolean,
    val mediaPreferences: MediaPlayerPreferences,
)

private fun String.htmlEscaped() =
    replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
