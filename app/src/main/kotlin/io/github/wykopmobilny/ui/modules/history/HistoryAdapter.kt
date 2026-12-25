package io.github.wykopmobilny.ui.modules.history

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import io.github.wykopmobilny.data.storage.api.HistoryEntity
import io.github.wykopmobilny.databinding.HistoryHeaderListItemBinding
import io.github.wykopmobilny.databinding.HistoryListItemBinding
import io.github.wykopmobilny.utils.api.getGroupColor
import io.github.wykopmobilny.utils.loadImage
import io.github.wykopmobilny.utils.loadImageThumbnail
import io.github.wykopmobilny.utils.nickColorInt
import me.zhanghai.android.fastscroll.PopupTextProvider
import io.github.wykopmobilny.ui.base.android.R as BaseR

internal class HistoryAdapter(
    private val onClick: (HistoryEntity) -> Unit,
    private val onLongClick: (HistoryEntity) -> Unit,
) : ListAdapter<HistoryItem, RecyclerView.ViewHolder>(Diff),
    PopupTextProvider {
    fun rowAt(position: Int): HistoryEntity? = (currentList.getOrNull(position) as? HistoryItem.Row)?.entity

    override fun getItemViewType(position: Int) =
        when (getItem(position)) {
            is HistoryItem.Header -> TYPE_HEADER
            is HistoryItem.Row -> TYPE_ROW
        }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderViewHolder(HistoryHeaderListItemBinding.inflate(inflater, parent, false))
        } else {
            RowViewHolder(HistoryListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
    ) {
        when (val item = getItem(position)) {
            is HistoryItem.Header -> (holder as HeaderViewHolder).binding.historyHeader.text = item.label
            is HistoryItem.Row -> (holder as RowViewHolder).bind(item)
        }
    }

    override fun getPopupText(
        view: View,
        position: Int,
    ): CharSequence =
        when (val item = currentList.getOrNull(position)) {
            is HistoryItem.Row -> item.bubble
            is HistoryItem.Header -> (currentList.getOrNull(position + 1) as? HistoryItem.Row)?.bubble ?: item.label
            null -> ""
        }

    class HeaderViewHolder(
        val binding: HistoryHeaderListItemBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    inner class RowViewHolder(
        private val binding: HistoryListItemBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: HistoryItem.Row) {
            val entity = item.entity
            val isLink = entity.type == HISTORY_TYPE_LINK
            val context = binding.root.context

            binding.avatar.isVisible = !isLink
            binding.thumbnail.isVisible = isLink
            binding.author.isVisible = !isLink
            binding.domain.isVisible = isLink && !entity.domain.isNullOrBlank()
            binding.domain.text = entity.domain
            binding.title.text = entity.title
            binding.title.isVisible = entity.title.isNotBlank()
            binding.time.text = item.time

            if (isLink) {
                Glide.with(binding.avatar).clear(binding.avatar)
                val thumbnailUrl = entity.thumbnailUrl
                if (thumbnailUrl.isNullOrBlank()) {
                    Glide.with(binding.thumbnail).clear(binding.thumbnail)
                } else {
                    binding.thumbnail.loadImageThumbnail(thumbnailUrl)
                }
            } else {
                Glide.with(binding.thumbnail).clear(binding.thumbnail)
                val avatarUrl = entity.avatarUrl
                if (avatarUrl.isNullOrBlank()) {
                    Glide.with(binding.avatar).clear(binding.avatar)
                    binding.avatar.setImageResource(BaseR.drawable.avatar)
                } else {
                    val isGif = avatarUrl.substringBefore('?').endsWith(".gif", ignoreCase = true)
                    binding.avatar.loadImage(avatarUrl, renderParams = "q80".takeUnless { isGif })
                }
                binding.author.text = "@${entity.authorNick.orEmpty()}"
                binding.author.setTextColor(
                    context.nickColorInt(entity.authorColor)
                        ?: when (entity.authorColor) {
                            "banned", "removed" -> context.getGroupColor(GROUP_BANNED)
                            else -> context.getGroupColor(GROUP_DEFAULT)
                        },
                )
            }

            binding.root.setOnClickListener { onClick(entity) }
            binding.root.setOnLongClickListener {
                onLongClick(entity)
                true
            }
        }
    }

    private object Diff : DiffUtil.ItemCallback<HistoryItem>() {
        override fun areItemsTheSame(
            oldItem: HistoryItem,
            newItem: HistoryItem,
        ) = when {
            oldItem is HistoryItem.Header && newItem is HistoryItem.Header -> oldItem.label == newItem.label
            oldItem is HistoryItem.Row && newItem is HistoryItem.Row ->
                oldItem.entity.type == newItem.entity.type && oldItem.entity.id == newItem.entity.id
            else -> false
        }

        override fun areContentsTheSame(
            oldItem: HistoryItem,
            newItem: HistoryItem,
        ) = oldItem == newItem
    }

    companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ROW = 1
        private const val GROUP_DEFAULT = 1
        private const val GROUP_BANNED = 1001
    }
}
