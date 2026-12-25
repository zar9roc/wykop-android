package io.github.wykopmobilny.ui.modules.history

import android.content.Context
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.wykopmobilny.R
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.base.BaseFragment
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.data.storage.api.HistoryEntity
import io.github.wykopmobilny.databinding.HistoryFragmentBinding
import io.github.wykopmobilny.kotlin.AppDispatchers
import io.github.wykopmobilny.ui.base.components.Drawable
import io.github.wykopmobilny.ui.base.components.OptionPickerUi
import io.github.wykopmobilny.ui.modules.NewNavigator
import io.github.wykopmobilny.utils.bindings.collectOptionPicker
import io.github.wykopmobilny.utils.copyText
import io.github.wykopmobilny.utils.viewBinding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.zhanghai.android.fastscroll.FastScrollerBuilder
import javax.inject.Inject
import androidx.appcompat.R as AppcompatR

class HistoryFragment : BaseFragment(R.layout.history_fragment) {
    companion object {
        private const val BUBBLE_PADDING_HORIZONTAL_DP = 16
        private const val BUBBLE_PADDING_VERTICAL_DP = 8
        private const val BUBBLE_MARGIN_END_DP = 20
        private const val BUBBLE_TEXT_SIZE_SP = 16f

        fun newInstance() = HistoryFragment()
    }

    @Inject
    lateinit var appStorage: AppStorage

    @Inject
    lateinit var navigator: NewNavigator

    private val binding by viewBinding(HistoryFragmentBinding::bind)
    private val picker = MutableStateFlow<OptionPickerUi?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        (activity as BaseActivity).supportActionBar?.setTitle(R.string.history)

        val adapter = HistoryAdapter(onClick = ::open, onLongClick = ::showOptions)
        binding.recyclerView.layoutManager = LinearLayoutManager(view.context)
        binding.recyclerView.adapter = adapter
        setupFastScroller(adapter)
        ItemTouchHelper(SwipeToDelete(adapter)).attachToRecyclerView(binding.recyclerView)

        val labels =
            HistoryLabels(
                today = getString(R.string.history_today),
                yesterday = getString(R.string.history_yesterday),
                thisWeek = getString(R.string.history_this_week),
            )
        viewLifecycleOwner.lifecycleScope.launch {
            appStorage.historyQueries
                .selectAll()
                .asFlow()
                .mapToList(AppDispatchers.IO)
                .map { rows -> buildHistoryItems(rows, labels) }
                .flowOn(AppDispatchers.Default)
                .collect { items ->
                    adapter.submitList(items)
                    binding.emptyView.isVisible = items.isEmpty()
                }
        }
        viewLifecycleOwner.lifecycleScope.launch { picker.collectOptionPicker(view.context) }
    }

    override fun onCreateOptionsMenu(
        menu: Menu,
        inflater: MenuInflater,
    ) {
        inflater.inflate(R.menu.history_menu, menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.clearHistory) return super.onOptionsItemSelected(item)
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.history_clear_question)
            .setPositiveButton(R.string.history_clear_confirm) { _, _ ->
                lifecycleScope.launch(AppDispatchers.IO) { appStorage.historyQueries.deleteAll() }
            }.setNegativeButton(R.string.cancel, null)
            .show()
        return true
    }

    private fun open(entity: HistoryEntity) {
        if (entity.type == HISTORY_TYPE_LINK) {
            navigator.openLinkDetailsActivity(entity.id)
        } else {
            navigator.openEntryDetailsActivity(entity.id, false)
        }
    }

    private fun showOptions(entity: HistoryEntity) {
        picker.value =
            OptionPickerUi(
                title = getString(R.string.history),
                reasons =
                    listOf(
                        OptionPickerUi.Option(
                            label = getString(R.string.history_remove),
                            icon = Drawable.Delete,
                            clickAction = { delete(entity) },
                        ),
                        OptionPickerUi.Option(
                            label = getString(R.string.history_copy_link),
                            icon = Drawable.Copy,
                            clickAction = { context?.copyText(entity.url()) },
                        ),
                    ),
                dismissAction = { picker.value = null },
            )
    }

    private fun delete(entity: HistoryEntity) {
        lifecycleScope.launch(AppDispatchers.IO) { appStorage.historyQueries.deleteOne(type = entity.type, id = entity.id) }
        context?.let { Toast.makeText(it, R.string.history_removed, Toast.LENGTH_SHORT).show() }
    }

    private fun HistoryEntity.url() =
        if (type == HISTORY_TYPE_LINK) "https://wykop.pl/link/$id" else "https://wykop.pl/wpis/$id"

    private fun setupFastScroller(adapter: HistoryAdapter) {
        val context = binding.recyclerView.context
        val accent = context.resolveColor(AppcompatR.attr.colorAccent)
        val thumb = AppCompatResources.getDrawable(context, R.drawable.history_fast_scroll_thumb)!!.mutate()
        DrawableCompat.setTint(thumb, accent)
        val track = AppCompatResources.getDrawable(context, R.drawable.history_fast_scroll_track)!!
        FastScrollerBuilder(binding.recyclerView)
            .setThumbDrawable(thumb)
            .setTrackDrawable(track)
            .setPopupTextProvider(adapter)
            .setPopupStyle { popup -> popup.styleBubble(accent) }
            .build()
    }

    private fun TextView.styleBubble(accent: Int) {
        val density = resources.displayMetrics.density
        val horizontal = (BUBBLE_PADDING_HORIZONTAL_DP * density).toInt()
        val vertical = (BUBBLE_PADDING_VERTICAL_DP * density).toInt()
        layoutParams =
            (layoutParams as FrameLayout.LayoutParams).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                marginEnd = (BUBBLE_MARGIN_END_DP * density).toInt()
            }
        background =
            AppCompatResources.getDrawable(context, R.drawable.history_fast_scroll_bubble)!!.mutate().also {
                DrawableCompat.setTint(it, accent)
            }
        setPadding(horizontal, vertical, horizontal, vertical)
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        includeFontPadding = false
        isSingleLine = true
        setTextColor(ContextCompat.getColor(context, R.color.icon_on_colored_surface))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, BUBBLE_TEXT_SIZE_SP)
    }

    private fun Context.resolveColor(attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) ContextCompat.getColor(this, value.resourceId) else value.data
    }

    private inner class SwipeToDelete(
        private val adapter: HistoryAdapter,
    ) : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
        override fun getSwipeDirs(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
        ) = if (viewHolder.itemViewType == HistoryAdapter.TYPE_ROW) super.getSwipeDirs(recyclerView, viewHolder) else 0

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder,
        ) = false

        override fun onSwiped(
            viewHolder: RecyclerView.ViewHolder,
            direction: Int,
        ) {
            adapter.rowAt(viewHolder.bindingAdapterPosition)?.let(::delete)
        }
    }
}
