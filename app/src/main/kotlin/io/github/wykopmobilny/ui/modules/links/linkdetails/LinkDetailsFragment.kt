package io.github.wykopmobilny.ui.modules.links.linkdetails

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.core.os.BundleCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import dagger.android.support.AndroidSupportInjection
import io.github.wykopmobilny.api.suggest.SuggestApi
import io.github.wykopmobilny.api.links.LinksApi
import io.github.wykopmobilny.models.dataclass.LinkCommentV3Item
import io.github.wykopmobilny.ui.widgets.InputToolbar
import io.github.wykopmobilny.ui.widgets.InputToolbarListener
import io.github.wykopmobilny.api.PhotoSource
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.github.wykopmobilny.utils.usermanager.isUserAuthorized
import javax.inject.Inject
import kotlinx.coroutines.rx2.await
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.Adapter.StateRestorationPolicy
import com.github.wykopmobilny.ui.components.utils.dpToPx
import io.github.aakira.napier.Napier
import io.github.wykopmobilny.R
import io.github.wykopmobilny.databinding.ActivityLinkDetailsBinding
import io.github.wykopmobilny.debug.DiagnosticCheckpoint
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.domain.linkdetails.LinkCommentsPager
import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsComponent
import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsKey
import io.github.wykopmobilny.links.details.LinkDetailsHeaderUi
import io.github.wykopmobilny.ui.base.components.ContextMenuOptionUi
import io.github.wykopmobilny.utils.InjectableViewModel
import io.github.wykopmobilny.utils.bindings.bindBackButton
import io.github.wykopmobilny.utils.bindings.collectErrorDialog
import io.github.wykopmobilny.utils.bindings.collectInfoDialog
import io.github.wykopmobilny.utils.bindings.collectOptionPicker
import io.github.wykopmobilny.utils.bindings.collectSnackbar
import io.github.wykopmobilny.utils.bindings.collectSwipeRefresh
import io.github.wykopmobilny.utils.bindings.drawableRes
import io.github.wykopmobilny.utils.longArgument
import io.github.wykopmobilny.utils.recyclerview.ViewHolderDependentItemDecorator
import io.github.wykopmobilny.utils.longArgumentNullable
import io.github.wykopmobilny.utils.stringArgumentNullable
import io.github.wykopmobilny.utils.viewModelWrapperFactoryKeyed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Suppress("InjectDispatcher")
internal class LinkDetailsFragment : Fragment(R.layout.activity_link_details) {
    private var sortClickAction: (() -> Unit)? = null

    @Inject
    lateinit var userManagerApi: UserManagerApi

    @Inject
    lateinit var suggestApi: SuggestApi

    @Inject
    lateinit var linksApi: LinksApi

    private var inputToolbar: InputToolbar? = null
    private var commentsRefreshAction: (() -> Unit)? = null
    private var commentsPager: LinkCommentsPager? = null
    private var cameraPhotoUri: Uri? = null

    // null = komentarz poleci na poziom glowny znaleziska; inaczej odpowiedz w watku.
    private var replyThread: LinkCommentThread? = null

    private val galleryPicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            uri?.let { inputToolbar?.addPhoto(it) }
        }
    private val cameraCapture =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            if (saved) cameraPhotoUri?.let { inputToolbar?.addPhoto(it) }
        }

    var linkId by longArgument("linkId")
    var commentId by longArgumentNullable("commentId")

    // Wejscie z listy (np. profil) przez "Odpowiedz"/"Cytuj" pod komentarzem: watek, do ktorego
    // poleci odpowiedz, i tresc do wstawienia w pole - jak na ekranie wpisu (EntryDetailsFragment).
    // Stosowane raz przy konfiguracji paska, potem czyszczone (nie wracaja po obrocie).
    private var replyThreadId by longArgumentNullable("replyThreadId")
    private var replyThreadAuthor by stringArgumentNullable("replyThreadAuthor")
    private var replyToAuthor by stringArgumentNullable("replyToAuthor")
    private var quoteAuthor by stringArgumentNullable("quoteAuthor")
    private var quoteBody by stringArgumentNullable("quoteBody")

    private val key
        get() =
            LinkDetailsKey(
                linkId = linkId,
                initialCommentId = commentId,
            )

    override fun onAttach(context: Context) {
        AndroidSupportInjection.inject(this)
        super.onAttach(context)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        val viewModel by viewModels<InjectableViewModel<LinkDetailsComponent>> {
            viewModelWrapperFactoryKeyed<LinkDetailsKey, LinkDetailsComponent>(key = key)
        }
        val getLinkDetails = viewModel.dependency.getLinkDetails()
        val pager = viewModel.dependency.linkCommentsPager()
        commentsPager = pager
        val binding = ActivityLinkDetailsBinding.bind(view)
        val toolbar = binding.toolbar.root as Toolbar
        toolbar.bindBackButton(activity = activity)
        setupSortMenu(toolbar)
        val adapter = setupCommentInput(binding)
        savedInstanceState?.let(::restoreComposerState)
        adapter.stateRestorationPolicy = StateRestorationPolicy.PREVENT_WHEN_EMPTY
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        // Separatory watkow (komentarz glowny + odpowiedzi) - ten sam dekorator co
        // na listach mieszanych, sterowany tagiem itemView ustawianym w adapterze.
        binding.recyclerView.addItemDecoration(ViewHolderDependentItemDecorator(requireContext()))
        binding.recyclerView.adapter = adapter
        // Leniwe ładowanie: kolejne strony wątków przy scrollu do dołu, a odpowiedzi
        // dla wątków wchodzących w viewport (dedup i priorytet obsługuje pager).
        binding.recyclerView.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(
                    recyclerView: RecyclerView,
                    dx: Int,
                    dy: Int,
                ) {
                    triggerLazyCommentLoads(recyclerView, adapter, pager)
                }
            },
        )
        (binding.recyclerView.itemAnimator as? DefaultItemAnimator)?.let { animator ->
            animator.moveDuration =
                (resources.getInteger(android.R.integer.config_shortAnimTime) / 1.5).toLong()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val shared =
                    getLinkDetails()
                        .flowOn(AppDispatchers.Default)
                        .stateIn(this)

                launch {
                    val adapterList =
                        shared
                            .map { it.toAdapterListV3() }
                            .flowOn(AppDispatchers.Default)

                    val targetCommentId = commentId
                    if (savedInstanceState == null && targetCommentId != null) {
                        // Osobna korutyna - finder nie moze blokowac renderowania listy
                        // (komentarze z odpowiedziami doplywaja progresywnie, docelowy
                        // watek moze pojawic sie dopiero po kilkunastu sekundach).
                        // withTimeoutOrNull + first() zamiast stateIn: stateIn odpala w scope
                        // niekonczaca sie korutyne, przez co withTimeout ZAWSZE konczyl sie
                        // TimeoutCancellationException i ubijal caly kolektor listy.
                        launch {
                            val target =
                                withTimeoutOrNull(SCROLL_TO_COMMENT_TIMEOUT_MS) {
                                    adapterList
                                        .mapNotNull { list ->
                                            list
                                                .indexOfFirst { item ->
                                                    when (item) {
                                                        is LinkDetailsListItem.Header -> {
                                                            false
                                                        }

                                                        is LinkDetailsListItem.ParentComment -> {
                                                            item.id == targetCommentId
                                                        }

                                                        is LinkDetailsListItem.ReplyComment -> {
                                                            item.id == targetCommentId
                                                        }
                                                    }
                                                }.takeIf { it >= 0 }
                                                ?.let { position -> position to list }
                                        }.first()
                                }
                            if (target != null) {
                                val (position, list) = target
                                // Jednorazowa nawigacja: bez wyczyszczenia argumentu kazdy powrot
                                // do widoku (repeatOnLifecycle RESUMED) scrollowalby od nowa.
                                commentId = null
                                adapter.submitList(list) {
                                    val layoutManager =
                                        checkNotNull(binding.recyclerView.layoutManager)
                                            as LinearLayoutManager
                                    layoutManager.scrollToPositionWithOffset(
                                        position,
                                        8.dpToPx(resources),
                                    )
                                    DiagnosticCheckpoint.log(
                                        "LinkDetails",
                                        "Scrolled to comment: commentId=$targetCommentId, position=$position",
                                    )
                                }
                            } else {
                                Napier.w("Couldn't find target comment key=$key within timeout")
                            }
                        }
                    }
                    // Po odswiezeniu (swipe / nowy komentarz) lista moze sie nie zmienic, wiec
                    // submitList nie odpali - odpowiedzi widocznych watkow pobieramy na sygnal pagera.
                    launch {
                        pager.refreshes.collect {
                            triggerLazyCommentLoads(binding.recyclerView, adapter, pager)
                        }
                    }
                    adapterList.collect {
                        adapter.submitList(it) {
                            // Po zastosowaniu listy dociągnij odpowiedzi dla widocznych wątków.
                            triggerLazyCommentLoads(binding.recyclerView, adapter, pager)
                        }
                        DiagnosticCheckpoint.log(
                            "LinkDetails",
                            "Adapter list updated: ${it.size} items",
                        )
                    }
                }
                launch {
                    shared.map { it.errorDialog }.collectErrorDialog(view.context)
                }
                launch {
                    shared.map { it.infoDialog }.collectInfoDialog(view.context)
                }
                launch {
                    shared.map { it.swipeRefresh }.collectSwipeRefresh(binding.swiperefresh)
                }
                launch {
                    shared.map { it.picker }.collectOptionPicker(view.context)
                }
                launch {
                    shared.map { it.snackbar }.collectSnackbar(view)
                }
                launch {
                    shared.collect { ui ->
                        commentsRefreshAction = ui.swipeRefresh.refreshAction
                        binding.loadingView.isVisible = ui.isInitialLoading
                        val loadError = ui.loadError
                        binding.loadErrorView.isVisible = loadError != null
                        binding.recyclerView.isInvisible = ui.isInitialLoading || loadError != null
                        if (loadError != null) {
                            binding.loadErrorMessage.text = loadError.message
                            binding.loadErrorRetryButton.setOnClickListener { loadError.retryAction() }
                        }
                        bindContextMenu(toolbar, ui.contextMenuOptions)
                        val header = ui.header
                        if (header is LinkDetailsHeaderUi.WithData) {
                            bindSortMenu(header)
                            DiagnosticCheckpoint.log(
                                "LinkDetails",
                                "Header loaded: title=${header.title}, votes=${header.voteCount.count}, " +
                                    "comments=${header.commentsCount.label}",
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Wiaze InputToolbar (pole odpowiedzi) i tworzy adapter z akcjami
     * Odpowiedz/Cytat. Dla niezalogowanych pole jest ukryte, a przyciski
     * w komentarzach niewidoczne (callbacki = null).
     */
    private fun setupCommentInput(binding: ActivityLinkDetailsBinding): LinkDetailsAdapterV3 {
        val toolbar = binding.inputToolbar
        inputToolbar = toolbar
        if (!userManagerApi.isUserAuthorized()) {
            toolbar.hide()
            return LinkDetailsAdapterV3()
        }
        toolbar.setup(userManagerApi, suggestApi)
        toolbar.inputToolbarListener =
            object : InputToolbarListener {
                // Komentarze znalezisk przyjmuja jedno zdjecie (pole "photo") - limit paska to 1.
                override fun sendPhotos(
                    photos: List<PhotoSource>,
                    body: String,
                    containsAdultContent: Boolean,
                    embedUrl: String?,
                ) = sendComment(body, containsAdultContent) {
                    val parentId = replyThread?.parentId
                    when (val photo = photos.firstOrNull()) {
                        is PhotoSource.File ->
                            if (parentId == null) {
                                linksApi.commentAdd(body, containsAdultContent, photo.file, linkId, embedUrl)
                            } else {
                                linksApi.commentAdd(body, containsAdultContent, photo.file, linkId, parentId, embedUrl)
                            }

                        else -> {
                            val photoUrl = (photo as? PhotoSource.Url)?.url
                            if (parentId == null) {
                                linksApi.commentAdd(body, photoUrl, containsAdultContent, linkId, embedUrl)
                            } else {
                                linksApi.commentAdd(body, photoUrl, containsAdultContent, linkId, parentId, embedUrl)
                            }
                        }
                    }
                }

                override fun openGalleryImageChooser() {
                    galleryPicker.launch("image/*")
                }

                override fun openCamera(uri: Uri) {
                    cameraPhotoUri = uri
                    cameraCapture.launch(uri)
                }
            }
        applyPendingReply(toolbar)
        return LinkDetailsAdapterV3(
            onReplyComment = { author, thread ->
                setReplyThread(thread)
                toolbar.addAddressant(author)
            },
            onQuoteComment = { author, body, thread ->
                setReplyThread(thread)
                toolbar.addQuoteText(body, author)
            },
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable(STATE_CAMERA_URI, cameraPhotoUri)
        replyThread?.let { thread ->
            outState.putLong(STATE_REPLY_THREAD_ID, thread.parentId)
            outState.putString(STATE_REPLY_THREAD_AUTHOR, thread.parentAuthor)
        }
    }

    private fun restoreComposerState(state: Bundle) {
        cameraPhotoUri = BundleCompat.getParcelable(state, STATE_CAMERA_URI, Uri::class.java)
        if (state.containsKey(STATE_REPLY_THREAD_ID) && userManagerApi.isUserAuthorized()) {
            setReplyThread(
                LinkCommentThread(
                    parentId = state.getLong(STATE_REPLY_THREAD_ID),
                    parentAuthor = state.getString(STATE_REPLY_THREAD_AUTHOR).orEmpty(),
                ),
            )
        }
    }

    /** Wolane przez LinkDetailsActivityV2 po powrocie z edycji komentarza - ta sama akcja co swipe-refresh. */
    fun onCommentEdited() {
        commentsRefreshAction?.invoke()
    }

    /**
     * "Odpowiedz"/"Cytuj" przekazane z listy: ustawia watek i wstawia adresata albo cytat -
     * dokladnie to, co robia przyciski pod komentarzem na tym ekranie.
     */
    private fun applyPendingReply(toolbar: InputToolbar) {
        val threadId = replyThreadId ?: return
        setReplyThread(LinkCommentThread(parentId = threadId, parentAuthor = replyThreadAuthor.orEmpty()))
        val quotedAuthor = quoteAuthor
        val quotedBody = quoteBody
        val repliedAuthor = replyToAuthor
        when {
            quotedAuthor != null && quotedBody != null -> toolbar.addQuoteText(quotedBody, quotedAuthor)
            repliedAuthor != null -> toolbar.addAddressant(repliedAuthor)
        }
        replyThreadId = null
        replyThreadAuthor = null
        replyToAuthor = null
        quoteAuthor = null
        quoteBody = null
    }

    /**
     * Ustawia watek, do ktorego poleci komentarz, i pokazuje pasek nad polem
     * tekstowym. "X" na pasku wraca do komentarza glownego.
     */
    private fun setReplyThread(thread: LinkCommentThread?) {
        replyThread = thread
        thread?.let { commentsPager?.expandThread(it.parentId) }
        // Autor watku moze byc nieznany (wejscie z listy bez wiersza rodzica) - wtedy
        // odpowiedz i tak trafia do watku, tylko bez paska "w watku @nick".
        inputToolbar?.setReplyContext(thread?.parentAuthor?.takeIf { it.isNotBlank() }) { setReplyThread(null) }
    }

    private fun sendComment(
        body: String,
        containsAdultContent: Boolean,
        request: () -> io.reactivex.Single<LinkCommentV3Item>,
    ) {
        if (body.isBlank()) return
        val toolbar = inputToolbar ?: return
        toolbar.showProgress(true)
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { request().subscribeOn(io.reactivex.schedulers.Schedulers.io()).await() }
                .onSuccess { posted ->
                    commentsPager?.onCommentPosted(linkId, posted.response, replyThread?.parentId)
                    replyThread?.let { commentsPager?.expandThread(it.parentId) }
                    toolbar.resetState()
                    setReplyThread(null)
                    // Odswiezenie listy przez akcje domeny (ta sama co swipe-refresh).
                    commentsRefreshAction?.invoke()
                }.onFailure { failure ->
                    toolbar.showProgress(false)
                    Napier.w("Nie udalo sie dodac komentarza", failure)
                    android.widget.Toast
                        .makeText(requireContext(), "Nie udało się dodać komentarza", android.widget.Toast.LENGTH_SHORT)
                        .show()
                }
        }
    }

    private fun bindContextMenu(
        toolbar: Toolbar,
        options: List<ContextMenuOptionUi>,
    ) {
        val menu = toolbar.menu
        // Keep sort menu item, clear only dynamic context menu items
        val itemsToRemove = mutableListOf<MenuItem>()
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i)
            if (item.itemId != SORT_MENU_ID) {
                itemsToRemove.add(item)
            }
        }
        for (item in itemsToRemove) {
            menu.removeItem(item.itemId)
        }

        for (menuOption in options) {
            val item = menu.add(Menu.NONE, Menu.NONE, Menu.NONE, menuOption.label)
            item.setOnMenuItemClickListener {
                menuOption.onClick()
                true
            }
            val iconRes = menuOption.icon?.drawableRes
            if (iconRes != null) {
                item.setIcon(iconRes)
                item.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            }
        }
    }

    private fun setupSortMenu(toolbar: Toolbar) {
        toolbar.menu
            .add(Menu.NONE, SORT_MENU_ID, Menu.NONE, "Sortuj")
            .setIcon(io.github.wykopmobilny.ui.base.android.R.drawable.ic_sort)
            .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
        toolbar.setOnMenuItemClickListener { menuItem ->
            if (menuItem.itemId == SORT_MENU_ID) {
                sortClickAction?.invoke()
                true
            } else {
                false
            }
        }
    }

    private fun bindSortMenu(header: LinkDetailsHeaderUi.WithData) {
        sortClickAction = header.commentsSort.clickAction
    }

    /**
     * Wyzwala leniwe doładowania: kolejną stronę wątków przy zbliżaniu się do dołu
     * oraz odpowiedzi dla widocznych wątków, które ich jeszcze nie mają. Pager sam
     * deduplikuje i pomija już załadowane, więc można wołać przy każdym scrollu.
     */
    private fun triggerLazyCommentLoads(
        recyclerView: RecyclerView,
        adapter: LinkDetailsAdapterV3,
        pager: LinkCommentsPager,
    ) {
        val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return
        if (adapter.itemCount == 0) return
        val last = layoutManager.findLastVisibleItemPosition()
        if (last == RecyclerView.NO_POSITION) return
        if (last >= adapter.itemCount - LOAD_MORE_THRESHOLD) {
            pager.loadMoreTopLevel(linkId)
        }
        val first = layoutManager.findFirstVisibleItemPosition().coerceAtLeast(0)
        for (position in first..last) {
            val item = adapter.currentList.getOrNull(position)
            // Takze watki z odpowiedziami w cache - po odswiezeniu moga byc nieaktualne.
            // Pager pobiera kazdy watek raz na odswiezenie.
            if (item is LinkDetailsListItem.ParentComment && !item.comment.isCollapsed) {
                pager.loadReplies(linkId, item.id, showProgress = item.comment.awaitsReplies)
            }
        }
    }

    companion object {
        private const val SORT_MENU_ID = 9999
        private const val STATE_CAMERA_URI = "STATE_CAMERA_URI"
        private const val STATE_REPLY_THREAD_ID = "STATE_REPLY_THREAD_ID"
        private const val STATE_REPLY_THREAD_AUTHOR = "STATE_REPLY_THREAD_AUTHOR"
        // Ile pozycji przed końcem listy zacząć dociągać kolejną stronę wątków.
        private const val LOAD_MORE_THRESHOLD = 3
        // Komentarze + odpowiedzi laduja sie w wielu requestach, a API potrafi
        // przytrzymac pojedynczy request (rate limiting) - scroll odpala sie gdy tylko
        // docelowy watek doplynie, wiec dlugi timeout nie blokuje niczego.
        private const val SCROLL_TO_COMMENT_TIMEOUT_MS = 30_000L

        fun newInstance(
            linkId: Long,
            commentId: Long?,
            reply: PendingLinkReply? = null,
        ): LinkDetailsFragment =
            LinkDetailsFragment().apply {
                this.linkId = linkId
                this.commentId = commentId
                if (reply != null) {
                    replyThreadId = reply.threadId
                    replyThreadAuthor = reply.threadAuthor
                    replyToAuthor = reply.replyToAuthor
                    quoteAuthor = reply.quoteAuthor
                    quoteBody = reply.quoteBody
                }
            }
    }
}
