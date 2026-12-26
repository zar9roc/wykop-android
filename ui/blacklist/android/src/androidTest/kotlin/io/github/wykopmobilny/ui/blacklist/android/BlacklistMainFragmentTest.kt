package io.github.wykopmobilny.ui.blacklist.android

import androidx.viewpager2.widget.ViewPager2
import io.github.wykopmobilny.screenshots.BaseScreenshotTest
import io.github.wykopmobilny.screenshots.loremIpsum
import io.github.wykopmobilny.ui.blacklist.BlacklistedDetailsUi
import io.github.wykopmobilny.ui.blacklist.BlacklistedElementUi
import org.junit.Test

internal class BlacklistMainFragmentTest : BaseScreenshotTest() {
    override fun createFragment() = BlacklistMainFragment()

    @Test
    fun progress() {
        registerBlacklist(blacklist = { details(users = page(isLoading = true)) })
        record()
    }

    @Test
    fun empty() {
        registerBlacklist(blacklist = { details() })
        record()
    }

    @Test
    fun tagsTab() {
        registerBlacklist(blacklist = { details(tags = page(elements = elements("fixture-tag"))) })
        record(
            beforeScreenshot = { findViewById<ViewPager2>(R.id.viewPager).setCurrentItem(2, false) },
        )
    }

    @Test
    fun usersTab() {
        registerBlacklist(blacklist = { details(users = page(elements = elements("fixture-user"))) })
        record()
    }

    private fun details(
        users: BlacklistedDetailsUi.ElementPage = page(),
        domains: BlacklistedDetailsUi.ElementPage = page(),
        tags: BlacklistedDetailsUi.ElementPage = page(),
    ) = BlacklistedDetailsUi(
        errorDialog = null,
        users = users,
        domains = domains,
        tags = tags,
    )

    private fun page(
        isLoading: Boolean = false,
        elements: List<BlacklistedElementUi> = emptyList(),
    ) = BlacklistedDetailsUi.ElementPage(
        isLoading = isLoading,
        elements = elements,
        add =
            BlacklistedDetailsUi.AddUi(
                inProgress = false,
                suggestions = null,
                submit = {},
            ),
        refreshAction = {},
    )

    private fun elements(prefix: String) =
        listOf(
            BlacklistedElementUi(
                name = "$prefix-1",
                state = BlacklistedElementUi.StateUi.Default(unblock = {}),
            ),
            BlacklistedElementUi(
                name = "$prefix-2",
                state = BlacklistedElementUi.StateUi.InProgress,
            ),
            BlacklistedElementUi(
                name = loremIpsum(20),
                state = BlacklistedElementUi.StateUi.Error(showError = {}),
            ),
        )
}
