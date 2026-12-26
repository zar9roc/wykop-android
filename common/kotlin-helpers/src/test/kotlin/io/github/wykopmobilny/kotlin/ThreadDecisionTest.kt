package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ThreadDecisionTest {
    private fun decide(
        root: ContentVisibility,
        revealed: Boolean = false,
        manual: Boolean = false,
        protected: Boolean = false,
        details: Boolean = false,
    ) = decideThread(
        rootVisibility = root,
        isRootRevealed = revealed,
        isManuallyCollapsed = manual,
        isProtected = protected,
        isDetails = details,
    )

    @Test
    fun `normal root shows thread`() {
        assertEquals(ThreadDecision(ContentVisibility.Show, repliesVisible = true), decide(ContentVisibility.Show))
        assertEquals(ThreadDecision(ContentVisibility.Show, repliesVisible = true), decide(ContentVisibility.Show, details = true))
    }

    @Test
    fun `manually collapsed root folds thread`() {
        assertEquals(ThreadDecision(ContentVisibility.Show, repliesVisible = false), decide(ContentVisibility.Show, manual = true))
    }

    @Test
    fun `root collapsed by filter folds thread`() {
        assertEquals(ThreadDecision(ContentVisibility.Collapse, repliesVisible = false), decide(ContentVisibility.Collapse))
        assertEquals(
            ThreadDecision(ContentVisibility.Collapse, repliesVisible = false),
            decide(ContentVisibility.Collapse, details = true),
        )
    }

    @Test
    fun `hidden root removes thread on lists`() {
        assertEquals(ThreadDecision(ContentVisibility.Hide, repliesVisible = false), decide(ContentVisibility.Hide))
    }

    @Test
    fun `hidden root is folded in details`() {
        assertEquals(ThreadDecision(ContentVisibility.Collapse, repliesVisible = false), decide(ContentVisibility.Hide, details = true))
    }

    @Test
    fun `protected thread stays expanded under collapsed root`() {
        val expected = ThreadDecision(ContentVisibility.Collapse, repliesVisible = true)
        assertEquals(expected, decide(ContentVisibility.Hide, protected = true))
        assertEquals(expected, decide(ContentVisibility.Hide, protected = true, details = true))
        assertEquals(expected, decide(ContentVisibility.Collapse, protected = true))
    }

    @Test
    fun `protected thread can still be collapsed manually`() {
        assertEquals(
            ThreadDecision(ContentVisibility.Collapse, repliesVisible = false),
            decide(ContentVisibility.Hide, protected = true, manual = true, details = true),
        )
    }

    @Test
    fun `revealed root shows content and thread`() {
        assertEquals(ThreadDecision(ContentVisibility.Show, repliesVisible = true), decide(ContentVisibility.Collapse, revealed = true))
        assertEquals(
            ThreadDecision(ContentVisibility.Show, repliesVisible = true),
            decide(ContentVisibility.Hide, revealed = true, details = true),
        )
    }

    @Test
    fun `reveal and manual collapse are independent`() {
        assertEquals(
            ThreadDecision(ContentVisibility.Show, repliesVisible = false),
            decide(ContentVisibility.Collapse, revealed = true, manual = true),
        )
        assertEquals(
            ThreadDecision(ContentVisibility.Collapse, repliesVisible = false),
            decide(ContentVisibility.Collapse, manual = false),
        )
    }

    @Test
    fun `reply counter skips removed replies on lists only`() {
        val replies = listOf(ContentVisibility.Show, ContentVisibility.Collapse, ContentVisibility.Hide)
        assertEquals(2, countVisibleReplies(replies, isDetails = false))
        assertEquals(3, countVisibleReplies(replies, isDetails = true))
        assertEquals(0, countVisibleReplies(emptyList(), isDetails = false))
    }
}
