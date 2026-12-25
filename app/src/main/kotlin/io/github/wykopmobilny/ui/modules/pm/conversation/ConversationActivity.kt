package io.github.wykopmobilny.ui.modules.pm.conversation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.MenuItem
import androidx.activity.addCallback
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import io.github.wykopmobilny.R
import io.github.wykopmobilny.api.PhotoSource
import io.github.wykopmobilny.api.suggest.SuggestApi
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.databinding.ActivityConversationBinding
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.models.dataclass.FullConversation
import io.github.wykopmobilny.models.dataclass.PMMessage
import io.github.wykopmobilny.models.fragments.DataFragment
import io.github.wykopmobilny.models.fragments.getDataFragmentInstance
import io.github.wykopmobilny.ui.adapters.PMMessageAdapter
import io.github.wykopmobilny.ui.dialogs.exitConfirmationDialog
import io.github.wykopmobilny.ui.modules.input.BaseInputActivity
import io.github.wykopmobilny.ui.modules.profile.ProfileActivity
import io.github.wykopmobilny.ui.widgets.InputToolbarListener
import io.github.wykopmobilny.utils.getActivityContext
import io.github.wykopmobilny.utils.prepareNoDivider
import io.github.wykopmobilny.utils.usermanager.UserManagerApi
import io.github.wykopmobilny.utils.viewBinding
import javax.inject.Inject

class ConversationActivity :
    BaseActivity(),
    ConversationView,
    InputToolbarListener {
    companion object {
        private const val EXTRA_USER = "USER"
        private const val DATA_FRAGMENT_TAG = "CONVERSATION_TAG"
        private const val STATE_CAMERA_URI = "STATE_CAMERA_URI"

        fun createIntent(
            context: Context,
            user: String,
        ) = Intent(context, ConversationActivity::class.java).apply {
            putExtra(EXTRA_USER, user)
        }
    }

    private val binding by viewBinding(ActivityConversationBinding::inflate)

    @Inject
    lateinit var conversationAdapter: PMMessageAdapter

    @Inject
    lateinit var presenter: ConversationPresenter

    @Inject
    lateinit var userManagerApi: UserManagerApi

    @Inject
    lateinit var suggestionApi: SuggestApi

    val user by lazy { intent.getStringExtra(EXTRA_USER)!! }
    var receiver: Author? = null
    private var keyboardVisible = false

    private var contentUri: Uri? = null
    lateinit var conversationDataFragment: DataFragment<FullConversation>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        contentUri = savedInstanceState?.let { BundleCompat.getParcelable(it, STATE_CAMERA_URI, Uri::class.java) }

        // Gest/przycisk wstecz przechwytujemy do potwierdzenia TYLKO gdy jest wpisany
        // tekst ORAZ klawiatura jest zwinięta - przy widocznej klawiaturze wstecz ma
        // ją najpierw zwinąć (system), a przy pustym polu pokazać predykcyjny podgląd.
        // Przycisk <- na toolbarze potwierdza zawsze gdy jest tekst (patrz onOptionsItemSelected).
        val exitConfirmCallback =
            onBackPressedDispatcher.addCallback(this, enabled = false) { confirmExit() }
        val refreshBackGuard = {
            exitConfirmCallback.isEnabled = binding.inputToolbar.hasUserEditedContent() && !keyboardVisible
        }
        binding.inputToolbar.doOnContentChanged(refreshBackGuard)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            keyboardVisible = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
            refreshBackGuard()
            insets
        }

        conversationDataFragment = supportFragmentManager.getDataFragmentInstance(DATA_FRAGMENT_TAG)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = user
        binding.swiperefresh.setOnRefreshListener { presenter.loadConversation() }
        binding.refreshButton.setOnClickListener {
            binding.swiperefresh.isRefreshing = true
            presenter.loadConversation()
        }
        binding.inputToolbar.setCustomHint(getString(R.string.reply))

        presenter.subscribe(this)
        presenter.user = user
        presenter.startListeningForNewMessages()
        binding.recyclerView.apply {
            prepareNoDivider()
            adapter = conversationAdapter
            val layoutManager = layoutManager as androidx.recyclerview.widget.LinearLayoutManager
            layoutManager.reverseLayout = true
            setHasFixedSize(false)
            // reverseLayout: koniec listy adaptera = wizualnie gora = najstarsze wiadomosci,
            // wiec EndlessScrollListener (trigger przy koncu) dociaga STARSZE (scroll w gore).
            addOnScrollListener(
                io.github.wykopmobilny.ui.helpers.EndlessScrollListener(layoutManager) {
                    presenter.loadOlderMessages()
                },
            )
        }

        if (conversationDataFragment.data == null) {
            binding.avatarview.isVisible = false
            binding.loadingView.isVisible = true
            presenter.loadConversation()
        } else {
            showConversation(conversationDataFragment.data!!)
        }

        binding.inputToolbar.inputToolbarListener = this
        binding.inputToolbar.setup(userManagerApi, suggestionApi)
    }

    override fun showConversation(conversation: FullConversation) {
        binding.loadingView.isVisible = false
        binding.swiperefresh.isRefreshing = false
        receiver = conversation.receiver
        binding.toolbar.apply {
            subtitle =
                if (conversation.messages.isNotEmpty()) conversation.messages.last().date else null
            binding.avatarview.setAuthor(conversation.receiver)
            binding.avatarview.setOnline(conversation.online)
            binding.avatarview.isVisible = true
            binding.avatarview.setOnClickListener {
                getActivityContext()!!.startActivity(
                    ProfileActivity.createIntent(
                        getActivityContext()!!,
                        conversation.receiver.nick,
                    ),
                )
            }
        }

        binding.avatarview.setOnClickListener { startActivity(ProfileActivity.createIntent(this, receiver?.nick!!)) }

        conversationAdapter.apply {
            messages.clear()
            messages.addAll(conversation.messages.reversed())
            notifyDataSetChanged()
        }
        binding.recyclerView.invalidate()
        // Seed kluczy granicznych (prev/next) z aktualnie pokazanej pelnej rozmowy.
        presenter.onConversationShown(conversation.messages)
    }

    override fun showConversationLoadError(e: Throwable) {
        binding.loadingView.isVisible = false
        binding.swiperefresh.isRefreshing = false
        showErrorDialog(e)
    }

    override fun prependOlderMessages(messages: List<PMMessage>) {
        val start = conversationAdapter.messages.size
        // messages: od najstarszej do najnowszej; adapter (reverseLayout) trzyma od najnowszej
        // do najstarszej, wiec starsze dodajemy odwrocone NA KONIEC (wizualnie u gory).
        conversationAdapter.messages.addAll(messages.reversed())
        conversationAdapter.notifyItemRangeInserted(start, messages.size)
    }

    override fun appendNewMessages(messages: List<PMMessage>) {
        // Nowsze wiadomosci na POCZATEK listy (index 0 = najnowsza, wizualnie na dole).
        conversationAdapter.messages.addAll(0, messages.reversed())
        conversationAdapter.notifyItemRangeInserted(0, messages.size)
        binding.recyclerView.scrollToPosition(0)
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.unsubscribe()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            // Przycisk <- na toolbarze: potwierdź gdy jest wpisany tekst (niezależnie
            // od klawiatury), inaczej zamknij.
            android.R.id.home ->
                if (binding.inputToolbar.hasUserEditedContent()) {
                    confirmExit()
                } else {
                    finish()
                }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun confirmExit() {
        exitConfirmationDialog(this) { finish() }?.show()
    }

    override fun appendMessage(message: PMMessage) {
        // reverseLayout: indeks 0 = najnowsza wiadomość (wizualnie na dole).
        conversationAdapter.messages.add(0, message)
        conversationAdapter.notifyItemInserted(0)
        binding.recyclerView.scrollToPosition(0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable(STATE_CAMERA_URI, contentUri)
        receiver?.let {
            conversationDataFragment.data = FullConversation(conversationAdapter.messages.reversed(), it)
        }
    }

    override fun openGalleryImageChooser() {
        val intent = Intent()
        intent.type = "image/*"
        intent.action = Intent.ACTION_GET_CONTENT
        startActivityForResult(
            Intent.createChooser(
                intent,
                getString(R.string.insert_photo_galery),
            ),
            BaseInputActivity.USER_ACTION_INSERT_PHOTO,
        )
    }

    // Wiadomosci prywatne przyjmuja jedno zdjecie - limit paska to 1.
    override fun sendPhotos(
        photos: List<PhotoSource>,
        body: String,
        containsAdultContent: Boolean,
        embedUrl: String?,
    ) = when (val photo = photos.firstOrNull()) {
        is PhotoSource.File -> presenter.sendMessage(body, photo.file, containsAdultContent, embedUrl)
        else -> presenter.sendMessage(body, (photo as? PhotoSource.Url)?.url, containsAdultContent, embedUrl)
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == Activity.RESULT_OK) {
            when (requestCode) {
                BaseInputActivity.USER_ACTION_INSERT_PHOTO -> data?.data?.let(binding.inputToolbar::addPhoto)
                BaseInputActivity.USER_ACTION_INSERT_PHOTO_CAMERA -> contentUri?.let(binding.inputToolbar::addPhoto)
            }
        }
    }

    override fun hideInputToolbar() {
        binding.inputToolbar.isVisible = false
    }

    override fun hideInputbarProgress() = binding.inputToolbar.showProgress(false)

    override fun resetInputbarState() = binding.inputToolbar.resetState()

    override fun openCamera(uri: Uri) {
        contentUri = uri
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
        startActivityForResult(intent, BaseInputActivity.USER_ACTION_INSERT_PHOTO_CAMERA)
    }
}
