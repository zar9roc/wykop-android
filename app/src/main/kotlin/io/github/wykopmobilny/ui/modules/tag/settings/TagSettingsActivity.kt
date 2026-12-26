package io.github.wykopmobilny.ui.modules.tag.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.text.HtmlCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.github.wykopmobilny.R
import io.github.wykopmobilny.api.WykopImageFile
import io.github.wykopmobilny.api.suggest.SuggestApi
import io.github.wykopmobilny.api.tag.TagApi
import io.github.wykopmobilny.api.tag.TagRepository
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.databinding.ActivityTagSettingsBinding
import io.github.wykopmobilny.databinding.DialogTagAddUserBinding
import io.github.wykopmobilny.databinding.DialogTagDescriptionBinding
import io.github.wykopmobilny.databinding.ImagechooserBottomsheetBinding
import io.github.wykopmobilny.databinding.TagSettingsListItemBinding
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.models.dataclass.EntryLink
import io.github.wykopmobilny.ui.modules.links.linkdetails.LinkDetailsActivityV2
import io.github.wykopmobilny.ui.modules.mikroblog.entry.v2.EntryActivityV2
import io.github.wykopmobilny.ui.modules.profile.ProfileActivity
import io.github.wykopmobilny.ui.suggestions.UsersSuggestionsAdapter
import io.github.wykopmobilny.utils.CameraUtils
import io.github.wykopmobilny.utils.api.getGroupColor
import io.github.wykopmobilny.utils.intoComposite
import io.github.wykopmobilny.utils.viewBinding
import io.reactivex.Completable
import io.reactivex.disposables.CompositeDisposable
import javax.inject.Inject

class TagSettingsActivity : BaseActivity() {
    companion object {
        private const val EXTRA_TAG = "EXTRA_TAG"
        private const val EXTRA_DESCRIPTION = "EXTRA_DESCRIPTION"
        private const val STATE_DESCRIPTION = "STATE_DESCRIPTION"
        private const val STATE_CAMERA_URI = "STATE_CAMERA_URI"
        private const val STATE_CHANGED = "STATE_CHANGED"
        private const val MAX_DESCRIPTION_LENGTH = 1000

        fun createIntent(
            context: Context,
            tag: String,
            description: String?,
        ) = Intent(context, TagSettingsActivity::class.java).apply {
            putExtra(EXTRA_TAG, tag)
            putExtra(EXTRA_DESCRIPTION, description)
        }
    }

    @Inject
    lateinit var tagApi: TagApi

    @Inject
    lateinit var suggestApi: SuggestApi

    @Inject
    lateinit var schedulers: Schedulers

    private val binding by viewBinding(ActivityTagSettingsBinding::inflate)
    private val disposables = CompositeDisposable()
    private lateinit var tagName: String
    private var description = ""
    private var notifications: String? = null
    private var cameraPhotoUri: Uri? = null
    private var metaChanged = false

    private val galleryPicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            uri?.let(::uploadPhoto)
        }
    private val cameraCapture =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            if (saved) cameraPhotoUri?.let(::uploadPhoto)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setSupportActionBar(binding.toolbar.toolbar)
        val tag = intent.getStringExtra(EXTRA_TAG) ?: return finish()
        tagName = tag
        description = savedInstanceState?.getString(STATE_DESCRIPTION)
            ?: intent.getStringExtra(EXTRA_DESCRIPTION).orEmpty()
        cameraPhotoUri = savedInstanceState?.getString(STATE_CAMERA_URI)?.let(Uri::parse)
        if (savedInstanceState?.getBoolean(STATE_CHANGED) == true) markMetaChanged()
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.tag_settings)
            subtitle = "#$tag"
        }

        binding.rowDescription.rowTitle.setText(R.string.tag_settings_description)
        binding.rowDescription.root.setOnClickListener { showDescriptionDialog() }
        bindDescription()

        binding.rowPhoto.rowTitle.setText(R.string.tag_settings_photo)
        binding.rowPhoto.rowSummary.setText(R.string.tag_settings_photo_summary)
        binding.rowPhoto.root.setOnClickListener { showPhotoChooser() }

        binding.rowNotifications.rowTitle.setText(R.string.tag_settings_notifications)
        binding.rowNotifications.root.setOnClickListener {
            if (notifications == null) loadNotifications() else showNotificationsDialog()
        }

        binding.rowAddUser.setOnClickListener { showAddUserDialog() }

        loadNotifications()
        loadUsers()
        loadPinned()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DESCRIPTION, description)
        outState.putString(STATE_CAMERA_URI, cameraPhotoUri?.toString())
        outState.putBoolean(STATE_CHANGED, metaChanged)
    }

    override fun onDestroy() {
        disposables.clear()
        super.onDestroy()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun markMetaChanged() {
        metaChanged = true
        setResult(Activity.RESULT_OK)
    }

    private fun Completable.execute(
        onFinished: () -> Unit = {},
        onSuccess: () -> Unit,
    ) = subscribeOn(schedulers.backgroundThread())
        .observeOn(schedulers.mainThread())
        .subscribe(
            {
                onFinished()
                onSuccess()
            },
            {
                onFinished()
                showErrorDialog(it)
            },
        ).intoComposite(disposables)

    private fun bindDescription() {
        binding.rowDescription.rowSummary.text =
            description.ifBlank { getString(R.string.tag_settings_description_empty) }
    }

    private fun showDescriptionDialog() {
        if (binding.rowDescription.rowProgress.isVisible) return
        val view = DialogTagDescriptionBinding.inflate(layoutInflater)
        fun updateCounter() {
            view.descriptionCounter.text =
                getString(
                    R.string.tag_settings_description_counter,
                    view.descriptionInput.text?.length ?: 0,
                    MAX_DESCRIPTION_LENGTH,
                )
        }
        view.descriptionInput.setText(description.take(MAX_DESCRIPTION_LENGTH))
        view.descriptionInput.setSelection(view.descriptionInput.text?.length ?: 0)
        view.descriptionInput.doAfterTextChanged { updateCounter() }
        updateCounter()
        AlertDialog
            .Builder(this)
            .setTitle(R.string.tag_settings_description)
            .setView(view.root)
            .setPositiveButton(R.string.note_save) { _, _ ->
                saveDescription(view.descriptionInput.text?.toString().orEmpty().trim())
            }.setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun saveDescription(newDescription: String) {
        if (newDescription == description) return
        binding.rowDescription.rowProgress.isVisible = true
        tagApi
            .updateTagDescription(tagName, newDescription)
            .execute(onFinished = { binding.rowDescription.rowProgress.isVisible = false }) {
                description = newDescription
                bindDescription()
                markMetaChanged()
                Toast.makeText(this, R.string.tag_settings_description_saved, Toast.LENGTH_SHORT).show()
            }
    }

    private fun showPhotoChooser() {
        if (binding.rowPhoto.rowProgress.isVisible) return
        val dialog = BottomSheetDialog(this)
        val sheet = ImagechooserBottomsheetBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)
        sheet.insertUrl.isVisible = false
        sheet.markNsfw.isVisible = false
        sheet.insertGallery.setOnClickListener {
            dialog.dismiss()
            launchPicker { galleryPicker.launch("image/*") }
        }
        sheet.insertCamera.setOnClickListener {
            dialog.dismiss()
            val uri = CameraUtils.createPictureUri(this) ?: return@setOnClickListener
            cameraPhotoUri = uri
            launchPicker { cameraCapture.launch(uri) }
        }
        dialog.show()
    }

    private fun launchPicker(launch: () -> Unit) {
        try {
            launch()
        } catch (e: ActivityNotFoundException) {
            showErrorDialog(e)
        }
    }

    private fun uploadPhoto(uri: Uri) {
        binding.rowPhoto.rowProgress.isVisible = true
        binding.rowPhoto.rowSummary.setText(R.string.tag_settings_photo_uploading)
        tagApi
            .updateTagPhoto(tagName, description, WykopImageFile(uri, applicationContext))
            .execute(
                onFinished = {
                    binding.rowPhoto.rowProgress.isVisible = false
                    binding.rowPhoto.rowSummary.setText(R.string.tag_settings_photo_summary)
                },
            ) {
                markMetaChanged()
                Toast.makeText(this, R.string.tag_settings_photo_saved, Toast.LENGTH_SHORT).show()
            }
    }

    private fun notificationsLabel(mode: String) =
        getString(
            if (mode == TagRepository.TAG_NOTIFICATIONS_ONLY_AUTHOR) {
                R.string.tag_settings_notifications_only_author
            } else {
                R.string.tag_settings_notifications_all
            },
        )

    private fun loadNotifications() {
        if (binding.rowNotifications.rowProgress.isVisible) return
        binding.rowNotifications.rowProgress.isVisible = true
        binding.rowNotifications.rowSummary.text = null
        tagApi
            .getTagNotifications(tagName)
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                {
                    binding.rowNotifications.rowProgress.isVisible = false
                    notifications = it
                    binding.rowNotifications.rowSummary.text = notificationsLabel(it)
                },
                {
                    binding.rowNotifications.rowProgress.isVisible = false
                    binding.rowNotifications.rowSummary.setText(R.string.tag_settings_load_error)
                    showErrorDialog(it)
                },
            ).intoComposite(disposables)
    }

    private fun showNotificationsDialog() {
        if (binding.rowNotifications.rowProgress.isVisible) return
        val modes = listOf(TagRepository.TAG_NOTIFICATIONS_ALL, TagRepository.TAG_NOTIFICATIONS_ONLY_AUTHOR)
        AlertDialog
            .Builder(this)
            .setTitle(R.string.tag_settings_notifications)
            .setSingleChoiceItems(
                modes.map(::notificationsLabel).toTypedArray(),
                modes.indexOf(notifications).coerceAtLeast(0),
            ) { dialog, which ->
                dialog.dismiss()
                saveNotifications(modes[which])
            }.setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun saveNotifications(mode: String) {
        if (mode == notifications) return
        binding.rowNotifications.rowProgress.isVisible = true
        tagApi
            .setTagNotifications(tagName, mode)
            .execute(onFinished = { binding.rowNotifications.rowProgress.isVisible = false }) {
                notifications = mode
                binding.rowNotifications.rowSummary.text = notificationsLabel(mode)
            }
    }

    private fun loadUsers() {
        binding.usersProgress.isVisible = true
        binding.usersEmpty.isVisible = false
        tagApi
            .getTagUsers(tagName)
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                {
                    binding.usersProgress.isVisible = false
                    bindUsers(it)
                },
                {
                    binding.usersProgress.isVisible = false
                    binding.usersEmpty.setText(R.string.tag_settings_load_error)
                    binding.usersEmpty.isVisible = binding.usersContainer.childCount == 0
                    showErrorDialog(it)
                },
            ).intoComposite(disposables)
    }

    private fun bindUsers(users: List<Author>) {
        binding.usersContainer.removeAllViews()
        binding.usersEmpty.setText(R.string.tag_settings_users_empty)
        binding.usersEmpty.isVisible = users.isEmpty()
        users.forEach { user ->
            val row = TagSettingsListItemBinding.inflate(layoutInflater, binding.usersContainer, false)
            row.itemName.text = "@${user.nick}"
            row.itemName.setTextColor(getGroupColor(user.group))
            row.root.setOnClickListener { startActivity(ProfileActivity.createIntent(this, user.nick)) }
            row.itemAction.contentDescription = getString(R.string.tag_settings_remove_user)
            row.itemAction.setOnClickListener {
                confirm(getString(R.string.tag_settings_remove_user_confirm, user.nick)) {
                    row.setBusy(true)
                    tagApi
                        .removeTagUser(tagName, user.nick)
                        .execute(onFinished = { row.setBusy(false) }) {
                            binding.usersContainer.removeView(row.root)
                            binding.usersEmpty.isVisible = binding.usersContainer.childCount == 0
                        }
                }
            }
            binding.usersContainer.addView(row.root)
        }
    }

    private fun showAddUserDialog() {
        val view = DialogTagAddUserBinding.inflate(layoutInflater)
        view.userInput.setAdapter(UsersSuggestionsAdapter(this, suggestApi))
        AlertDialog
            .Builder(this)
            .setTitle(R.string.tag_settings_add_user)
            .setView(view.root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val username = view.userInput.text?.toString().orEmpty().trim().removePrefix("@")
                if (username.isNotEmpty()) addUser(username)
            }.setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun addUser(username: String) {
        binding.usersProgress.isVisible = true
        tagApi
            .addTagUser(tagName, username)
            .execute(onFinished = { binding.usersProgress.isVisible = false }) { loadUsers() }
    }

    private fun loadPinned() {
        binding.pinnedProgress.isVisible = true
        binding.pinnedEmpty.isVisible = false
        tagApi
            .getTagPinned(tagName)
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                {
                    binding.pinnedProgress.isVisible = false
                    bindPinned(it)
                },
                {
                    binding.pinnedProgress.isVisible = false
                    binding.pinnedEmpty.setText(R.string.tag_settings_load_error)
                    binding.pinnedEmpty.isVisible = binding.pinnedContainer.childCount == 0
                    showErrorDialog(it)
                },
            ).intoComposite(disposables)
    }

    private fun bindPinned(items: List<EntryLink>) {
        binding.pinnedContainer.removeAllViews()
        binding.pinnedEmpty.setText(R.string.tag_settings_pinned_empty)
        binding.pinnedEmpty.isVisible = items.isEmpty()
        items.forEach { item ->
            val link = item.link
            val entry = item.entry
            val resource: String
            val id: Long
            val label: String
            val open: Intent
            when {
                link != null -> {
                    resource = TagRepository.PINNED_RESOURCE_LINK
                    id = link.id
                    label = link.title
                    open = LinkDetailsActivityV2.createIntent(this, link.id)
                }

                entry != null -> {
                    resource = TagRepository.PINNED_RESOURCE_ENTRY
                    id = entry.id
                    label =
                        getString(
                            R.string.tag_settings_pinned_entry,
                            entry.author.nick,
                            HtmlCompat.fromHtml(entry.body, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim(),
                        )
                    open = EntryActivityV2.createIntent(this, entry.id)
                }

                else -> {
                    return@forEach
                }
            }
            val row = TagSettingsListItemBinding.inflate(layoutInflater, binding.pinnedContainer, false)
            row.itemName.text = label
            row.root.setOnClickListener { startActivity(open) }
            row.itemAction.contentDescription = getString(R.string.tag_settings_unpin)
            row.itemAction.setOnClickListener {
                confirm(getString(R.string.tag_settings_unpin_confirm)) {
                    row.setBusy(true)
                    tagApi
                        .unpinFromTag(tagName, resource, id)
                        .execute(onFinished = { row.setBusy(false) }) {
                            binding.pinnedContainer.removeView(row.root)
                            binding.pinnedEmpty.isVisible = binding.pinnedContainer.childCount == 0
                            markMetaChanged()
                        }
                }
            }
            binding.pinnedContainer.addView(row.root)
        }
    }

    private fun TagSettingsListItemBinding.setBusy(busy: Boolean) {
        itemProgress.isVisible = busy
        itemAction.visibility = if (busy) View.INVISIBLE else View.VISIBLE
    }

    private fun confirm(
        message: String,
        onConfirmed: () -> Unit,
    ) {
        AlertDialog
            .Builder(this)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok) { _, _ -> onConfirmed() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
