package io.github.wykopmobilny.ui.settings.android

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import io.github.wykopmobilny.ui.settings.GetGeneralPreferences
import io.github.wykopmobilny.ui.settings.OwnTagUi
import io.github.wykopmobilny.ui.settings.SettingsDependencies
import io.github.wykopmobilny.ui.settings.android.databinding.FragmentOwnTagsBinding
import io.github.wykopmobilny.ui.settings.android.databinding.ItemOwnTagBinding
import io.github.wykopmobilny.utils.requireDependency
import kotlinx.coroutines.launch

internal class OwnTagsFragment : Fragment(R.layout.fragment_own_tags) {
    private lateinit var getGeneralPreferences: GetGeneralPreferences

    override fun onAttach(context: Context) {
        getGeneralPreferences = context.requireDependency<SettingsDependencies>().general()
        super.onAttach(context)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        val adapter = OwnTagsAdapter()
        FragmentOwnTagsBinding.bind(view).list.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.CREATED) {
                getGeneralPreferences().collect { adapter.submit(it.filtering.ownTags) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        setSettingsTitle(R.string.pref_own_tags)
    }
}

private class OwnTagsAdapter : RecyclerView.Adapter<OwnTagViewHolder>() {
    private var tags = emptyList<OwnTagUi>()

    fun submit(newTags: List<OwnTagUi>) {
        tags = newTags
        notifyDataSetChanged()
    }

    override fun getItemCount() = tags.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = OwnTagViewHolder(ItemOwnTagBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(
        holder: OwnTagViewHolder,
        position: Int,
    ) {
        val tag = tags[position]
        holder.binding.name.text =
            holder.binding.root.context
                .getString(R.string.own_tag_name, tag.name)
        holder.binding.root.setOnClickListener { tag.onClicked() }
    }
}

private class OwnTagViewHolder(
    val binding: ItemOwnTagBinding,
) : RecyclerView.ViewHolder(binding.root)
