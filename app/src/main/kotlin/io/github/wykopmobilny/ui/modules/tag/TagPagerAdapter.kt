package io.github.wykopmobilny.ui.modules.tag

import android.content.res.Resources
import android.util.SparseArray
import android.view.ViewGroup
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentPagerAdapter
import io.github.wykopmobilny.R
import io.github.wykopmobilny.ui.modules.tag.entries.TagEntriesFragment
import io.github.wykopmobilny.ui.modules.tag.links.TagLinksFragment
import io.github.wykopmobilny.ui.modules.tag.stream.TagStreamFragment

class TagPagerAdapter(
    private val tag: String,
    private val resources: Resources,
    fragmentManager: FragmentManager,
) : FragmentPagerAdapter(fragmentManager) {
    val registeredFragments = SparseArray<androidx.fragment.app.Fragment>()

    var showAuthorTab = false
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    val types: List<String>
        get() =
            listOfNotNull(
                TagActivity.TYPE_ALL,
                TagActivity.TYPE_ENTRY,
                TagActivity.TYPE_LINK,
                TagActivity.TYPE_AUTHOR.takeIf { showAuthorTab },
            )

    override fun getItem(position: Int): androidx.fragment.app.Fragment =
        when (val type = types[position]) {
            TagActivity.TYPE_ENTRY -> TagEntriesFragment.newInstance(tag)
            TagActivity.TYPE_LINK -> TagLinksFragment.newInstance(tag)
            else -> TagStreamFragment.newInstance(tag, type)
        }

    override fun getCount() = types.size

    override fun instantiateItem(
        container: ViewGroup,
        position: Int,
    ): Any {
        val fragment = super.instantiateItem(container, position) as androidx.fragment.app.Fragment
        registeredFragments.put(position, fragment)
        return fragment
    }

    override fun destroyItem(
        container: ViewGroup,
        position: Int,
        `object`: Any,
    ) {
        registeredFragments.remove(position)
        super.destroyItem(container, position, `object`)
    }

    override fun getPageTitle(position: Int) =
        when (types[position]) {
            TagActivity.TYPE_ENTRY -> R.string.entries
            TagActivity.TYPE_LINK -> R.string.links
            TagActivity.TYPE_AUTHOR -> R.string.tag_tab_author
            else -> R.string.tag_tab_all
        }.let(resources::getString)
}
