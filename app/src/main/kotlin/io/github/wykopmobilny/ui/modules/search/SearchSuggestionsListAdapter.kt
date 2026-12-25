package io.github.wykopmobilny.ui.modules.search

import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import androidx.core.view.isVisible
import io.github.wykopmobilny.R
import io.github.wykopmobilny.databinding.SearchSuggestionItemBinding
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.utils.api.getGroupColor
import io.github.wykopmobilny.utils.layoutInflater

sealed class SearchSuggestion {
    abstract val text: String

    data class History(
        override val text: String,
    ) : SearchSuggestion()

    data class User(
        val author: Author,
    ) : SearchSuggestion() {
        override val text get() = "@${author.nick}"
    }

    data class Tag(
        val tag: String,
    ) : SearchSuggestion() {
        override val text get() = "#$tag"
    }
}

class SearchSuggestionsListAdapter(
    private val context: Context,
) : BaseAdapter(),
    Filterable {
    @Volatile
    private var items: List<SearchSuggestion> = emptyList()

    fun setData(data: List<SearchSuggestion>) {
        items = data
        if (data.isEmpty()) notifyDataSetInvalidated() else notifyDataSetChanged()
    }

    override fun getCount() = items.size

    override fun getItem(position: Int): SearchSuggestion = items[position]

    override fun getItemId(position: Int) = position.toLong()

    override fun getView(
        position: Int,
        convertView: View?,
        parent: ViewGroup,
    ): View {
        val holder =
            (convertView?.tag as? Holder) ?: Holder(SearchSuggestionItemBinding.inflate(context.layoutInflater, parent, false))
        val view = holder.binding
        view.root.tag = holder
        when (val item = items[position]) {
            is SearchSuggestion.User -> {
                view.iconView.isVisible = false
                view.avatarView.isVisible = true
                view.avatarView.setAuthor(item.author)
                view.textView.setTextColor(parent.context.getGroupColor(item.author.group))
            }
            is SearchSuggestion.Tag -> {
                view.avatarView.isVisible = false
                view.iconView.isVisible = true
                view.iconView.setImageResource(R.drawable.ic_tag)
                view.textView.setTextColor(holder.defaultTextColors)
            }
            is SearchSuggestion.History -> {
                view.avatarView.isVisible = false
                view.iconView.isVisible = true
                view.iconView.setImageResource(R.drawable.ic_history)
                view.textView.setTextColor(holder.defaultTextColors)
            }
        }
        view.textView.text = items[position].text
        return view.root
    }

    private val filter =
        object : Filter() {
            override fun convertResultToString(resultValue: Any?): CharSequence = (resultValue as? SearchSuggestion)?.text.orEmpty()

            override fun performFiltering(constraint: CharSequence?): FilterResults {
                val snapshot = items
                return FilterResults().apply {
                    values = snapshot
                    count = snapshot.size
                }
            }

            override fun publishResults(
                constraint: CharSequence?,
                results: FilterResults?,
            ) {
                if (results != null && results.count > 0) notifyDataSetChanged() else notifyDataSetInvalidated()
            }
        }

    override fun getFilter(): Filter = filter

    private class Holder(
        val binding: SearchSuggestionItemBinding,
    ) {
        val defaultTextColors: ColorStateList = binding.textView.textColors
    }
}
