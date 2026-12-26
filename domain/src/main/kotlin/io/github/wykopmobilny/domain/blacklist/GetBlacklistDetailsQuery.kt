package io.github.wykopmobilny.domain.blacklist

import io.github.wykopmobilny.domain.blacklist.di.BlacklistScope
import io.github.wykopmobilny.domain.navigation.InteropRequest
import io.github.wykopmobilny.domain.navigation.InteropRequestsProvider
import io.github.wykopmobilny.domain.repositories.BlacklistRepository
import io.github.wykopmobilny.domain.repositories.ProfilesRepository
import io.github.wykopmobilny.domain.repositories.TagsRepository
import io.github.wykopmobilny.domain.utils.safe
import io.github.wykopmobilny.kotlin.AppScopes
import io.github.wykopmobilny.kotlin.blacklistNameKey
import io.github.wykopmobilny.ui.base.FailedAction
import io.github.wykopmobilny.ui.base.ItemState
import io.github.wykopmobilny.ui.base.Resource
import io.github.wykopmobilny.ui.base.components.ErrorDialogUi
import io.github.wykopmobilny.ui.blacklist.BlacklistedDetailsUi
import io.github.wykopmobilny.ui.blacklist.BlacklistedElementUi
import io.github.wykopmobilny.ui.blacklist.GetBlacklistDetails
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

@BlacklistScope
internal class GetBlacklistDetailsQuery
    @Inject
    constructor(
        private val viewState: BlacklistViewStateStorage,
        private val blacklistRepository: BlacklistRepository,
        private val tagsRepository: TagsRepository,
        private val profilesRepository: ProfilesRepository,
        private val appScopes: AppScopes,
        private val interopRequests: InteropRequestsProvider,
    ) : GetBlacklistDetails {
        private val usersLoad = AtomicInteger()
        private val tagsLoad = AtomicInteger()
        private val domainsLoad = AtomicInteger()

        override fun invoke() =
            viewState.state
                .map { state ->
                    BlacklistedDetailsUi(
                        errorDialog =
                            state.generalResource.failedAction?.let { error ->
                                ErrorDialogUi(
                                    error = error.cause,
                                    retryAction = error.retryAction,
                                    dismissAction = {
                                        appScopes.safe<BlacklistScope> {
                                            viewState.update { it.copy(generalResource = Resource.idle()) }
                                        }
                                    },
                                )
                            },
                        users =
                            page(
                                pageState = state.users,
                                unblock = ::unblockUser,
                                submit = ::addUser,
                                suggestions = blacklistRepository::suggestUsers,
                                open = { name -> InteropRequest.Profile(name.removePrefix("@")) },
                            ),
                        domains =
                            page(
                                pageState = state.domains,
                                unblock = ::unblockDomain,
                                submit = ::addDomain,
                                suggestions = null,
                            ),
                        tags =
                            page(
                                pageState = state.tags,
                                unblock = ::unblockTag,
                                submit = ::addTag,
                                suggestions = blacklistRepository::suggestTags,
                                open = { name -> InteropRequest.Tag(name.removePrefix("#")) },
                            ),
                    )
                }.onStart { if (viewState.markLoadStartedIfNeeded()) loadAll() }

        private fun page(
            pageState: BlacklistViewState.PageState,
            unblock: (String) -> Unit,
            submit: (String) -> Unit,
            suggestions: (suspend (String) -> List<String>)?,
            open: ((String) -> InteropRequest)? = null,
        ) = BlacklistedDetailsUi.ElementPage(
            isLoading = pageState.loading,
            elements =
                pageState.items
                    .sorted()
                    .map { name ->
                        BlacklistedElementUi(
                            name = name,
                            state =
                                when (val itemState = pageState.itemStates[name]) {
                                    is ItemState.Error ->
                                        BlacklistedElementUi.StateUi.Error(
                                            showError = { showItemError(itemState.error) { unblock(name) } },
                                        )

                                    ItemState.InProgress -> BlacklistedElementUi.StateUi.InProgress

                                    null -> BlacklistedElementUi.StateUi.Default(unblock = { unblock(name) })
                                },
                            profile = pageState.profiles[name],
                            onClick =
                                open?.let { request ->
                                    { appScopes.safe<BlacklistScope> { interopRequests.request(request(name)) } }
                                },
                        )
                    },
            add =
                BlacklistedDetailsUi.AddUi(
                    inProgress = pageState.addInProgress,
                    suggestions = suggestions,
                    submit = submit,
                    states = pageState.addStates,
                    undo = { name ->
                        val key = blacklistNameKey(name)
                        unblock(pageState.items.firstOrNull { blacklistNameKey(it) == key } ?: name)
                    },
                ),
            refreshAction = ::refresh,
        )

        private fun showItemError(
            error: Throwable,
            retry: () -> Unit,
        ) = appScopes.safe<BlacklistScope> {
            viewState.update {
                it.copy(generalResource = Resource.error(failedAction = FailedAction(cause = error, retryAction = retry)))
            }
        }

        private fun refresh() = loadAll()

        private fun loadAll() {
            loadUsers()
            loadDomains()
            loadTags()
        }

        private fun loadUsers() {
            val generation = usersLoad.incrementAndGet()
            appScopes.safe<BlacklistScope> {
                viewState.update { it.copy(users = it.users.copy(loading = true)) }
                runCatching { blacklistRepository.getUsers() }
                    .onSuccess { list ->
                        if (generation == usersLoad.get()) {
                            viewState.update {
                                it.copy(
                                    users =
                                        it.users.copy(
                                            loading = false,
                                            items = list.map { user -> user.username },
                                            profiles =
                                                list.associate { user ->
                                                    user.username to BlacklistedElementUi.ProfileUi(user.avatar, user.color, user.gender)
                                                },
                                        ),
                                )
                            }
                        }
                    }.onFailure { error ->
                        if (generation == usersLoad.get()) {
                            onLoadFailure(error) { viewState.update { it.copy(users = it.users.copy(loading = false)) } }
                        }
                    }
            }
        }

        private fun loadTags() {
            val generation = tagsLoad.incrementAndGet()
            appScopes.safe<BlacklistScope> {
                viewState.update { it.copy(tags = it.tags.copy(loading = true)) }
                runCatching { blacklistRepository.getTags() }
                    .onSuccess { list ->
                        if (generation == tagsLoad.get()) {
                            viewState.update { it.copy(tags = it.tags.copy(loading = false, items = list)) }
                        }
                    }.onFailure { error ->
                        if (generation == tagsLoad.get()) {
                            onLoadFailure(error) { viewState.update { it.copy(tags = it.tags.copy(loading = false)) } }
                        }
                    }
            }
        }

        private fun loadDomains() {
            val generation = domainsLoad.incrementAndGet()
            appScopes.safe<BlacklistScope> {
                viewState.update { it.copy(domains = it.domains.copy(loading = true)) }
                runCatching { blacklistRepository.getDomains() }
                    .onSuccess { list ->
                        if (generation == domainsLoad.get()) {
                            viewState.update { it.copy(domains = it.domains.copy(loading = false, items = list)) }
                        }
                    }.onFailure { error ->
                        if (generation == domainsLoad.get()) {
                            onLoadFailure(error) { viewState.update { it.copy(domains = it.domains.copy(loading = false)) } }
                        }
                    }
            }
        }

        private fun onLoadFailure(
            error: Throwable,
            clearLoading: () -> Unit,
        ) {
            clearLoading()
            viewState.update {
                it.copy(generalResource = Resource.error(failedAction = FailedAction(cause = error, retryAction = ::refresh)))
            }
        }

        private fun addUser(name: String) =
            appScopes.safe<BlacklistScope> {
                val clean = name.trim().removePrefix("@")
                if (clean.isBlank()) return@safe
                val key = blacklistNameKey(clean)
                viewState.update { it.copy(users = it.users.addStarted(key)) }
                runCatching { profilesRepository.blockUser(clean) }
                    .onSuccess {
                        viewState.update { it.copy(users = it.users.addDone(key, clean)) }
                        loadUsers()
                    }.onFailure { error -> onAddFailure(error) { viewState.update { it.copy(users = it.users.addFailed(key)) } } }
            }

        private fun addTag(name: String) =
            appScopes.safe<BlacklistScope> {
                val clean = name.trim().removePrefix("#")
                if (clean.isBlank()) return@safe
                val key = blacklistNameKey(clean)
                viewState.update { it.copy(tags = it.tags.addStarted(key)) }
                runCatching { tagsRepository.blockTag(clean) }
                    .onSuccess {
                        viewState.update { it.copy(tags = it.tags.addDone(key, clean)) }
                        loadTags()
                    }.onFailure { error -> onAddFailure(error) { viewState.update { it.copy(tags = it.tags.addFailed(key)) } } }
            }

        private fun addDomain(name: String) =
            appScopes.safe<BlacklistScope> {
                val clean = name.trim()
                if (clean.isBlank()) return@safe
                val key = blacklistNameKey(clean)
                viewState.update { it.copy(domains = it.domains.addStarted(key)) }
                runCatching { blacklistRepository.blockDomain(clean) }
                    .onSuccess {
                        viewState.update { it.copy(domains = it.domains.addDone(key, clean)) }
                        loadDomains()
                    }.onFailure { error -> onAddFailure(error) { viewState.update { it.copy(domains = it.domains.addFailed(key)) } } }
            }

        private fun BlacklistViewState.PageState.addStarted(key: String) =
            copy(addInProgress = true, addStates = addStates + (key to BlacklistedDetailsUi.AddStateUi.InProgress))

        private fun BlacklistViewState.PageState.addDone(
            key: String,
            name: String,
        ) = copy(
            addInProgress = false,
            addStates = addStates + (key to BlacklistedDetailsUi.AddStateUi.Done),
            items = if (items.any { blacklistNameKey(it) == key }) items else items + name,
        )

        private fun BlacklistViewState.PageState.addFailed(key: String) =
            copy(addInProgress = false, addStates = addStates + (key to BlacklistedDetailsUi.AddStateUi.Failed))

        private fun BlacklistViewState.PageState.removed(name: String) =
            copy(items = items - name, itemStates = itemStates - name, addStates = addStates - blacklistNameKey(name))

        private fun onAddFailure(
            error: Throwable,
            clearProgress: () -> Unit,
        ) {
            clearProgress()
            viewState.update {
                it.copy(generalResource = Resource.error(failedAction = FailedAction(cause = error, retryAction = {})))
            }
        }

        private fun unblockUser(user: String) =
            appScopes.safe<BlacklistScope> {
                viewState.update { it.copy(users = it.users.copy(itemStates = it.users.itemStates + (user to ItemState.InProgress))) }
                runCatching { profilesRepository.unblockUser(user) }
                    .onSuccess {
                        viewState.update {
                            it.copy(users = it.users.removed(user))
                        }
                        loadUsers()
                    }.onFailure { error ->
                        viewState.update { it.copy(users = it.users.copy(itemStates = it.users.itemStates + (user to ItemState.Error(error)))) }
                    }
            }

        private fun unblockTag(tag: String) =
            appScopes.safe<BlacklistScope> {
                viewState.update { it.copy(tags = it.tags.copy(itemStates = it.tags.itemStates + (tag to ItemState.InProgress))) }
                runCatching { tagsRepository.unblockTag(tag) }
                    .onSuccess {
                        viewState.update {
                            it.copy(tags = it.tags.removed(tag))
                        }
                        loadTags()
                    }.onFailure { error ->
                        viewState.update { it.copy(tags = it.tags.copy(itemStates = it.tags.itemStates + (tag to ItemState.Error(error)))) }
                    }
            }

        private fun unblockDomain(domain: String) =
            appScopes.safe<BlacklistScope> {
                viewState.update { it.copy(domains = it.domains.copy(itemStates = it.domains.itemStates + (domain to ItemState.InProgress))) }
                runCatching { blacklistRepository.unblockDomain(domain) }
                    .onSuccess {
                        viewState.update {
                            it.copy(domains = it.domains.removed(domain))
                        }
                        loadDomains()
                    }.onFailure { error ->
                        viewState.update {
                            it.copy(domains = it.domains.copy(itemStates = it.domains.itemStates + (domain to ItemState.Error(error))))
                        }
                    }
            }
    }
