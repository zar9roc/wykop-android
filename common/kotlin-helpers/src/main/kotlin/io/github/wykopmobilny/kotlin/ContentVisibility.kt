package io.github.wykopmobilny.kotlin

enum class BlacklistMode {
    Hide,
    Collapse,
    Mark,
}

enum class ContentFilterMode {
    Show,
    Collapse,
    Hide,
}

enum class ContentVisibility {
    Show,
    Collapse,
    Hide,
}

sealed class BlockReason {
    data class Blacklist(
        val subject: String,
    ) : BlockReason()

    object NewUser : BlockReason()

    object NoTags : BlockReason()
}

data class VisibilityModes(
    val blacklist: BlacklistMode,
    val newUser: ContentFilterMode,
    val noTags: ContentFilterMode,
)

data class VisibilityDecision(
    val visibility: ContentVisibility,
    val reason: BlockReason?,
) {
    companion object {
        val Shown = VisibilityDecision(visibility = ContentVisibility.Show, reason = null)
    }
}

fun decideVisibility(
    blacklistSubject: String?,
    isNewUser: Boolean,
    hasNoTags: Boolean,
    modes: VisibilityModes,
    isDeleted: Boolean = false,
): VisibilityDecision {
    if (isDeleted) return VisibilityDecision.Shown
    val candidates =
        listOfNotNull(
            blacklistSubject?.let { BlockReason.Blacklist(it) to modes.blacklist.toVisibility() },
            (BlockReason.NewUser to modes.newUser.toVisibility()).takeIf { isNewUser },
            (BlockReason.NoTags to modes.noTags.toVisibility()).takeIf { hasNoTags },
        )
    val strictest = candidates.maxByOrNull { (_, visibility) -> visibility.ordinal }
    return if (strictest == null || strictest.second == ContentVisibility.Show) {
        VisibilityDecision.Shown
    } else {
        VisibilityDecision(visibility = strictest.second, reason = strictest.first)
    }
}

fun BlacklistMode.toVisibility(): ContentVisibility =
    when (this) {
        BlacklistMode.Hide -> ContentVisibility.Hide
        BlacklistMode.Collapse -> ContentVisibility.Collapse
        BlacklistMode.Mark -> ContentVisibility.Show
    }

fun ContentFilterMode.toVisibility(): ContentVisibility =
    when (this) {
        ContentFilterMode.Show -> ContentVisibility.Show
        ContentFilterMode.Collapse -> ContentVisibility.Collapse
        ContentFilterMode.Hide -> ContentVisibility.Hide
    }

fun migrateBlacklistMode(serverFilteringEnabled: Boolean): BlacklistMode =
    if (serverFilteringEnabled) BlacklistMode.Hide else BlacklistMode.Mark

fun migrateContentFilterMode(
    filterEnabled: Boolean,
    hideBlockedContent: Boolean,
): ContentFilterMode =
    when {
        !filterEnabled -> ContentFilterMode.Show
        hideBlockedContent -> ContentFilterMode.Hide
        else -> ContentFilterMode.Collapse
    }

fun blacklistModeForSwitch(
    checked: Boolean,
    lastVisibleMode: BlacklistMode?,
): BlacklistMode =
    if (checked) {
        BlacklistMode.Hide
    } else {
        lastVisibleMode?.takeIf { it != BlacklistMode.Hide } ?: BlacklistMode.Mark
    }

fun parseBlacklistMode(value: String?): BlacklistMode? = BlacklistMode.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }

data class ThreadDecision(
    val root: ContentVisibility,
    val repliesVisible: Boolean,
)

fun decideThread(
    rootVisibility: ContentVisibility,
    isRootRevealed: Boolean,
    isManuallyCollapsed: Boolean,
    isProtected: Boolean,
    isDetails: Boolean,
): ThreadDecision {
    val isRootFiltered = rootVisibility != ContentVisibility.Show && !isRootRevealed
    return when {
        !isRootFiltered -> ThreadDecision(root = ContentVisibility.Show, repliesVisible = !isManuallyCollapsed)
        isProtected -> ThreadDecision(root = ContentVisibility.Collapse, repliesVisible = !isManuallyCollapsed)
        rootVisibility == ContentVisibility.Hide && !isDetails -> ThreadDecision(root = ContentVisibility.Hide, repliesVisible = false)
        else -> ThreadDecision(root = ContentVisibility.Collapse, repliesVisible = false)
    }
}

fun countVisibleReplies(
    replies: List<ContentVisibility>,
    isDetails: Boolean,
): Int = if (isDetails) replies.size else replies.count { it != ContentVisibility.Hide }
