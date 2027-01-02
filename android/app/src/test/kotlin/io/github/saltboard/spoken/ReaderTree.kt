// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import android.graphics.Rect
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityNodeProvider
import io.github.saltboard.core.ui.Bidi

/**
 * A node of the screen as Android hands it to an accessibility service such as TalkBack: what
 * Compose puts into its [AccessibilityNodeInfo], not the semantics of the code. Only what the
 * [SpokenScreen] needs.
 *
 * @property written the text on the screen, or the hint of an empty field.
 * @property description what the app gives to be read instead.
 * @property state "Selected", "On", or a state of the app's own; a checkbox that gives none is
 *   "Checked" or "Not checked".
 * @property role the kind of control in the words of the transcripts, null for none.
 * @property before the id of the node that is read after this one; null when nothing says so.
 * @property actions the app's own actions by their id, as TalkBack's menu lists them.
 */
internal data class ReaderNode(
    val id: Int,
    val written: String?,
    val description: String?,
    val state: String?,
    val role: String?,
    val before: Int?,
    val actions: Map<Int, String>,
    val tap: String?,
    val longPress: String?,
    val flags: Set<Flag>,
    val place: String?,
    val children: List<ReaderNode>,
) {
    enum class Flag { Clickable, Stop, Heading, Disabled, Live, Focused, AtSide }

    operator fun contains(flag: Flag): Boolean = flag in flags

    /** This node and all under it. */
    fun all(): Sequence<ReaderNode> = sequenceOf(this) + children.asSequence().flatMap { it.all() }
}

private val SPACES = Regex("""\p{Zs}""")

/** [text] with usual spaces and without the marks of its direction, which no voice reads. */
internal fun plain(text: CharSequence): String = Bidi.strip("$text").replace(SPACES, " ")

/**
 * Reads the nodes of a window, [width] px wide, from its [provider], as a service asks for them one
 * by one.
 */
internal class ReaderTree(private val provider: AccessibilityNodeProvider, private val width: Int) {
    fun root(): ReaderNode = checkNotNull(read(View.NO_ID, null)) { "the window has no nodes" }

    /** The node [id] and all under it; [group] is the closest list or row of choices around. */
    private fun read(id: Int, group: AccessibilityNodeInfo.CollectionInfo?): ReaderNode? {
        val info = provider.createAccessibilityNodeInfo(id)?.takeIf { it.isVisibleToUser }
            ?: return null
        provider.addExtraDataToAccessibilityNodeInfo(id, info, BEFORE, null)
        return ReaderNode(
            id = id,
            written = (info.text ?: info.hintText).spoken(),
            description = info.contentDescription.spoken(),
            state = state(info),
            role = role(info),
            before = info.extras.getInt(BEFORE, View.NO_ID).takeIf { it != View.NO_ID },
            actions = info.actionList.filter { it.id !in TAPS && it.label != null }
                .associate { it.id to plain(it.label) },
            tap = info.label(AccessibilityAction.ACTION_CLICK),
            longPress = info.label(AccessibilityAction.ACTION_LONG_CLICK),
            flags = flags(info),
            place = place(info, group),
            children = (0 until info.childCount).mapNotNull {
                read(childId(info, it), info.collectionInfo ?: group)
            },
        )
    }

    private fun state(info: AccessibilityNodeInfo): String? =
        info.stateDescription.spoken() ?: when {
            info.isSelected -> "Selected"
            !info.isCheckable -> null
            info.isChecked -> "Checked"
            else -> "Not checked"
        }

    /** Whether the window's left or right side cuts the node off, as in a row that scrolls. */
    private fun isAtSide(info: AccessibilityNodeInfo): Boolean {
        val bounds = Rect().also(info::getBoundsInScreen)
        return (bounds.left <= 0) != (bounds.right >= width)
    }

    private fun flags(info: AccessibilityNodeInfo): Set<ReaderNode.Flag> = listOfNotNull(
        ReaderNode.Flag.Clickable.takeIf { info.isClickable || info.isLongClickable },
        ReaderNode.Flag.Stop.takeIf { info.isScreenReaderFocusable },
        ReaderNode.Flag.Heading.takeIf { info.isHeading },
        ReaderNode.Flag.Disabled.takeIf { !info.isEnabled },
        ReaderNode.Flag.Live.takeIf { info.liveRegion != View.ACCESSIBILITY_LIVE_REGION_NONE },
        ReaderNode.Flag.Focused.takeIf { info.isAccessibilityFocused },
        ReaderNode.Flag.AtSide.takeIf { isAtSide(info) },
    ).toSet()

    /** "2 of 4" for a choice in a row or column of them. */
    private fun place(
        info: AccessibilityNodeInfo,
        group: AccessibilityNodeInfo.CollectionInfo?,
    ): String? {
        val item = info.collectionItemInfo ?: return null
        if (group == null) return null
        val index = maxOf(item.rowIndex, item.columnIndex)
        return "${index + 1} of ${maxOf(group.rowCount, group.columnCount)}"
    }

    private fun role(info: AccessibilityNodeInfo): String? =
        info.extras.getCharSequence(ROLE_DESCRIPTION)?.toString()?.lowercase()
            ?: ROLES[info.className?.toString()?.substringAfterLast('.')]

    private fun AccessibilityNodeInfo.label(action: AccessibilityAction): String? =
        actionList.firstOrNull { it.id == action.id }?.label.spoken()

    private fun CharSequence?.spoken(): String? = this?.let(::plain)?.takeIf { it.isNotBlank() }

    private companion object {
        /** Where Compose tells its tests which node it puts after another one. */
        const val BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"

        /** Where androidx keeps the role of a node without a class of its own. */
        const val ROLE_DESCRIPTION = "AccessibilityNodeInfo.roleDescription"

        val TAPS = setOf(
            AccessibilityAction.ACTION_CLICK.id,
            AccessibilityAction.ACTION_LONG_CLICK.id,
        )
        val ROLES = mapOf(
            "Button" to "button",
            "CheckBox" to "checkbox",
            "RadioButton" to "radio button",
            "EditText" to "edit box",
            "ImageView" to "image",
            "Spinner" to "drop-down list",
            "SeekBar" to "slider",
            "ProgressBar" to "progress bar",
        )

        /** `AccessibilityNodeInfo.getChildId`, which apps cannot call: the node and its window. */
        private val CHILD_ID =
            AccessibilityNodeInfo::class.java.getMethod("getChildId", Int::class.java)

        fun childId(info: AccessibilityNodeInfo, index: Int): Int =
            (CHILD_ID.invoke(info, index) as Long shr Int.SIZE_BITS).toInt()
    }
}
