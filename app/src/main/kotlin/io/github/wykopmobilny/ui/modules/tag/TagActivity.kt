package io.github.wykopmobilny.ui.modules.tag

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.style.ImageSpan
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.content.res.AppCompatResources
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.isVisible
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.viewpager.widget.ViewPager
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import io.github.aakira.napier.Napier
import io.github.wykopmobilny.R
import io.github.wykopmobilny.api.responses.ObserveStateResponse
import io.github.wykopmobilny.api.responses.TagMetaResponse
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.data.storage.api.AppStorage
import io.github.wykopmobilny.data.storage.api.PreferenceEntity
import io.github.wykopmobilny.databinding.ActivityTagBinding
import io.github.wykopmobilny.databinding.SearchEmptyViewBinding
import io.github.wykopmobilny.databinding.TagFilterBottomsheetBinding
import io.github.wykopmobilny.kotlin.convertWykopContentToHtml
import io.github.wykopmobilny.models.mapper.apiv3.AuthorMapperV3
import io.github.wykopmobilny.ui.dialogs.MonthYearPickerDialog
import io.github.wykopmobilny.ui.modules.NavigatorApi
import io.github.wykopmobilny.ui.modules.profile.ProfileActivity
import io.github.wykopmobilny.ui.modules.tag.settings.TagSettingsActivity
import io.github.wykopmobilny.utils.api.getGroupColor
import io.github.wykopmobilny.utils.linkhandler.WykopLinkHandler
import io.github.wykopmobilny.utils.loadImage
import io.github.wykopmobilny.utils.textview.prepareBody
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.github.wykopmobilny.utils.usermanager.isUserAuthorized
import io.github.wykopmobilny.utils.viewBinding
import javax.inject.Inject
import io.github.wykopmobilny.ui.base.android.R as BaseR

class TagActivity :
    BaseActivity(),
    TagActivityView {
    companion object {
        private const val EXTRA_TAG = "EXTRA_TAG"

        // Wartosci sortowania strumienia tagu wg API v3 (/v3/tags/{tag}/stream):
        // "all" = najnowsze (chronologicznie), "best" = najlepsze (wg oceny).
        const val SORT_NEWEST = "all"
        const val SORT_BEST = "best"

        const val TYPE_ALL = "all"
        const val TYPE_ENTRY = "entry"
        const val TYPE_LINK = "link"
        const val TYPE_AUTHOR = "author"

        private const val PREF_TYPE = "tag.filter.type"
        private const val PREF_SORT = "tag.filter.sort"
        private const val PREF_MULTIMEDIA = "tag.filter.multimedia"
        private const val PREF_ARCHIVE_PREFIX = "tag.archive."
        private const val DESCRIPTION_COLLAPSED_LINES = 3
        private const val LOCK_ICON_SIZE_DP = 16

        private val MONTH_NAMES =
            listOf(
                R.string.january,
                R.string.february,
                R.string.march,
                R.string.april,
                R.string.may,
                R.string.june,
                R.string.july,
                R.string.august,
                R.string.september,
                R.string.october,
                R.string.novermber,
                R.string.december,
            )

        fun createIntent(
            context: Context,
            tag: String,
        ): Intent {
            val intent = Intent(context, TagActivity::class.java)
            intent.putExtra(EXTRA_TAG, tag)
            return intent
        }
    }

    @Inject
    lateinit var navigator: NavigatorApi

    @Inject
    lateinit var presenter: TagActivityPresenter

    @Inject
    lateinit var userManagerApi: UserManagerApi

    @Inject
    lateinit var appStorage: AppStorage

    @Inject
    lateinit var linkHandler: WykopLinkHandler

    private val binding by viewBinding(ActivityTagBinding::inflate)

    override val enableSwipeBackLayout: Boolean = true
    private var tagMeta: TagMetaResponse? = null

    var tagSort: String = SORT_NEWEST
        private set
    var tagArchiveYear: Int? = null
        private set
    var tagArchiveMonth: Int? = null
        private set
    var tagMultimedia: Boolean = false
        private set
    private val isArchival get() = tagArchiveYear != null
    private var savedType = TYPE_ALL
    private var restoringTab = false
    private var tabChangedByUser = false
    private lateinit var tagName: String
    private lateinit var pagerAdapter: TagPagerAdapter
    private val tagSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) presenter.loadTagDetails()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setSupportActionBar(binding.toolbar.toolbar)
        presenter.subscribe(this)
        supportFragmentManager.setFragmentResultListener(MonthYearPickerDialog.REQUEST_KEY, this) { _, bundle ->
            val year = bundle.getInt(MonthYearPickerDialog.EXTRA_YEAR)
            val month = if (bundle.containsKey(MonthYearPickerDialog.EXTRA_MONTH)) {
                bundle.getInt(MonthYearPickerDialog.EXTRA_MONTH)
            } else {
                null
            }
            setArchive(year, month)
        }
        val tagString =
            intent.getStringExtra(EXTRA_TAG) ?: return finish().also {
                Napier.e(message = "Couldn't launch TagActivity ${savedInstanceState == null}")
            }
        presenter.tag = tagString
        tagName = tagString
        restoreFilters()
        binding.fab.setOnClickListener {
            navigator.openAddEntryActivity(this, null, "#$tagString")
        }
        binding.fab.isVisible = userManagerApi.isUserAuthorized()

        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = "\n#$tagString"
        }

        pagerAdapter = TagPagerAdapter(tagString, resources, supportFragmentManager)
        binding.pager.adapter = pagerAdapter
        tagMeta?.let {
            setMeta(tagMeta!!)
        }
        binding.tabLayout.setupWithViewPager(binding.pager)
        selectSavedTab()
        binding.pager.addOnPageChangeListener(
            object : ViewPager.SimpleOnPageChangeListener() {
                override fun onPageSelected(position: Int) {
                    if (restoringTab) return
                    tabChangedByUser = true
                    savedType = pagerAdapter.types[position]
                    writePref(PREF_TYPE, savedType)
                }
            },
        )
        binding.archiveStripReset.setOnClickListener { resetArchive() }
        val appBarBehavior = AppBarLayout.Behavior()
        appBarBehavior.setDragCallback(
            object : AppBarLayout.Behavior.DragCallback() {
                override fun canDrag(appBarLayout: AppBarLayout) = true
            },
        )
        (binding.appBarLayout.layoutParams as CoordinatorLayout.LayoutParams).behavior = appBarBehavior
        updateFilterState()
        presenter.loadTagDetails()
    }

    override fun onContentChanged() {
        if (!themeSettingsPreferences.fullscreenMode) {
            val toolbarContainer = findViewById<View>(R.id.toolbarContainer)
            val pinnedToolbar = findViewById<ViewGroup>(R.id.pinnedToolbar)
            if (toolbarContainer != null && pinnedToolbar != null && toolbarContainer.parent !== pinnedToolbar) {
                (toolbarContainer.parent as ViewGroup).removeView(toolbarContainer)
                pinnedToolbar.addView(
                    toolbarContainer,
                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            }
        }
        super.onContentChanged()
    }

    private fun readPref(key: String): String? = appStorage.preferencesQueries.getPreference(key).executeAsOneOrNull()

    private fun writePref(
        key: String,
        value: String,
    ) = appStorage.preferencesQueries.insertOrReplace(preferenceEntity = PreferenceEntity(key = key, value))

    private val archivePrefKey get() = PREF_ARCHIVE_PREFIX + tagName.lowercase()

    private fun restoreFilters() {
        savedType = readPref(PREF_TYPE) ?: TYPE_ALL
        tagSort = readPref(PREF_SORT).takeIf { it == SORT_BEST } ?: SORT_NEWEST
        tagMultimedia = readPref(PREF_MULTIMEDIA) == "true"
        val archive = readPref(archivePrefKey)?.split("-").orEmpty()
        tagArchiveYear = archive.getOrNull(0)?.toIntOrNull()
        tagArchiveMonth = archive.getOrNull(1)?.toIntOrNull()?.takeIf { tagArchiveYear != null && it in 1..12 }
    }

    private fun persistArchive() {
        val year = tagArchiveYear
        if (year == null) {
            appStorage.preferencesQueries.delete(archivePrefKey)
        } else {
            writePref(archivePrefKey, tagArchiveMonth?.let { "$year-$it" } ?: year.toString())
        }
    }

    private fun selectSavedTab() {
        val index = pagerAdapter.types.indexOf(savedType).coerceAtLeast(0)
        restoringTab = true
        binding.pager.setCurrentItem(index, false)
        restoringTab = false
    }

    private fun archiveLabel(): String? {
        val year = tagArchiveYear ?: return null
        val month = tagArchiveMonth ?: return year.toString()
        return "${getString(MONTH_NAMES[month - 1]).lowercase()} $year"
    }

    private fun updateFilterState() {
        val sortLabel = getString(if (tagSort == SORT_BEST) R.string.tag_sort_best else R.string.tag_sort_newest)
        val archive = archiveLabel()
        supportActionBar?.subtitle =
            listOfNotNull(
                sortLabel,
                archive,
                getString(R.string.tag_filter_multimedia_short).takeIf { tagMultimedia },
            ).joinToString(" · ")
        binding.archiveStrip.isVisible = archive != null
        binding.archiveStripText.text = archive?.let { getString(R.string.tag_archive_strip, it) }
    }

    fun bindEmptyState(
        empty: SearchEmptyViewBinding,
        type: String,
    ) {
        val typeLabel =
            when (type) {
                TYPE_ENTRY -> getString(R.string.entries)
                TYPE_LINK -> getString(R.string.links)
                TYPE_AUTHOR -> getString(R.string.tag_tab_author)
                else -> null
            }
        val filters =
            listOfNotNull(
                typeLabel,
                archiveLabel(),
                getString(R.string.tag_filter_multimedia_short).takeIf { tagMultimedia },
            )
        empty.searchEmptyText.text =
            if (filters.isEmpty()) {
                getString(R.string.tag_empty)
            } else {
                getString(R.string.tag_empty_filtered, filters.joinToString(" · "))
            }
        empty.searchEmptyAction.isVisible = filters.isNotEmpty()
        when {
            isArchival -> {
                empty.searchEmptyAction.setText(R.string.tag_empty_show_all_dates)
                empty.searchEmptyAction.setOnClickListener { resetArchive() }
            }

            tagMultimedia -> {
                empty.searchEmptyAction.setText(R.string.tag_empty_disable_multimedia)
                empty.searchEmptyAction.setOnClickListener { setMultimedia(false) }
            }

            else -> {
                empty.searchEmptyAction.setText(R.string.tag_empty_show_all)
                empty.searchEmptyAction.setOnClickListener { binding.pager.currentItem = 0 }
            }
        }
    }

    private fun showFilterSheet() {
        val dialog = BottomSheetDialog(this)
        val sheet = TagFilterBottomsheetBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)
        sheet.tagFilterSort.check(if (tagSort == SORT_BEST) R.id.tagFilterSortBest else R.id.tagFilterSortNewest)
        sheet.tagFilterSort.setOnCheckedChangeListener { _, checkedId ->
            setSort(if (checkedId == R.id.tagFilterSortBest) SORT_BEST else SORT_NEWEST)
        }
        sheet.tagFilterMultimedia.isChecked = tagMultimedia
        sheet.tagFilterMultimedia.setOnCheckedChangeListener { _, isChecked -> setMultimedia(isChecked) }
        sheet.tagFilterArchiveValue.text = archiveLabel() ?: getString(R.string.tag_filter_all_dates)
        sheet.tagFilterArchive.setOnClickListener {
            dialog.dismiss()
            showArchivePicker()
        }
        sheet.tagFilterReset.setOnClickListener {
            dialog.dismiss()
            resetFilters()
        }
        dialog.show()
    }

    private fun showArchivePicker() {
        // Wstepnie ustawiamy wskazniki popupu na aktualny filtr: konkretny
        // miesiac, "Caly rok" (WHOLE_YEAR) albo domyslnie biezaca data (brak filtra).
        val presetMonth = when {
            tagArchiveYear == null -> 0
            tagArchiveMonth == null -> MonthYearPickerDialog.WHOLE_YEAR
            else -> tagArchiveMonth!!
        }
        MonthYearPickerDialog
            .newInstance(
                selectedMonth = presetMonth,
                selectedYear = tagArchiveYear ?: 0,
            ).show(supportFragmentManager, "pickerDialogFragment")
    }

    override fun onDestroy() {
        presenter.unsubscribe()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.tag_menu, menu)
        if (userManagerApi.isUserAuthorized()) {
            tagMeta?.apply {
                menu.apply {
                    if (isObserved) {
                        findItem(R.id.action_unobserve).isVisible = true
                    } else if (!isBlocked) {
                        findItem(R.id.action_observe).isVisible = true
                        findItem(R.id.action_block).isVisible = true
                    } else if (isBlocked) {
                        findItem(R.id.action_unblock).isVisible = true
                    }
                    findItem(R.id.action_tag_settings).isVisible = canEdit
                }
            }
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_observe -> {
                presenter.observeTag()
            }

            R.id.action_unobserve -> {
                presenter.unobserveTag()
            }

            R.id.action_block -> {
                presenter.blockTag()
            }

            R.id.action_unblock -> {
                presenter.unblockTag()
            }

            android.R.id.home -> {
                finish()
            }

            R.id.refresh -> {
                val tagPagerAdapter = binding.pager.adapter as TagPagerAdapter
                for (i in 0 until tagPagerAdapter.registeredFragments.size()) {
                    (tagPagerAdapter.registeredFragments.valueAt(i) as? SwipeRefreshLayout.OnRefreshListener)?.onRefresh()
                }
            }

            R.id.tag_filter -> showFilterSheet()

            R.id.action_tag_settings -> {
                tagSettings.launch(TagSettingsActivity.createIntent(this, tagName, tagMeta?.description))
            }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun setSort(sort: String) {
        if (tagSort == sort) return
        tagSort = sort
        writePref(PREF_SORT, sort)
        applyFilterToAllTabs()
    }

    private fun setMultimedia(multimedia: Boolean) {
        if (tagMultimedia == multimedia) return
        tagMultimedia = multimedia
        writePref(PREF_MULTIMEDIA, multimedia.toString())
        applyFilterToAllTabs()
    }

    private fun setArchive(
        year: Int,
        month: Int?,
    ) {
        tagArchiveYear = year
        tagArchiveMonth = month
        persistArchive()
        applyFilterToAllTabs()
    }

    private fun resetArchive() {
        if (!isArchival) return
        tagArchiveYear = null
        tagArchiveMonth = null
        persistArchive()
        applyFilterToAllTabs()
    }

    private fun resetFilters() {
        if (tagSort == SORT_NEWEST && !tagMultimedia && !isArchival) return
        tagSort = SORT_NEWEST
        tagMultimedia = false
        tagArchiveYear = null
        tagArchiveMonth = null
        writePref(PREF_SORT, tagSort)
        writePref(PREF_MULTIMEDIA, tagMultimedia.toString())
        persistArchive()
        applyFilterToAllTabs()
    }

    // Filtr jest wspolny - stosujemy go do wszystkich utworzonych zakladek naraz.
    private fun applyFilterToAllTabs() {
        updateFilterState()
        val tagPagerAdapter = binding.pager.adapter as? TagPagerAdapter ?: return
        for (i in 0 until tagPagerAdapter.registeredFragments.size()) {
            (tagPagerAdapter.registeredFragments.valueAt(i) as? TagFilterableFragment)
                ?.applyTagFilter(tagSort, tagArchiveYear, tagArchiveMonth, tagMultimedia)
        }
    }

    override fun setMeta(tagMeta: TagMetaResponse) {
        this.tagMeta = tagMeta
        binding.backgroundImg.isVisible = tagMeta.background != null
        tagMeta.background?.let { background ->
            binding.backgroundImg.loadImage(background)
            binding.toolbar.toolbar.setBackgroundResource(BaseR.drawable.gradient_toolbar_up)
        }
        pagerAdapter.showAuthorTab = tagMeta.isPersonal
        bindHeader(tagMeta)
        if (!tabChangedByUser) selectSavedTab()
        invalidateOptionsMenu()
    }

    private var descriptionLayoutListener: View.OnLayoutChangeListener? = null

    private fun bindHeader(tagMeta: TagMetaResponse) {
        if (tagMeta.isPersonal) {
            val lock = AppCompatResources.getDrawable(this, R.drawable.ic_lock)?.mutate()
            if (lock != null) {
                val size = (LOCK_ICON_SIZE_DP * resources.displayMetrics.density).toInt()
                lock.setBounds(0, 0, size, size)
                lock.setTint(MaterialColors.getColor(binding.toolbar.toolbar, android.R.attr.textColorPrimary))
                val title = SpannableString("\n  #$tagName")
                title.setSpan(ImageSpan(lock, ImageSpan.ALIGN_BASELINE), 1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                supportActionBar?.title = title
            }
        }
        val description = tagMeta.description?.trim().orEmpty()
        val showHeader = tagMeta.isPersonal || description.isNotEmpty()
        binding.tagHeader.isVisible = showHeader
        if (!showHeader) return

        binding.tagHeaderAuthor.isVisible = tagMeta.isPersonal
        val author = tagMeta.author?.let(AuthorMapperV3::map)
        binding.tagHeaderAvatar.isVisible = author != null
        binding.tagHeaderNick.isVisible = author != null
        binding.tagHeaderAuthorLabel.setText(
            if (author != null) R.string.tag_personal_with_author else R.string.tag_personal,
        )
        if (author != null) {
            binding.tagHeaderAvatar.loadImage(author.avatarUrl, placeholder = BaseR.drawable.avatar)
            binding.tagHeaderNick.text = "@${author.nick}"
            binding.tagHeaderNick.setTextColor(getGroupColor(author.group))
            binding.tagHeaderAuthor.setOnClickListener {
                startActivity(ProfileActivity.createIntent(this, author.nick))
            }
        }

        binding.tagHeaderDescriptionRow.isVisible = description.isNotEmpty()
        val toggleDescription =
            View.OnClickListener {
                val expand = binding.tagHeaderDescription.maxLines == DESCRIPTION_COLLAPSED_LINES
                binding.tagHeaderDescription.maxLines = if (expand) Int.MAX_VALUE else DESCRIPTION_COLLAPSED_LINES
                binding.tagHeaderExpand.rotation = if (expand) 180f else 0f
            }
        binding.tagHeaderDescription.prepareBody(
            description.convertWykopContentToHtml(),
            { linkHandler.handleUrl(it) },
            { if (binding.tagHeaderExpand.isVisible) toggleDescription.onClick(binding.tagHeaderDescription) },
            false,
        )
        binding.tagHeaderExpand.setOnClickListener(toggleDescription)
        descriptionLayoutListener?.let(binding.tagHeaderDescription::removeOnLayoutChangeListener)
        val listener = View.OnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            val textView = view as TextView
            val width = textView.width - textView.totalPaddingLeft - textView.totalPaddingRight
            if (width <= 0) return@OnLayoutChangeListener
            val text = textView.text
            val fullLayout =
                StaticLayout.Builder
                    .obtain(text, 0, text.length, textView.paint, width)
                    .setLineSpacing(textView.lineSpacingExtra, textView.lineSpacingMultiplier)
                    .setIncludePad(textView.includeFontPadding)
                    .build()
            val truncated = fullLayout.lineCount > DESCRIPTION_COLLAPSED_LINES
            if (binding.tagHeaderExpand.isVisible != truncated) {
                binding.tagHeaderExpand.post { binding.tagHeaderExpand.isVisible = truncated }
            }
        }
        descriptionLayoutListener = listener
        binding.tagHeaderDescription.addOnLayoutChangeListener(listener)
    }

    override fun setObserveState(tagState: ObserveStateResponse) {
        tagMeta?.isBlocked = tagState.isBlocked
        tagMeta?.isObserved = tagState.isObserved
        invalidateOptionsMenu()
    }
}
