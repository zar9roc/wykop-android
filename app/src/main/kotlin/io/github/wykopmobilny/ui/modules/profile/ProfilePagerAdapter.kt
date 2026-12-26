package io.github.wykopmobilny.ui.modules.profile

import android.content.res.Resources
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.util.SparseArray
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import io.github.wykopmobilny.R
import io.github.wykopmobilny.ui.modules.profile.actions.ActionsFragment
import io.github.wykopmobilny.ui.modules.profile.links.LinksFragment
import io.github.wykopmobilny.ui.modules.profile.microblog.MicroblogFragment
import io.github.wykopmobilny.ui.settings.android.R as SettingsR

class ProfilePagerAdapter(
    val resources: Resources,
    fragmentManager: androidx.fragment.app.FragmentManager,
) : androidx.fragment.app.FragmentPagerAdapter(fragmentManager) {
    val registeredFragments = SparseArray<Fragment>()
    var counts: List<Int> = emptyList()
    var labelTextSizePx: Int = 0

    override fun getItem(position: Int): Fragment =
        when (position) {
            0 -> ActionsFragment.newInstance()
            1 -> LinksFragment.newInstance()
            else -> MicroblogFragment.newInstance()
        }

    override fun getCount() = 3

    override fun instantiateItem(
        container: ViewGroup,
        position: Int,
    ): Any {
        val fragment = super.instantiateItem(container, position) as Fragment
        registeredFragments.put(position, fragment)
        return fragment
    }

    override fun destroyItem(
        container: ViewGroup,
        position: Int,
        `object`: Any,
    ) {
        registeredFragments.removeAt(position)
        super.destroyItem(container, position, `object`)
    }

    override fun getPageTitle(position: Int): CharSequence {
        super.getPageTitle(position)
        val title =
            when (position) {
                0 -> resources.getString(R.string.actions)
                1 -> resources.getString(R.string.links)
                else -> resources.getString(SettingsR.string.mikroblog)
            }
        val count = counts.getOrNull(position) ?: return title
        return SpannableString("$count\n$title").apply {
            if (labelTextSizePx > 0) {
                setSpan(AbsoluteSizeSpan(labelTextSizePx), length - title.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }
}
