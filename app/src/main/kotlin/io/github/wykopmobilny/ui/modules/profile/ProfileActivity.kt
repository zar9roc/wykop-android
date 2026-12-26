package io.github.wykopmobilny.ui.modules.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.content.res.use
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.github.wykopmobilny.BuildConfig
import io.github.wykopmobilny.R
import io.github.wykopmobilny.api.notes.NoteOverrideCache
import io.github.wykopmobilny.api.notes.NotesRepository
import io.github.wykopmobilny.api.patrons.PatronsApi
import io.github.wykopmobilny.api.patrons.getBadgeFor
import io.github.wykopmobilny.api.responses.ObserveStateResponse
import io.github.wykopmobilny.api.responses.v3.profile.BadgeResponseV3
import io.github.wykopmobilny.api.responses.v3.user.UserFullResponseV3
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.databinding.ActivityProfileBinding
import io.github.wykopmobilny.databinding.BadgeListItemBinding
import io.github.wykopmobilny.databinding.BadgesBottomsheetBinding
import io.github.wykopmobilny.domain.profile.toPrettyString
import io.github.wykopmobilny.models.dataclass.drawBadge
import io.github.wykopmobilny.models.fragments.DataFragment
import io.github.wykopmobilny.models.fragments.getDataFragmentInstance
import io.github.wykopmobilny.ui.dialogs.noteDialog
import io.github.wykopmobilny.ui.modules.NewNavigator
import io.github.wykopmobilny.ui.modules.settings.SettingsActivity
import io.github.wykopmobilny.utils.api.colorNameToGroupId
import io.github.wykopmobilny.utils.api.getGenderStripResource
import io.github.wykopmobilny.utils.api.getGroupColor
import io.github.wykopmobilny.utils.loadImage
import io.github.wykopmobilny.utils.loadSvgIcon
import io.github.wykopmobilny.utils.nickColorInt
import io.github.wykopmobilny.utils.openBrowser
import io.github.wykopmobilny.utils.themedHexColorInt
import io.github.wykopmobilny.utils.toPrettyDate
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.github.wykopmobilny.utils.usermanager.isUserAuthorized
import io.github.wykopmobilny.utils.viewBinding
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.periodUntil
import javax.inject.Inject
import kotlinx.coroutines.launch
import io.github.wykopmobilny.ui.base.android.R as BaseR
import io.github.wykopmobilny.ui.base.android.databinding.ItemOptionBinding
import io.github.wykopmobilny.ui.profile.android.R as ProfileR

class ProfileActivity :
    BaseActivity(),
    ProfileView {
    @Inject
    lateinit var navigator: NewNavigator

    @Inject
    lateinit var presenter: ProfilePresenter

    @Inject
    lateinit var userManagerApi: UserManagerApi

    @Inject
    lateinit var patronsApi: PatronsApi

    @Inject
    lateinit var notesRepository: NotesRepository

    private val binding by viewBinding(ActivityProfileBinding::inflate)

    val username by lazy { intent.getStringExtra(EXTRA_USERNAME)!! }
    override val enableSwipeBackLayout: Boolean = true
    private var observeStateResponse: ObserveStateResponse? = null
    private var currentNote: String? = null
    private lateinit var badgesDialogListener: (List<BadgeResponseV3>) -> Unit
    private val pagerAdapter by lazy { ProfilePagerAdapter(resources, supportFragmentManager) }

    lateinit var dataFragment: DataFragment<UserFullResponseV3>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dataFragment = supportFragmentManager.getDataFragmentInstance(DATA_FRAGMENT_TAG)
        setSupportActionBar(binding.toolbar.toolbar)
        binding.backgroundImg.doOnAttach { view ->
            val top = ViewCompat.getRootWindowInsets(view)?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())?.top ?: 0
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = top }
        }
        presenter.subscribe(this)
        presenter.userName = username
        binding.fab.setOnClickListener {
            navigator.openAddEntryActivity(null, "@$username: ")
        }
        binding.fab.isVisible = userManagerApi.isUserAuthorized()

        supportActionBar?.apply {
            title = null
            setDisplayHomeAsUpEnabled(true)
        }
        supportActionBar?.title = null

        binding.tabLayout.setupWithViewPager(binding.pager)
        if (dataFragment.data != null) {
            showProfile(dataFragment.data!!)
        } else {
            presenter.loadData()
            binding.loadingView.isVisible = true
            binding.appBarLayout.isVisible = true
        }
    }

    override fun showProfile(profileResponse: UserFullResponseV3) {
        dataFragment.data = profileResponse
        // Wlasny profil: awatar/tlo z tej odpowiedzi porownujemy z zapisanymi przy logowaniu.
        userManagerApi.syncOwnProfile(profileResponse.username, profileResponse.avatar, profileResponse.background)
        binding.pager.offscreenPageLimit = 2
        binding.pager.adapter = pagerAdapter
        patronsApi.getBadgeFor(profileResponse.username)?.drawBadge(binding.patronBadgeTextView)
        binding.tabLayout.setupWithViewPager(binding.pager)
        binding.profilePicture.loadImage(
            profileResponse.avatar.orEmpty(),
            // Ten sam domyslny awatar co we wpisach/komentarzach (niebieski kwadrat + ludzik).
            placeholder = io.github.wykopmobilny.ui.base.android.R.drawable.avatar,
        )
        val signupAt =
            runCatching {
                // member_since format: "2011-10-15 15:15:12" (with space)
                // Instant.parse() expects ISO-8601: "2011-10-15T15:15:12Z"
                // Replace space with 'T' and append 'Z' for UTC
                val isoFormat = profileResponse.memberSince.orEmpty().replace(" ", "T") + "Z"
                Instant.parse(isoFormat)
            }.getOrElse { Instant.DISTANT_PAST }
        binding.signup.text = signupAt.periodUntil(Clock.System.now(), TimeZone.currentSystemDefault()).toPrettyString()
        binding.nickname.text = profileResponse.username
        // Zbanowani/usunieci maja w color dalej rangowy kolor - status decyduje
        // o szarym nicku (spojnie z listami i komentarzami).
        val rankColor = nickColorInt(profileResponse.color) ?: getGroupColor(colorNameToGroupId(profileResponse.color))
        val nicknameColor =
            when (profileResponse.status) {
                "banned" -> getGroupColor(GROUP_ID_BANNED)
                "removed" -> getGroupColor(GROUP_ID_DELETED)
                else -> rankColor
            }
        binding.nickname.setTextColor(nicknameColor)
        binding.verifiedImageView.isVisible = profileResponse.verified == true
        binding.loadingView.isVisible = false
        binding.description.isVisible = profileResponse.about != null
        profileResponse.about?.let {
            binding.description.isVisible = true
            binding.description.text = profileResponse.about
        }
        profileResponse.follow?.let {
            observeStateResponse = ObserveStateResponse(it, profileResponse.blacklist == true)
            invalidateOptionsMenu()
        }
        val followers = profileResponse.summary?.followers ?: 0
        if (followers != 0) {
            binding.followers.isVisible = true
            binding.followers.text = getString(R.string.followers, followers)
        }
        val followingUsers = profileResponse.summary?.followingUsers ?: 0
        binding.following.isVisible = true
        binding.following.text = getString(R.string.following, followingUsers)
        binding.observationsClickArea.isVisible = true
        binding.observationsClickArea.setOnClickListener {
            startActivity(ProfileObservationsActivity.createIntent(this, profileResponse.username))
        }
        val rankPosition = profileResponse.rank?.position ?: 0
        if (rankPosition != 0) {
            binding.rank.isVisible = true
            binding.rank.text = "#$rankPosition"
            binding.rank.setBackgroundColor(rankColor)
        }
        profileResponse.gender?.let { sex ->
            binding.genderStripImageView.isVisible = true
            binding.genderStripImageView.setBackgroundResource(getGenderStripResource(sex))
        }

        val banReason = profileResponse.banned?.reason
        val banExpired = profileResponse.banned?.expired
        if (profileResponse.banned != null || profileResponse.status == "banned") {
            binding.banTextView.isVisible = true
            binding.banTextView.text =
                when {
                    banReason == null && banExpired == null -> getString(ProfileR.string.banned_no_info)
                    banReason == null -> getString(ProfileR.string.banned_date_only, banExpired)
                    banExpired == null -> getString(ProfileR.string.banned_reason_only, banReason)
                    else -> getString(ProfileR.string.banned_date_and_reason, banExpired, banReason)
                }
        }
        val hasNote = profileResponse.note == true && !NoteOverrideCache.hasNoNote(profileResponse.username)
        if (userManagerApi.isUserAuthorized() && hasNote) {
            lifecycleScope.launch {
                applyNote(runCatching { notesRepository.getNote(profileResponse.username) }.getOrNull())
            }
        }
        showMoreInfo(profileResponse)
        showActivitySummary(profileResponse)
        binding.backgroundImg.isVisible = true
        profileResponse.background?.let { background ->
            binding.backgroundImg.loadImage(background)
            binding.toolbar.toolbar.setBackgroundResource(BaseR.drawable.gradient_toolbar_up)
        }
    }

    private fun showMoreInfo(profile: UserFullResponseV3) {
        val container = binding.moreInfoContainer
        container.removeAllViews()
        fun addRow(
            @DrawableRes icon: Int,
            text: String?,
            onClick: (() -> Unit)? = null,
        ) {
            if (text.isNullOrBlank()) return
            val row = ItemOptionBinding.inflate(LayoutInflater.from(this), container, false)
            row.imgIcon.setImageResource(icon)
            row.txtTitle.text = text
            if (onClick != null) {
                row.root.setOnClickListener { onClick() }
            } else {
                row.root.background = null
            }
            container.addView(row.root)
        }
        addRow(BaseR.drawable.ic_profile, profile.name)
        addRow(R.drawable.ic_location, profile.city)
        profile.website?.takeIf { it.isNotBlank() }?.let { website ->
            addRow(R.drawable.ic_link, website) { openBrowser(website.withScheme()) }
        }
        profile.publicEmail?.takeIf { it.isNotBlank() }?.let { email ->
            addRow(R.drawable.ic_mail, email) { openMail(email) }
        }
        addRow(R.drawable.ic_work, getString(R.string.profile_company_account).takeIf { profile.company == true })
        val social = profile.socialMedia
        listOf("Facebook" to social?.facebook, "Instagram" to social?.instagram, "X" to social?.twitter)
            .forEach { (label, url) ->
                if (!url.isNullOrBlank()) addRow(BaseR.drawable.ic_open_external, label) { openBrowser(url.withScheme()) }
            }
        val hasRows = container.childCount > 0
        binding.moreInfoToggle.isVisible = hasRows
        if (!hasRows) container.isVisible = false
        binding.moreInfoToggle.setOnClickListener {
            container.isVisible = !container.isVisible
            val attr = if (container.isVisible) R.attr.collapseDrawable else R.attr.expandDrawable
            val drawable = obtainStyledAttributes(intArrayOf(attr)).use { it.getDrawable(0) }
            binding.moreInfoToggle.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, drawable, null)
        }
    }

    private fun showActivitySummary(profile: UserFullResponseV3) {
        val summary = profile.summary ?: return
        pagerAdapter.counts = listOf(summary.actions ?: 0, summary.links ?: 0, summary.entries ?: 0)
        pagerAdapter.labelTextSizePx = obtainStyledAttributes(intArrayOf(R.attr.textSizeNormal)).use { it.getDimensionPixelSize(0, 0) }
        pagerAdapter.notifyDataSetChanged()
    }

    private fun String.withScheme() = if (startsWith("http://") || startsWith("https://")) this else "https://$this"

    private fun openMail(email: String) {
        runCatching { startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))) }
            .onFailure { showErrorDialog(it) }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.profile_menu, menu)
        menu.findItem(R.id.edit_profile).isVisible =
            userManagerApi.getUserCredentials()?.login.equals(username, ignoreCase = true)
        if (userManagerApi.isUserAuthorized() && userManagerApi.getUserCredentials()!!.login != username) {
            menu.findItem(R.id.pw).isVisible = true
            menu.findItem(R.id.report).isVisible = true
            menu.findItem(R.id.note).apply {
                isVisible = true
                setTitle(if (currentNote == null) R.string.note_menu_add else R.string.note_edit_title)
            }
            observeStateResponse?.apply {
                menu.apply {
                    findItem(R.id.unobserve_profile).isVisible = isObserved
                    findItem(R.id.observe_profile).isVisible = !isObserved
                    findItem(R.id.block).isVisible = !isBlocked
                    findItem(R.id.unblock).isVisible = isBlocked
                }
            }
        }
        return true
    }

    override fun showButtons(observeState: ObserveStateResponse) {
        val wasObserved = observeStateResponse?.isObserved
        observeStateResponse = observeState
        invalidateOptionsMenu()
        // Ikona na pasku zmienia sie po cichu - krotkie potwierdzenie, co sie stalo.
        if (wasObserved != null && wasObserved != observeState.isObserved) {
            val message = if (observeState.isObserved) R.string.user_observed else R.string.user_unobserved
            Toast.makeText(this, getString(message, username), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showNoteDialog() {
        noteDialog(this, currentNote, onSave = { saveNote(it) }, onDelete = { saveNote("") }).show()
    }

    private fun saveNote(content: String) {
        lifecycleScope.launch {
            runCatching { notesRepository.saveNote(username, content) }
                .onSuccess { applyNote(content.trim().takeIf { it.isNotBlank() }) }
                .onFailure { showErrorDialog(it) }
        }
    }

    private fun applyNote(note: String?) {
        currentNote = note?.takeIf { it.isNotBlank() }
        binding.noteTextView.text = currentNote
        binding.noteTextView.isVisible = currentNote != null
        invalidateOptionsMenu()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.pw -> dataFragment.data?.let { navigator.openConversationListActivity(it.username) }
            R.id.unblock -> presenter.markUnblocked()
            R.id.block -> presenter.markBlocked()
            R.id.observe_profile -> presenter.markObserved()
            R.id.unobserve_profile -> presenter.markUnobserved()
            R.id.badges -> showBadgesDialog()
            R.id.edit_profile -> startActivity(SettingsActivity.createIntent(this, editProfile = true))
            R.id.note -> showNoteDialog()
            // Zgloszenie profilu: POST /v3/reports/reports/profiles -> formularz w WebView.
            R.id.report -> navigator.openProfileReportScreen(presenter.userName)
            android.R.id.home -> finish()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun showBadgesDialog() {
        val dialog = BottomSheetDialog(this)
        val badgesDialogView = BadgesBottomsheetBinding.inflate(layoutInflater)
        dialog.setContentView(badgesDialogView.root)
        badgesDialogListener = {
            if (dialog.isShowing) {
                badgesDialogView.loadingView.isVisible = false
                for (badge in it) {
                    val item = BadgeListItemBinding.inflate(layoutInflater)
                    item.description.text = badge.description.orEmpty()
                    item.date.text = badge.achievedAt.orEmpty().toPrettyDate()
                    item.badgeTitle.text = badge.label.orEmpty()
                    val icon = badge.media?.icon
                    val iconUrl = icon?.url.orEmpty()
                    if (icon?.mimeType == "image/svg+xml" || iconUrl.endsWith(".svg")) {
                        item.badgeImg.loadSvgIcon(iconUrl, tint = themedHexColorInt(badge.color?.hex, badge.color?.hexDark))
                    } else {
                        item.badgeImg.loadImage(iconUrl)
                    }
                    badgesDialogView.badgesList.addView(item.root)
                }
            }
        }
        dialog.show()
        presenter.getBadges()
    }

    override fun showBadges(badges: List<BadgeResponseV3>) = badgesDialogListener(badges)

    override fun onDestroy() {
        presenter.unsubscribe()
        super.onDestroy()
    }

    companion object {
        // Zgodne z AuthorMapperV3 i getGroupColor (1001/1002 -> #999999).
        private const val GROUP_ID_BANNED = 1001
        private const val GROUP_ID_DELETED = 1002

        const val EXTRA_USERNAME = "EXTRA_USERNAME"
        const val DATA_FRAGMENT_TAG = "PROFILE_DATAFRAGMENT"

        fun createIntent(
            context: Context,
            username: String,
        ) = if (BuildConfig.DEBUG) {
            ProfileActivityV2.createIntent(context, userId = username)
            Intent(context, ProfileActivity::class.java).apply {
                putExtra(EXTRA_USERNAME, username)
            }
        } else {
            Intent(context, ProfileActivity::class.java).apply {
                putExtra(EXTRA_USERNAME, username)
            }
        }
    }
}
