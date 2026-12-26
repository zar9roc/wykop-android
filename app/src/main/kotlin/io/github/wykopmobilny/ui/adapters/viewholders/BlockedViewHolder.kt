package io.github.wykopmobilny.ui.adapters.viewholders

import android.content.Context
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import io.github.wykopmobilny.R
import io.github.wykopmobilny.databinding.BlockedEntryViewBinding
import io.github.wykopmobilny.kotlin.BlockReason
import io.github.wykopmobilny.kotlin.ContentVisibility
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.models.dataclass.Entry
import io.github.wykopmobilny.models.dataclass.EntryComment
import io.github.wykopmobilny.models.dataclass.Link
import io.github.wykopmobilny.models.dataclass.LinkCommentV3Item
import io.github.wykopmobilny.ui.widgets.setBlacklistMarker
import io.github.wykopmobilny.utils.api.getGroupColor
import io.github.wykopmobilny.utils.layoutInflater

class BlockedViewHolder(
    private val binding: BlockedEntryViewBinding,
    private val blockListener: (Int) -> Unit,
) : RecyclerView.ViewHolder(binding.root) {
    companion object {
        fun inflateView(
            parent: ViewGroup,
            blockListener: (Int) -> Unit,
        ) = BlockedViewHolder(BlockedEntryViewBinding.inflate(parent.layoutInflater, parent, false), blockListener)
    }

    fun bindView(
        entry: Entry,
        foldedComments: Int = 0,
    ) {
        showText(R.string.collapsed_type_entry, entry.author, entry.blockReason, R.plurals.folded_comments, foldedComments)

        itemView.setOnClickListener {
            entry.visibility = ContentVisibility.Show
            blockListener(bindingAdapterPosition)
        }
    }

    fun bindView(comment: EntryComment) {
        showText(R.string.collapsed_type_comment, comment.author, comment.blockReason)

        itemView.setOnClickListener {
            comment.visibility = ContentVisibility.Show
            blockListener(bindingAdapterPosition)
        }
    }

    fun bindView(link: Link) {
        showText(R.string.collapsed_type_link, link.author, link.blockReason)

        itemView.setOnClickListener {
            link.visibility = ContentVisibility.Show
            blockListener(bindingAdapterPosition)
        }
    }

    fun bindView(
        linkComment: LinkCommentV3Item,
        foldedReplies: Int = 0,
    ) {
        showText(R.string.collapsed_type_comment, linkComment.author, linkComment.blockReason, R.plurals.folded_replies, foldedReplies)

        itemView.setOnClickListener {
            linkComment.visibility = ContentVisibility.Show
            blockListener(bindingAdapterPosition)
        }
    }

    private fun showText(
        type: Int,
        author: Author?,
        reason: BlockReason?,
        foldedLabel: Int = 0,
        foldedCount: Int = 0,
    ) {
        val context = itemView.context
        binding.avatarView.isVisible = author != null
        author?.let(binding.avatarView::setAuthor)
        val nick = "@" + author?.nick.orEmpty()
        val label = context.getString(R.string.collapsed_item_from, context.getString(type), nick)
        val text = SpannableString(context.withFoldedCount(context.withBlockReason(label, reason), foldedLabel, foldedCount))
        val nickStart = label.length - nick.length
        text.setSpan(
            ForegroundColorSpan(context.getGroupColor(author?.group ?: 1)),
            nickStart,
            label.length,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        binding.showHiddenTextView.setText(text, TextView.BufferType.SPANNABLE)
        binding.showHiddenTextView.setBlacklistMarker(author?.blacklistReason)
    }
}

internal fun Context.withBlockReason(
    label: String,
    reason: BlockReason?,
): String {
    val reasonText =
        when (reason) {
            is BlockReason.Blacklist -> getString(R.string.collapsed_reason_blacklist, reason.subject)
            BlockReason.NewUser -> getString(R.string.collapsed_reason_new_user)
            BlockReason.NoTags -> getString(R.string.collapsed_reason_no_tags)
            null -> return label
        }
    return getString(R.string.collapsed_with_reason, label, reasonText)
}

internal fun Context.withFoldedCount(
    label: String,
    pluralRes: Int,
    count: Int,
): String =
    if (count > 0) {
        getString(R.string.collapsed_with_reason, label, resources.getQuantityString(pluralRes, count, count))
    } else {
        label
    }
