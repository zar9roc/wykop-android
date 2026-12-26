package io.github.wykopmobilny.ui.blacklist.android

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import io.github.wykopmobilny.ui.blacklist.BlacklistDependencies
import io.github.wykopmobilny.ui.blacklist.GetBlacklistDetails
import io.github.wykopmobilny.ui.blacklist.android.databinding.FragmentBlacklistMainBinding
import io.github.wykopmobilny.ui.blacklist.android.search.BlacklistSearchDialogFragment
import io.github.wykopmobilny.utils.bindings.bindBackButton
import io.github.wykopmobilny.utils.bindings.collectErrorDialog
import io.github.wykopmobilny.utils.destroyDependency
import io.github.wykopmobilny.utils.requireDependency
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

fun blacklistMainFragment(): Fragment = BlacklistMainFragment()

internal class BlacklistMainFragment : Fragment(R.layout.fragment_blacklist_main) {
    lateinit var getBlacklistDetails: GetBlacklistDetails

    override fun onAttach(context: Context) {
        getBlacklistDetails = context.requireDependency<BlacklistDependencies>().blacklistDetails()
        super.onAttach(context)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentBlacklistMainBinding.bind(view)
        binding.toolbar.bindBackButton(activity = activity)

        val blacklistAdapter = BlacklistAdapter(this)
        binding.viewPager.adapter = blacklistAdapter
        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.setText(blacklistAdapter.getTitle(position))
        }.attach()

        val addLabels = listOf(R.string.blacklist_add_user, R.string.blacklist_add_domain, R.string.blacklist_add_tag)
        binding.viewPager.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    binding.fabAdd.contentDescription = getString(addLabels[position])
                }
            },
        )
        binding.fabAdd.setOnClickListener {
            if (childFragmentManager.findFragmentByTag(SEARCH_DIALOG_TAG) == null) {
                BlacklistSearchDialogFragment
                    .newInstance(blacklistAdapter.getType(binding.viewPager.currentItem))
                    .show(childFragmentManager, SEARCH_DIALOG_TAG)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val shared = getBlacklistDetails()
                launch { shared.map { it.errorDialog }.collectErrorDialog(requireContext()) }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        requireContext().destroyDependency<BlacklistDependencies>()
    }

    private companion object {
        const val SEARCH_DIALOG_TAG = "blacklistSearch"
    }
}
