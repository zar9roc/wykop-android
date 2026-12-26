package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ContentVisibilityTest {
    private val permissive =
        VisibilityModes(blacklist = BlacklistMode.Mark, newUser = ContentFilterMode.Show, noTags = ContentFilterMode.Show)

    private fun decide(
        modes: VisibilityModes,
        blacklistSubject: String? = null,
        isNewUser: Boolean = false,
        hasNoTags: Boolean = false,
        isDeleted: Boolean = false,
    ) = decideVisibility(
        blacklistSubject = blacklistSubject,
        isNewUser = isNewUser,
        hasNoTags = hasNoTags,
        modes = modes,
        isDeleted = isDeleted,
    )

    @Test
    fun `content without any reason is shown`() {
        val modes = VisibilityModes(BlacklistMode.Hide, ContentFilterMode.Hide, ContentFilterMode.Hide)

        assertEquals(VisibilityDecision.Shown, decide(modes))
    }

    @Test
    fun `blacklist match follows blacklist mode`() {
        assertEquals(
            VisibilityDecision(ContentVisibility.Hide, BlockReason.Blacklist("#polska")),
            decide(permissive.copy(blacklist = BlacklistMode.Hide), blacklistSubject = "#polska"),
        )
        assertEquals(
            VisibilityDecision(ContentVisibility.Collapse, BlockReason.Blacklist("#polska")),
            decide(permissive.copy(blacklist = BlacklistMode.Collapse), blacklistSubject = "#polska"),
        )
        assertEquals(VisibilityDecision.Shown, decide(permissive, blacklistSubject = "#polska"))
    }

    @Test
    fun `new user follows new user mode`() {
        assertEquals(VisibilityDecision.Shown, decide(permissive, isNewUser = true))
        assertEquals(
            VisibilityDecision(ContentVisibility.Collapse, BlockReason.NewUser),
            decide(permissive.copy(newUser = ContentFilterMode.Collapse), isNewUser = true),
        )
        assertEquals(
            VisibilityDecision(ContentVisibility.Hide, BlockReason.NewUser),
            decide(permissive.copy(newUser = ContentFilterMode.Hide), isNewUser = true),
        )
    }

    @Test
    fun `missing tags follow no tags mode`() {
        assertEquals(VisibilityDecision.Shown, decide(permissive, hasNoTags = true))
        assertEquals(
            VisibilityDecision(ContentVisibility.Collapse, BlockReason.NoTags),
            decide(permissive.copy(noTags = ContentFilterMode.Collapse), hasNoTags = true),
        )
        assertEquals(
            VisibilityDecision(ContentVisibility.Hide, BlockReason.NoTags),
            decide(permissive.copy(noTags = ContentFilterMode.Hide), hasNoTags = true),
        )
    }

    @Test
    fun `strictest reason wins`() {
        val modes = VisibilityModes(BlacklistMode.Collapse, ContentFilterMode.Hide, ContentFilterMode.Collapse)

        assertEquals(
            VisibilityDecision(ContentVisibility.Hide, BlockReason.NewUser),
            decide(modes, blacklistSubject = "#polska", isNewUser = true, hasNoTags = true),
        )
    }

    @Test
    fun `blacklist wins a tie`() {
        val modes = VisibilityModes(BlacklistMode.Collapse, ContentFilterMode.Collapse, ContentFilterMode.Collapse)

        assertEquals(
            VisibilityDecision(ContentVisibility.Collapse, BlockReason.Blacklist("autor")),
            decide(modes, blacklistSubject = "autor", isNewUser = true, hasNoTags = true),
        )
    }

    @Test
    fun `shown reason does not mask a stricter one`() {
        val modes = VisibilityModes(BlacklistMode.Mark, ContentFilterMode.Collapse, ContentFilterMode.Show)

        assertEquals(
            VisibilityDecision(ContentVisibility.Collapse, BlockReason.NewUser),
            decide(modes, blacklistSubject = "#polska", isNewUser = true),
        )
    }

    @Test
    fun `deleted content is always shown`() {
        val modes = VisibilityModes(BlacklistMode.Hide, ContentFilterMode.Hide, ContentFilterMode.Hide)

        assertEquals(
            VisibilityDecision.Shown,
            decide(modes, blacklistSubject = "#polska", isNewUser = true, hasNoTags = true, isDeleted = true),
        )
    }

    @Test
    fun `blacklist mode migrates from drawer switch`() {
        assertEquals(BlacklistMode.Hide, migrateBlacklistMode(serverFilteringEnabled = true))
        assertEquals(BlacklistMode.Mark, migrateBlacklistMode(serverFilteringEnabled = false))
    }

    @Test
    fun `content filter mode migrates from old switches`() {
        assertEquals(ContentFilterMode.Hide, migrateContentFilterMode(filterEnabled = true, hideBlockedContent = true))
        assertEquals(ContentFilterMode.Collapse, migrateContentFilterMode(filterEnabled = true, hideBlockedContent = false))
        assertEquals(ContentFilterMode.Show, migrateContentFilterMode(filterEnabled = false, hideBlockedContent = true))
        assertEquals(ContentFilterMode.Show, migrateContentFilterMode(filterEnabled = false, hideBlockedContent = false))
    }

    @Test
    fun `drawer switch on means hide`() {
        assertEquals(BlacklistMode.Hide, blacklistModeForSwitch(checked = true, lastVisibleMode = BlacklistMode.Collapse))
        assertEquals(BlacklistMode.Hide, blacklistModeForSwitch(checked = true, lastVisibleMode = null))
    }

    @Test
    fun `drawer switch off restores last visible mode`() {
        assertEquals(BlacklistMode.Collapse, blacklistModeForSwitch(checked = false, lastVisibleMode = BlacklistMode.Collapse))
        assertEquals(BlacklistMode.Mark, blacklistModeForSwitch(checked = false, lastVisibleMode = BlacklistMode.Mark))
        assertEquals(BlacklistMode.Mark, blacklistModeForSwitch(checked = false, lastVisibleMode = null))
        assertEquals(BlacklistMode.Mark, blacklistModeForSwitch(checked = false, lastVisibleMode = BlacklistMode.Hide))
    }

    @Test
    fun `blacklist mode is parsed from stored value`() {
        assertEquals(BlacklistMode.Collapse, parseBlacklistMode("collapse"))
        assertEquals(BlacklistMode.Hide, parseBlacklistMode("Hide"))
        assertNull(parseBlacklistMode(null))
        assertNull(parseBlacklistMode("unknown"))
    }

    @Test
    fun `blacklist match subject lists tags and author`() {
        assertEquals("#polska", BlacklistMatch(tags = listOf("polska"), author = null).subject)
        assertEquals("autor", BlacklistMatch(tags = emptyList(), author = "ktos").subject)
        assertEquals("#a, #b, autor", BlacklistMatch(tags = listOf("a", "b"), author = "ktos").subject)
    }
}
