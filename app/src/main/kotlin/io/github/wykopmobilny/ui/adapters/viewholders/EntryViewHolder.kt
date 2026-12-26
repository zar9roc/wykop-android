package io.github.wykopmobilny.ui.adapters.viewholders

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.github.wykopmobilny.R
import io.github.wykopmobilny.databinding.EntryListItemBinding
import io.github.wykopmobilny.databinding.EntryMenuBottomsheetBinding
import io.github.wykopmobilny.models.dataclass.Entry
import io.github.wykopmobilny.ui.dialogs.confirmationDialog
import io.github.wykopmobilny.ui.fragments.entries.EntryActionListener
import io.github.wykopmobilny.ui.modules.NewNavigator
import io.github.wykopmobilny.ui.modules.report.ReportType
import io.github.wykopmobilny.ui.widgets.WykopEmbedView
import io.github.wykopmobilny.ui.widgets.survey.SurveyWidget
import io.github.wykopmobilny.utils.copyText
import io.github.wykopmobilny.utils.getActivityContext
import io.github.wykopmobilny.utils.layoutInflater
import io.github.wykopmobilny.utils.linkhandler.WykopLinkHandler
import io.github.wykopmobilny.utils.textview.EllipsizingTextView
import io.github.wykopmobilny.utils.textview.prepareBody
import io.github.wykopmobilny.utils.textview.stripWykopFormatting
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.github.wykopmobilny.utils.usermanager.isUserAuthorized
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

typealias EntryListener = (Entry) -> Unit

class EntryViewHolder(
    private val binding: EntryListItemBinding,
    private val userManagerApi: UserManagerApi,
    private val navigator: NewNavigator,
    private val linkHandler: WykopLinkHandler,
    private val entryActionListener: EntryActionListener,
    private val replyListener: EntryListener?,
    // "Odpowiedz"/"Cytuj" dla wpisu na LISTACH. Osobne od replyListener, bo ten ostatni
    // przelacza viewholder w tryb ekranu szczegolow (wiersz przestaje byc klikalny,
    // tresc nie jest skracana). Na ekranie szczegolow sa null - naglowek wpisu zostaje
    // bez zmian (sam przycisk "Odpowiedz" z paska odpowiedzi).
    private val listReplyListener: EntryListener? = null,
    private val listQuoteListener: EntryListener? = null,
) : RecyclableViewHolder(binding.root) {
    companion object {
        const val TYPE_SURVEY = 4
        const val TYPE_EMBED = 5
        const val TYPE_NORMAL = 6
        const val TYPE_EMBED_SURVEY = 7
        const val TYPE_BLOCKED = 8

        /**
         * Inflates correct view (with embed, survey or both) depending on viewType
         */
        fun inflateView(
            parent: ViewGroup,
            viewType: Int,
            userManagerApi: UserManagerApi,
            navigator: NewNavigator,
            linkHandler: WykopLinkHandler,
            entryActionListener: EntryActionListener,
            replyListener: EntryListener?,
            listReplyListener: EntryListener? = null,
            listQuoteListener: EntryListener? = null,
        ): EntryViewHolder {
            val view =
                EntryViewHolder(
                    binding = EntryListItemBinding.inflate(parent.layoutInflater, parent, false),
                    userManagerApi = userManagerApi,
                    navigator = navigator,
                    linkHandler = linkHandler,
                    entryActionListener = entryActionListener,
                    replyListener = replyListener,
                    listReplyListener = listReplyListener,
                    listQuoteListener = listQuoteListener,
                )

            view.itemView.tag =
                if (replyListener == null) {
                    SEPARATOR_SMALL
                } else {
                    SEPARATOR_NORMAL
                }

            view.type = viewType

            when (viewType) {
                TYPE_SURVEY -> {
                    view.inflateSurvey()
                }

                TYPE_EMBED -> {
                    view.inflateEmbed()
                }

                TYPE_EMBED_SURVEY -> {
                    view.inflateEmbed()
                    view.inflateSurvey()
                }
            }
            return view
        }

        fun getViewTypeForEntry(entry: Entry): Int =
            if (entry.isBlocked) {
                TYPE_BLOCKED
            } else if (entry.embed != null && entry.survey != null) {
                TYPE_EMBED_SURVEY
            } else if (entry.embed == null && entry.survey != null) {
                TYPE_SURVEY
            } else if (entry.embed != null && entry.survey == null) {
                TYPE_EMBED
            } else {
                TYPE_NORMAL
            }
    }

    var type: Int = TYPE_NORMAL
    lateinit var embedView: WykopEmbedView
    private lateinit var surveyView: SurveyWidget
    private val enableClickListener: Boolean
        get() = replyListener == null

    fun bindView(
        entry: Entry,
        cutLongEntries: Boolean,
        openSpoilersDialog: Boolean,
        enableYoutubePlayer: Boolean,
        enableEmbedPlayer: Boolean,
        showAdultContent: Boolean,
        hideNsfw: Boolean,
    ) {
        setupHeader(entry)
        setupButtons(entry)
        setupBody(
            entry = entry,
            cutLongEntries = cutLongEntries,
            openSpoilersDialog = openSpoilersDialog,
            enableYoutubePlayer = enableYoutubePlayer,
            enableEmbedPlayer = enableEmbedPlayer,
            showAdultContent = showAdultContent,
            hideNsfw = hideNsfw,
        )
    }

    private fun setupHeader(entry: Entry) {
        binding.authorHeaderView.setAuthorData(entry.author, entry.date, entry.app)
    }

    private fun setupButtons(entry: Entry) {
        binding.moreOptionsTextView.setOnClickListener {
            openOptionsMenu(entry)
        }

        // Show comments count
        with(binding.commentsCountTextView) {
            text = entry.commentsCount.toString()
            setOnClickListener {
                handleClick(entry)
            }
        }

        // "Odpowiedz": na ekranie wpisu uzupelnia pasek odpowiedzi (replyListener),
        // na listach przenosi na ekran wpisu z gotowym polem (listReplyListener).
        val replyAction = replyListener ?: listReplyListener
        val canComment = userManagerApi.isUserAuthorized() && entry.isCommentingPossible
        binding.replyTextView.isVisible = replyAction != null && canComment
        binding.replyTextView.setOnClickListener { replyAction?.invoke(entry) }

        // "Cytuj" tylko na listach - ekran wpisu ma cytowanie w pasku odpowiedzi.
        binding.quoteTextView.isVisible = listQuoteListener != null && canComment
        binding.quoteTextView.setOnClickListener { listQuoteListener?.invoke(entry) }

        itemView.setOnClickListener {
            handleClick(entry)
        }

        // Setup vote button
        with(binding.voteButton) {
            // Głosowanie na własny wpis niemożliwe - przycisk wyłączony.
            isEnabled = entry.author.nick != userManagerApi.getUserCredentials()?.login
            isButtonSelected = entry.isVoted
            voteCount = entry.voteCount
            voteListener = {
                entryActionListener.voteEntry(entry)
            }
            unvoteListener = {
                entryActionListener.unvoteEntry(entry)
            }
            setup(userManagerApi)
        }

        // Setup favorite button
        with(binding.favoriteButton) {
            isVisible = userManagerApi.isUserAuthorized()
            isFavorite = entry.isFavorite
            setOnClickListener {
                entryActionListener.markFavorite(entry)
            }
        }

        // Setup share button
        binding.shareTextView.setOnClickListener {
            navigator.shareUrl(entry.url)
        }
    }

    private fun deletedAnnotation(): CharSequence {
        val context = itemView.context
        val greyColor = TypedValue()
        context.theme.resolveAttribute(R.attr.textColorGrey, greyColor, true)
        return SpannableString(context.getString(R.string.entry_deleted)).apply {
            setSpan(ForegroundColorSpan(greyColor.data), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.ITALIC), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun setupBody(
        entry: Entry,
        cutLongEntries: Boolean,
        openSpoilersDialog: Boolean,
        enableYoutubePlayer: Boolean,
        enableEmbedPlayer: Boolean,
        showAdultContent: Boolean,
        hideNsfw: Boolean,
    ) {
        if (entry.isDeleted) {
            with(binding.entryContentTextView) {
                isVisible = true
                text = deletedAnnotation()
            }
        } else if (entry.body.isNotEmpty()) {
            with(binding.entryContentTextView) {
                isVisible = true
                if (replyListener == null && cutLongEntries && entry.collapsed) {
                    maxLines = EllipsizingTextView.MAX_LINES
                    ellipsize = TextUtils.TruncateAt.END
                }

                // Setup unEllipsize listener, handle clicks
                prepareBody(
                    entry.body,
                    { linkHandler.handleUrl(it) },
                    {
                        if (enableClickListener && !isEllipsized) {
                            handleClick(entry)
                        } else if (enableClickListener) {
                            entry.collapsed = false
                            maxLines = Int.MAX_VALUE
                            ellipsize = null
                        }
                    },
                    openSpoilersDialog,
                )
            }
        } else {
            binding.entryContentTextView.isVisible = false
        }

        itemView.setOnClickListener { handleClick(entry) }

        if (type == TYPE_EMBED_SURVEY || type == TYPE_EMBED) {
            embedView.setEmbed(
                embed = entry.embed!!,
                enableYoutubePlayer = enableYoutubePlayer,
                enableEmbedPlayer = enableEmbedPlayer,
                showAdultContent = showAdultContent,
                hideNsfw = hideNsfw,
                navigator = navigator,
                isNsfw = entry.isNsfw,
                attachments = entry.attachments,
            )
        }

        // Show survey
        if (type == TYPE_SURVEY || type == TYPE_EMBED_SURVEY) {
            if (entry.survey != null) {
                surveyView.voteAnswerListener = {
                    entryActionListener.voteSurvey(entry, it)
                }
                // Wlasnej ankiety nie glosujemy - chowamy radio buttony.
                val isOwnSurvey = entry.author.nick == userManagerApi.getUserCredentials()?.login
                surveyView.setSurvey(entry.survey!!, userManagerApi, isOwnSurvey)
            }
        }
    }

    private fun openOptionsMenu(entry: Entry) {
        val activityContext = itemView.getActivityContext()!!
        val dialog = BottomSheetDialog(activityContext)
        val bottomSheetView = EntryMenuBottomsheetBinding.inflate(activityContext.layoutInflater)
        dialog.setContentView(bottomSheetView.root)
        (bottomSheetView.root.parent as View).setBackgroundColor(Color.TRANSPARENT)
        val isAuthorized = userManagerApi.isUserAuthorized()
        bottomSheetView.apply {
            author.text = entry.author.nick
            val localDateTime = Instant.ofEpochMilli(entry.fullDate.toEpochMilliseconds()).atZone(ZoneId.systemDefault())
            val dateAsString = localDateTime.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM))
            date.text = dateAsString
            entry.app?.takeIf { it.isNotEmpty() }?.let {
                date.text =
                    activityContext.getString(
                        R.string.date_with_user_app,
                        dateAsString,
                        entry.app,
                    )
            }

            // Notatki wymagają zalogowania (idą do /notes) - niezalogowany nie widzi opcji.
            entryMenuNote.isVisible = isAuthorized
            if (isAuthorized) {
                io.github.wykopmobilny.ui.widgets.bindNoteMenuItem(
                    item = entryMenuNote,
                    label = entryMenuNoteLabel,
                    nick = entry.author.nick,
                    dismissMenu = { dialog.dismiss() },
                    onChanged = {
                        // Aktualizujemy backing obiekt autora, nie tylko widok - inaczej
                        // po recyklingu wiersza stary stan znacznika wraca. Konieczne tez
                        // dlatego, ze API v3 nie czysci pola `note` po usunieciu notatki.
                        entry.author.hasNote = it
                        binding.authorHeaderView.refreshNoteCard(it)
                    },
                )
            }

            entryMenuCopy.setOnClickListener {
                it.context.copyText(entry.body.stripWykopFormatting(), "entry-body")
                dialog.dismiss()
            }

            entryMenuCopyEntryUrl.setOnClickListener {
                it.context.copyText(entry.url, "entry-url")
                dialog.dismiss()
            }

            entryMenuEdit.setOnClickListener {
                navigator.openEditEntryActivity(
                    body = entry.body,
                    entryId = entry.id,
                    attachments = entry.attachments.ifEmpty { listOfNotNull(entry.embed) },
                    surveyKey = entry.survey?.key,
                )
                dialog.dismiss()
            }

            entryMenuDelete.setOnClickListener {
                confirmationDialog(it.context) {
                    entryActionListener.deleteEntry(entry)
                }.show()
                dialog.dismiss()
            }

            entryMenuReport.isVisible = isAuthorized
            entryMenuReport.setOnClickListener {
                navigator.openReportScreen(ReportType.Entry, entry.id)
                dialog.dismiss()
            }

            entryMenuVoters.setOnClickListener {
                entryActionListener.getVoters(entry)
                dialog.dismiss()
            }

            // Obserwowanie dyskusji (powiadomienia o nowych komentarzach) - tylko zalogowani.
            entryMenuObserveDiscussion.isVisible = isAuthorized
            entryMenuObserveDiscussionLabel.setText(
                if (entry.isObservedDiscussion) R.string.unobserve_discussion else R.string.observe_discussion,
            )
            entryMenuObserveDiscussion.setOnClickListener {
                entryActionListener.observeDiscussion(entry)
                dialog.dismiss()
            }

            // O edycji/usuwaniu decyduje backend (editable/deletable) - uwzglednia autorstwo
            // i np. wygasanie edycji po czasie. Brak flagi = brak uprawnienia.
            entryMenuDelete.isVisible = entry.deletable == true
            entryMenuEdit.isVisible = entry.editable == true
        }

        val mBehavior = BottomSheetBehavior.from(bottomSheetView.root.parent as View)
        (bottomSheetView.root.parent as View).backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        dialog.setOnShowListener {
            mBehavior.peekHeight = bottomSheetView.root.height
        }
        dialog.show()
    }

    private fun handleClick(entry: Entry) {
        if (enableClickListener) {
            navigator.openEntryDetailsActivity(entry.id, entry.embed?.isRevealed ?: false)
        }
    }

    fun inflateEmbed() {
        embedView = binding.entryImageViewStub.inflate() as WykopEmbedView
    }

    fun inflateSurvey() {
        surveyView = binding.surveyStub.inflate() as SurveyWidget
    }
}
