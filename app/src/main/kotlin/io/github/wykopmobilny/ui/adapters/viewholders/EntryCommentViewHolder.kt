package io.github.wykopmobilny.ui.adapters.viewholders

import android.content.res.ColorStateList
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.github.aakira.napier.Napier
import kotlinx.datetime.toLocalDateTime
import io.github.wykopmobilny.R
import io.github.wykopmobilny.databinding.CommentListItemBinding
import io.github.wykopmobilny.databinding.EntryCommentMenuBottomsheetBinding
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.models.dataclass.EntryComment
import io.github.wykopmobilny.models.dataclass.drawBadge
import io.github.wykopmobilny.ui.dialogs.confirmationDialog
import io.github.wykopmobilny.ui.fragments.entrycomments.EntryCommentActionListener
import io.github.wykopmobilny.ui.fragments.entrycomments.EntryCommentViewListener
import io.github.wykopmobilny.ui.modules.NewNavigator
import io.github.wykopmobilny.ui.modules.report.ReportType
import io.github.wykopmobilny.ui.widgets.WykopEmbedView
import io.github.wykopmobilny.ui.widgets.bindNoteMenuItem
import io.github.wykopmobilny.ui.widgets.setBlacklistMarker
import io.github.wykopmobilny.ui.widgets.setNoteCard
import io.github.wykopmobilny.utils.api.getGroupColor
import io.github.wykopmobilny.utils.copyText
import io.github.wykopmobilny.utils.getActivityContext
import io.github.wykopmobilny.utils.layoutInflater
import io.github.wykopmobilny.utils.linkhandler.WykopLinkHandler
import io.github.wykopmobilny.utils.textview.prepareBody
import io.github.wykopmobilny.utils.textview.stripWykopFormatting
import io.github.wykopmobilny.utils.usermanager.UserManagerApi

class EntryCommentViewHolder(
    private val binding: CommentListItemBinding,
    private val userManagerApi: UserManagerApi,
    private val navigator: NewNavigator,
    private val linkHandler: WykopLinkHandler,
    private val commentActionListener: EntryCommentActionListener,
    private val commentViewListener: EntryCommentViewListener?,
    private val enableClickListener: Boolean,
) : RecyclableViewHolder(binding.root) {
    companion object {
        const val TYPE_EMBED = 9
        const val TYPE_NORMAL = 10
        const val TYPE_BLOCKED = 11

        /**
         * Inflates correct view (with embed, survey or both) depending on viewType
         */
        fun inflateView(
            parent: ViewGroup,
            viewType: Int,
            userManagerApi: UserManagerApi,
            navigator: NewNavigator,
            linkHandler: WykopLinkHandler,
            commentActionListener: EntryCommentActionListener,
            commentViewListener: EntryCommentViewListener?,
            enableClickListener: Boolean,
        ): EntryCommentViewHolder {
            val view =
                EntryCommentViewHolder(
                    CommentListItemBinding.inflate(parent.layoutInflater, parent, false),
                    userManagerApi,
                    navigator,
                    linkHandler,
                    commentActionListener,
                    commentViewListener,
                    enableClickListener,
                )

            view.type = viewType

            if (viewType == TYPE_EMBED) view.inflateEmbed()

            return view
        }

        fun getViewTypeForEntryComment(comment: EntryComment): Int =
            when {
                comment.deletedReason != null -> TYPE_NORMAL
                comment.isBlocked -> TYPE_BLOCKED
                comment.embed == null -> TYPE_NORMAL
                else -> TYPE_EMBED
            }
    }

    private val userCredentials = userManagerApi.getUserCredentials()
    private val isUserAuthorized = userCredentials != null
    var type: Int = TYPE_NORMAL
    private var isAuthorComment: Boolean = false
    lateinit var embedView: WykopEmbedView

    private val isEmbedViewResized: Boolean
        get() = ::embedView.isInitialized && embedView.resized

    fun bindView(
        comment: EntryComment,
        entryAuthor: Author? = null,
        highlightCommentId: Long = 0,
        openSpoilersDialog: Boolean,
        enableYoutubePlayer: Boolean,
        enableEmbedPlayer: Boolean,
        showAdultContent: Boolean,
        hideNsfw: Boolean,
    ) {
        setupHeader(comment)
        setupButtons(comment)
        setupBody(
            comment = comment,
            entryAuthorNick = comment.entryAuthorNick ?: entryAuthor?.nick,
            openSpoilersDialog = openSpoilersDialog,
            enableYoutubePlayer = enableYoutubePlayer,
            enableEmbedPlayer = enableEmbedPlayer,
            showAdultContent = showAdultContent,
            hideNsfw = hideNsfw,
        )
        isAuthorComment = (entryAuthor?.nick ?: comment.entryAuthorNick) == comment.author.nick
        setStyleForComment(comment, highlightCommentId)
    }

    private fun setupHeader(comment: EntryComment) {
        comment.author.apply {
            binding.avatarView.setAuthor(this)
            binding.avatarView.setOnClickListener { navigator.openProfileActivity(nick) }
            binding.authorTextView.apply {
                text = nick
                setTextColor(context.getGroupColor(group))
                setOnClickListener { navigator.openProfileActivity(nick) }
                setNoteCard(hasNote)
                setBlacklistMarker(blacklistReason)
            }
            binding.patronBadgeTextView.isVisible = badge != null
            badge?.let {
                @Suppress("TooGenericExceptionCaught") // Unknown badge rendering exceptions
                try {
                    badge?.drawBadge(binding.patronBadgeTextView)
                } catch (exception: Exception) {
                    Napier.w("Couldn't draw badge", exception)
                }
            }
            binding.dateTextView.text = comment.date.replace(" temu", "")
            comment.app?.takeIf { it.isNotEmpty() }?.let {
                binding.dateTextView.text =
                    itemView.context.getString(
                        R.string.date_with_user_app,
                        comment.date.replace(" temu", ""),
                        comment.app,
                    )
            }
        }
    }

    private fun setupButtons(comment: EntryComment) {
        val isDeleted = comment.deletedReason != null

        // More options menu - always visible
        binding.moreOptionsTextView.isVisible = true
        binding.moreOptionsTextView.setOnClickListener {
            openOptionsMenu(comment)
        }

        // Only show reply view in entry details
        binding.replyTextView.isVisible = isUserAuthorized && commentViewListener != null
        binding.replyTextView.isEnabled = !isDeleted
        binding.replyTextView.setOnClickListener { commentViewListener?.addReply(comment) }

        // Kontekst watku - osobny ekran ze sciezka w gore, dociagany na zadanie.
        // Widoczny takze dla gosci i pod usunietym komentarzem: rodzice moga istniec dalej.
        // Plaska lista nie mowi, czy komentarz jest odpowiedzia, wiec przycisk jest zawsze -
        // dla komentarza pierwszego poziomu ekran pokaze sam wpis.
        // entryId = 0 oznacza komentarz bez kontekstu wpisu (teoretycznie nieosiagalne -
        // wszystkie mapowania podaja id wpisu) - wtedy zapytanie i tak skonczyloby sie 404.
        binding.threadContextTextView.isVisible = comment.entryId > 0
        binding.threadContextTextView.setOnClickListener {
            navigator.openThreadContext(entryId = comment.entryId, commentId = comment.id)
        }

        // Setup vote button - always visible but disabled if deleted
        binding.voteButton.isVisible = true
        with(binding.voteButton) {
            // Wyłączony też dla własnego komentarza - głosowanie na siebie niemożliwe.
            isEnabled = !isDeleted && comment.author.nick != userManagerApi.getUserCredentials()?.login
            isButtonSelected = comment.isVoted
            voteCount = comment.voteCount
            voteListener = {
                commentActionListener.voteComment(comment)
            }
            unvoteListener = {
                commentActionListener.unvoteComment(comment)
            }
            setup(userManagerApi)
        }

        // Setup share button - always visible but disabled if deleted
        binding.shareTextView.isVisible = true
        binding.shareTextView.isEnabled = !isDeleted
        binding.shareTextView.setOnClickListener {
            navigator.shareUrl(comment.url)
        }
    }

    private fun setupBody(
        comment: EntryComment,
        entryAuthorNick: String?,
        openSpoilersDialog: Boolean,
        enableYoutubePlayer: Boolean,
        enableEmbedPlayer: Boolean,
        showAdultContent: Boolean,
        hideNsfw: Boolean,
    ) {
        val isDeleted = comment.deletedReason != null

        // Show quote button for deleted comments but disabled
        binding.quoteTextView.isVisible = isUserAuthorized
        binding.quoteTextView.isEnabled = !isDeleted
        binding.quoteTextView.setOnClickListener { commentViewListener?.quoteComment(comment) }

        if (isDeleted) {
            setupDeletedBody(comment, entryAuthorNick)
        } else if (comment.body.isNotEmpty()) {
            binding.entryContentTextView.isVisible = true
            resetContentTextViewStyle()
            binding.entryContentTextView.prepareBody(
                comment.body,
                { linkHandler.handleUrl(it) },
                { handleClick(comment) },
                openSpoilersDialog,
            )
        } else {
            binding.entryContentTextView.isVisible = false
        }

        if (!isDeleted && comment.embed != null && type == TYPE_EMBED) {
            embedView.setEmbed(
                embed = comment.embed,
                enableYoutubePlayer = enableYoutubePlayer,
                enableEmbedPlayer = enableEmbedPlayer,
                showAdultContent = showAdultContent,
                hideNsfw = hideNsfw,
                navigator = navigator,
                isNsfw = comment.isNsfw,
                attachments = comment.attachments,
            )
        }

        if (enableClickListener) {
            itemView.setOnClickListener { handleClick(comment) }
        }
    }

    private fun resetContentTextViewStyle() {
        val textColor = TypedValue()
        itemView.context.theme.resolveAttribute(android.R.attr.textColorPrimary, textColor, true)
        binding.entryContentTextView.setTextColor(textColor.data)
        binding.entryContentTextView.setTypeface(null, android.graphics.Typeface.NORMAL)
        binding.entryContentTextView.setOnClickListener(null)
    }

    /**
     * Adnotacja zamiast tresci usunietego komentarza. Gdy znamy nick osoby, ktora
     * usunela, dopisujemy go w nawiasie; bez niego zostaje stare, ogolne brzmienie.
     * Moderatora API nie ujawnia, wiec tam nicka nie ma nigdy.
     */
    private fun setupDeletedBody(
        comment: EntryComment,
        entryAuthorNick: String?,
    ) {
        val context = itemView.context
        val deletedText =
            when (comment.deletedReason) {
                "host" ->
                    entryAuthorNick
                        ?.takeIf { it.isNotBlank() }
                        ?.let { context.getString(R.string.comment_deleted_by_thread_author_nick, it) }
                        ?: context.getString(R.string.comment_deleted_by_host)

                "moderator" -> context.getString(R.string.comment_deleted_by_moderator)
                "author" ->
                    comment.author.nick
                        .takeIf { it.isNotBlank() }
                        ?.let { context.getString(R.string.comment_deleted_by_own_author_nick, it) }
                        ?: context.getString(R.string.comment_deleted_by_author)

                else -> context.getString(R.string.comment_deleted_generic)
            }

        val greyColor = TypedValue()
        context.theme.resolveAttribute(R.attr.textColorGrey, greyColor, true)

        binding.entryContentTextView.isVisible = true
        binding.entryContentTextView.setTextColor(greyColor.data)
        binding.entryContentTextView.text = deletedText
        binding.entryContentTextView.setTypeface(
            binding.entryContentTextView.typeface,
            android.graphics.Typeface.ITALIC,
        )

        if (!comment.slug.isNullOrEmpty()) {
            binding.entryContentTextView.setOnClickListener {
                showSlugDialog(comment.slug)
            }
        } else {
            binding.entryContentTextView.setOnClickListener(null)
        }
    }

    private fun showSlugDialog(slug: String) {
        val context = itemView.getActivityContext() ?: return
        AlertDialog
            .Builder(context)
            .setTitle(R.string.deleted_comment_content)
            .setMessage(slug)
            .setPositiveButton(R.string.close, null)
            .show()
    }

    private fun openOptionsMenu(comment: EntryComment) {
        val activityContext = itemView.getActivityContext()!!
        val dialog = BottomSheetDialog(activityContext)
        val bottomSheetView = EntryCommentMenuBottomsheetBinding.inflate(activityContext.layoutInflater)
        dialog.setContentView(bottomSheetView.root)
        (bottomSheetView.root.parent as View).setBackgroundColor(Color.TRANSPARENT)
        val isDeleted = comment.deletedReason != null
        bottomSheetView.apply {
            author.text = comment.author.nick
            val dateAsString =
                comment.fullDate
                    .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
                    .run {
                        java.time.LocalDateTime
                            .of(year, monthNumber, dayOfMonth, hour, minute, second, nanosecond)
                    }.format(
                        java.time.format.DateTimeFormatter
                            .ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM),
                    )
            date.text = dateAsString
            comment.app?.takeIf { it.isNotEmpty() }?.let {
                date.text =
                    root.context.getString(
                        R.string.date_with_user_app,
                        dateAsString,
                        comment.app,
                    )
            }

            // Notatka o autorze (tylko zalogowani - idzie do /notes). Pierwsza pozycja;
            // etykieta = tresc kursywa / "Dodaj notatke".
            entryCommentMenuNote.isVisible = isUserAuthorized
            if (isUserAuthorized) {
                bindNoteMenuItem(
                    item = entryCommentMenuNote,
                    label = entryCommentMenuNoteLabel,
                    nick = comment.author.nick,
                    dismissMenu = { dialog.dismiss() },
                    onChanged = {
                        // Aktualizujemy backing obiekt autora, nie tylko widok - inaczej
                        // po recyklingu wiersza stary stan znacznika wraca. Konieczne tez
                        // dlatego, ze API v3 nie czysci pola `note` po usunieciu notatki.
                        comment.author.hasNote = it
                        binding.authorTextView.setNoteCard(it)
                    },
                )
            }

            // Copy - visible for all, copies slug if deleted and available
            entryCommentMenuCopy.setOnClickListener {
                val textToCopy =
                    if (isDeleted && !comment.slug.isNullOrEmpty()) {
                        comment.slug
                    } else {
                        comment.body.stripWykopFormatting()
                    }
                it.context.copyText(textToCopy, "entry-comment-body")
                dialog.dismiss()
            }

            entryCommentMenuEdit.setOnClickListener {
                navigator.openEditEntryCommentActivity(
                    comment.body,
                    comment.entryId,
                    comment.id,
                    comment.attachments.ifEmpty { listOfNotNull(comment.embed) },
                )
                dialog.dismiss()
            }

            entryCommentMenuDelete.setOnClickListener {
                confirmationDialog(it.context) {
                    commentActionListener.deleteComment(comment)
                }.show()
                dialog.dismiss()
            }

            // Voters - always visible, even for deleted comments
            entryCommentMenuVoters.setOnClickListener {
                commentActionListener.getVoters(comment)
                dialog.dismiss()
            }

            entryCommentMenuReport.isVisible = !isDeleted && isUserAuthorized
            entryCommentMenuReport.setOnClickListener {
                navigator.openReportScreen(ReportType.EntryComment, comment.id, parentId = comment.entryId)
                dialog.dismiss()
            }

            // O edycji/usuwaniu decyduje backend (editable/deletable) - uwzglednia autorstwo,
            // prawo autora wpisu do usuwania cudzych komentarzy i wygasanie edycji. Brak flagi = nie.
            entryCommentMenuDelete.isVisible = !isDeleted && comment.deletable == true
            entryCommentMenuEdit.isVisible = !isDeleted && comment.editable == true
        }

        val mBehavior = BottomSheetBehavior.from(bottomSheetView.root.parent as View)
        (bottomSheetView.root.parent as View).backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        dialog.setOnShowListener {
            mBehavior.peekHeight = bottomSheetView.root.height
        }
        dialog.show()
    }

    private fun handleClick(comment: EntryComment) {
        if (enableClickListener) {
            navigator.openEntryDetailsActivity(comment.entryId, comment.id)
        }
    }

    fun inflateEmbed() {
        embedView = binding.entryImageViewStub.inflate() as WykopEmbedView
    }

    private fun setStyleForComment(
        comment: EntryComment,
        commentId: Long = -1,
    ) {
        val credentials = userCredentials
        if (credentials != null && credentials.login == comment.author.nick) {
            binding.authorBadgeStrip.isVisible = true
            binding.authorBadgeStrip.setBackgroundColor(ContextCompat.getColor(itemView.context, R.color.colorBadgeOwn))
        } else if (isAuthorComment) {
            binding.authorBadgeStrip.isVisible = true
            binding.authorBadgeStrip.setBackgroundColor(ContextCompat.getColor(itemView.context, R.color.colorBadgeAuthors))
        } else {
            binding.authorBadgeStrip.isVisible = false
        }

        // Komentarz z linku (/wpis/{id}/komentarz/{commentId}): zielony pasek + zolte tlo calego
        // wiersza - jak w komentarzach znalezisk (CommentBindingsV3). Sam pasek byl ledwo widoczny.
        // Wiersze sa recyklingowane, wiec tlo zawsze ustawiamy albo zerujemy.
        if (commentId == comment.id) {
            binding.authorBadgeStrip.isVisible = true
            binding.authorBadgeStrip.setBackgroundColor(ContextCompat.getColor(itemView.context, R.color.plusPressedColor))
            itemView.setBackgroundColor(ContextCompat.getColor(itemView.context, R.color.linkedCommentBackground))
        } else {
            itemView.background = null
        }
    }
}
