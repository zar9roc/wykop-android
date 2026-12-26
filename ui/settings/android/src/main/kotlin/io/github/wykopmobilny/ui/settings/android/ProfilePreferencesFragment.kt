package io.github.wykopmobilny.ui.settings.android

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import io.github.wykopmobilny.ui.settings.ProfileSettings
import io.github.wykopmobilny.ui.settings.ProfileSettingsResult
import io.github.wykopmobilny.ui.settings.ProfileSettingsUi
import io.github.wykopmobilny.ui.settings.SettingsDependencies
import io.github.wykopmobilny.utils.requireDependency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class ProfilePreferencesFragment : PreferenceFragmentCompat() {
    private lateinit var profileSettings: ProfileSettings
    private var profile: ProfileSettingsUi? = null
    private var pendingTarget: String? = null
    private var cameraFile: File? = null

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) uploadFromUri(uri)
        }

    private val cameraLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            val file = cameraFile
            if (saved && file != null) upload(file, CAMERA_MIME_TYPE)
        }

    override fun onAttach(context: Context) {
        profileSettings = context.requireDependency<SettingsDependencies>().profile()
        super.onAttach(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        pendingTarget = savedInstanceState?.getString(STATE_TARGET)
        cameraFile = savedInstanceState?.getString(STATE_CAMERA_FILE)?.let(::File)
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TARGET, pendingTarget)
        outState.putString(STATE_CAMERA_FILE, cameraFile?.absolutePath)
    }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        setPreferencesFromResource(R.xml.profile_preferences, rootKey)
        preferenceScreen.isEnabled = false

        bindImage(KEY_AVATAR)
        bindImage(KEY_BACKGROUND)
        bindText("name") { copy(name = it) }
        bindText("city") { copy(city = it) }
        bindText("website", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI) { copy(website = it) }
        bindText("publicEmail", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS) { copy(publicEmail = it) }
        bindText("about", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE) { copy(about = it) }
        bindText("facebook") { copy(facebook = it) }
        bindText("twitter") { copy(twitter = it) }
        bindText("instagram") { copy(instagram = it) }
        findPreference<ListPreference>("gender")?.apply {
            entries =
                arrayOf(
                    getString(R.string.profile_gender_male),
                    getString(R.string.profile_gender_female),
                    getString(R.string.profile_gender_none),
                )
            entryValues = arrayOf("m", "f", "")
            summaryProvider =
                Preference.SummaryProvider<ListPreference> {
                    it.entry?.takeIf(CharSequence::isNotEmpty) ?: getString(R.string.profile_not_set)
                }
            setOnPreferenceChangeListener { _, newValue ->
                save { it.copy(gender = newValue.toString()) }
                false
            }
        }

        lifecycleScope.launch {
            val loaded = profileSettings.load()
            if (loaded == null) {
                showToast(getString(R.string.profile_load_failed))
            } else {
                show(loaded)
                preferenceScreen.isEnabled = true
            }
        }
    }

    override fun onStart() {
        super.onStart()
        setSettingsTitle(R.string.pref_profile)
    }

    private fun bindImage(key: String) {
        findPreference<Preference>(key)?.setOnPreferenceClickListener {
            chooseImage(key)
            true
        }
    }

    private fun bindText(
        key: String,
        inputType: Int? = null,
        update: ProfileSettingsUi.(String) -> ProfileSettingsUi,
    ) {
        val pref = findPreference<EditTextPreference>(key) ?: return
        pref.summaryProvider =
            Preference.SummaryProvider<EditTextPreference> { it.text?.takeIf(String::isNotEmpty) ?: getString(R.string.profile_not_set) }
        if (inputType != null) {
            pref.setOnBindEditTextListener { editText: EditText -> editText.inputType = inputType }
        }
        pref.setOnPreferenceChangeListener { _, newValue ->
            save { it.update(newValue.toString().trim()) }
            false
        }
    }

    private fun show(loaded: ProfileSettingsUi) {
        profile = loaded
        setText("name", loaded.name)
        setText("city", loaded.city)
        setText("website", loaded.website)
        setText("publicEmail", loaded.publicEmail)
        setText("about", loaded.about)
        setText("facebook", loaded.facebook)
        setText("twitter", loaded.twitter)
        setText("instagram", loaded.instagram)
        findPreference<ListPreference>("gender")?.apply {
            value = loaded.gender
            isEnabled = loaded.canChangeGender
        }
    }

    private fun setText(
        key: String,
        value: String,
    ) {
        findPreference<EditTextPreference>(key)?.text = value
    }

    private fun save(change: (ProfileSettingsUi) -> ProfileSettingsUi) {
        val current = profile ?: return
        val updated = change(current)
        if (updated == current) return
        preferenceScreen.isEnabled = false
        lifecycleScope.launch {
            when (val result = profileSettings.save(updated)) {
                ProfileSettingsResult.Success -> show(profileSettings.load() ?: updated)
                is ProfileSettingsResult.Failure -> showToast(result.message ?: getString(R.string.profile_save_failed))
            }
            preferenceScreen.isEnabled = true
        }
    }

    private fun chooseImage(target: String) {
        pendingTarget = target
        AlertDialog
            .Builder(requireContext())
            .setItems(
                arrayOf(getString(R.string.profile_image_camera), getString(R.string.profile_image_gallery)),
            ) { _, which ->
                runCatching { if (which == 0) openCamera() else galleryLauncher.launch("image/*") }
                    .onFailure { showToast(getString(R.string.profile_image_failed)) }
            }.show()
    }

    private fun openCamera() {
        val context = requireContext()
        val file = File(context.cacheDir, "owmprofile_${System.currentTimeMillis()}.jpg")
        cameraFile = file
        cameraLauncher.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
    }

    private fun uploadFromUri(uri: Uri) {
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            val mimeType = context.contentResolver.getType(uri)
            val file =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "jpg"
                        File(context.cacheDir, "owmprofile_${System.currentTimeMillis()}.$extension").also { target ->
                            checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                                target.outputStream().use { output -> input.copyTo(output) }
                            }
                        }
                    }.getOrNull()
                }
            if (file == null) {
                showToast(getString(R.string.profile_image_failed))
            } else {
                upload(file, mimeType)
            }
        }
    }

    private fun upload(
        file: File,
        mimeType: String?,
    ) {
        val target = pendingTarget ?: return
        val pref = findPreference<Preference>(target)
        preferenceScreen.isEnabled = false
        pref?.setSummary(R.string.profile_image_uploading)
        lifecycleScope.launch {
            val isAvatar = target == KEY_AVATAR
            val result =
                if (isAvatar) {
                    profileSettings.uploadAvatar(file, mimeType)
                } else {
                    profileSettings.uploadBackground(file, mimeType)
                }
            withContext(Dispatchers.IO) { file.delete() }
            pref?.summary = null
            preferenceScreen.isEnabled = profile != null
            when (result) {
                ProfileSettingsResult.Success -> {
                    showToast(getString(if (isAvatar) R.string.profile_avatar_updated else R.string.profile_background_updated))
                }

                is ProfileSettingsResult.Failure -> {
                    showToast(result.message ?: getString(R.string.profile_save_failed))
                }
            }
        }
    }

    private fun showToast(message: String) {
        val context = context ?: return
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val KEY_AVATAR = "avatar"
        const val KEY_BACKGROUND = "background"
        const val STATE_TARGET = "profileImageTarget"
        const val STATE_CAMERA_FILE = "profileCameraFile"
        const val CAMERA_MIME_TYPE = "image/jpeg"
    }
}
