package io.github.wykopmobilny.ui.blacklist.android.search

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import io.github.wykopmobilny.ui.blacklist.android.R
import io.github.wykopmobilny.ui.blacklist.android.databinding.ItemBlacklistSearchBinding
import io.github.wykopmobilny.ui.base.android.R as BaseR

internal data class BlacklistSearchRow(
    val id: String,
    val name: String,
    val label: String,
    val title: String,
    val status: Status,
) {
    enum class Status { Available, InProgress, Done, OnList, Failed }

    val canBlock get() = status == Status.Available || status == Status.Failed
}

internal class BlacklistSearchAdapter(
    @DrawableRes private val iconRes: Int,
    private val onBlock: (BlacklistSearchRow) -> Unit,
) : ListAdapter<BlacklistSearchRow, BlacklistSearchAdapter.RowViewHolder>(RowDiff()) {
    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = RowViewHolder(ItemBlacklistSearchBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(
        holder: RowViewHolder,
        position: Int,
    ) {
        val row = getItem(position)
        val binding = holder.binding
        val context = binding.root.context
        val primary = MaterialColors.getColor(binding.root, android.R.attr.textColorPrimary)
        val secondary = MaterialColors.getColor(binding.root, android.R.attr.textColorSecondary)
        val greyed = row.status == BlacklistSearchRow.Status.OnList

        binding.icon.setImageResource(iconRes)
        binding.name.text = row.title
        binding.name.setTextColor(if (greyed) secondary else primary)

        val statusRes =
            when (row.status) {
                BlacklistSearchRow.Status.Done -> R.string.blacklist_search_blocked
                BlacklistSearchRow.Status.OnList -> R.string.blacklist_search_already_on_list
                BlacklistSearchRow.Status.Failed -> R.string.blacklist_search_failed
                BlacklistSearchRow.Status.Available, BlacklistSearchRow.Status.InProgress -> null
            }
        binding.status.isVisible = statusRes != null
        statusRes?.let(binding.status::setText)

        binding.progress.isVisible = row.status == BlacklistSearchRow.Status.InProgress
        binding.action.isVisible = row.status != BlacklistSearchRow.Status.InProgress
        binding.action.setImageResource(
            when (row.status) {
                BlacklistSearchRow.Status.Done, BlacklistSearchRow.Status.OnList -> R.drawable.ic_blacklist_lock
                BlacklistSearchRow.Status.Failed -> BaseR.drawable.ic_exclamation_round
                BlacklistSearchRow.Status.Available, BlacklistSearchRow.Status.InProgress -> R.drawable.ic_blacklist_lock_open
            },
        )
        val actionTint =
            when (row.status) {
                BlacklistSearchRow.Status.Done -> MaterialColors.getColor(binding.root, androidx.appcompat.R.attr.colorAccent)
                BlacklistSearchRow.Status.OnList -> secondary
                else -> primary
            }
        ImageViewCompat.setImageTintList(binding.action, ColorStateList.valueOf(actionTint))
        binding.action.contentDescription =
            when (row.status) {
                BlacklistSearchRow.Status.Done -> context.getString(R.string.blacklist_search_blocked_name, row.label)
                BlacklistSearchRow.Status.OnList -> context.getString(R.string.blacklist_search_already_on_list)
                else -> context.getString(R.string.blacklist_search_action_block, row.label)
            }

        if (row.canBlock) {
            binding.root.setOnClickListener { onBlock(row) }
            binding.action.setOnClickListener { onBlock(row) }
        } else {
            binding.root.setOnClickListener(null)
            binding.action.setOnClickListener(null)
            binding.root.isClickable = false
            binding.action.isClickable = false
        }
    }

    class RowViewHolder(
        val binding: ItemBlacklistSearchBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    private class RowDiff : DiffUtil.ItemCallback<BlacklistSearchRow>() {
        override fun areItemsTheSame(
            oldItem: BlacklistSearchRow,
            newItem: BlacklistSearchRow,
        ) = oldItem.id == newItem.id

        override fun areContentsTheSame(
            oldItem: BlacklistSearchRow,
            newItem: BlacklistSearchRow,
        ) = oldItem == newItem
    }
}
