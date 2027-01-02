// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaMaps
import io.github.saltboard.qa.QaScreen
import io.github.saltboard.qa.ScreenshotRenderTest
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.settle
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(
    org.robolectric.annotation.GraphicsMode.Mode.NATIVE,
)
@Config(sdk = [35], application = android.app.Application::class)
class ProbeTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    private val manager
        get() = RuntimeEnvironment.getApplication()
            .getSystemService(AccessibilityManager::class.java)

    private val reader = object : ExternalResource() {
        override fun before() {
            shadowOf(manager).setEnabledAccessibilityServiceList(
                listOf(
                    AccessibilityServiceInfo().apply {
                        feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN
                    },
                ),
            )
            shadowOf(manager).setEnabled(true)
            shadowOf(manager).setTouchExplorationEnabled(true)
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(ShippedLanguageRule("en", "w411dp-h6000dp-mdpi"))
        .around(reader)
        .around(compose)

    private val out = StringBuilder()

    private fun show(screen: String, dataSet: QaDataSet): SyntheticApp {
        val qaScreen = QaScreen.parse(screen)
        val app = SyntheticApp(compose.activity, dataSet)
        app.applySettings(ScreenshotRenderTest.start(qaScreen), "units=metric")
        val route = ScreenshotRenderTest.launchRoute(qaScreen, app.account)
        compose.mainClock.autoAdvance = false
        compose.setContent { QaMaps { SaltboardRoot(app.container, route) } }
        compose.settle(60)
        return app
    }

    private fun dump(title: String) {
        out.append("\n=== $title\n")
        compose.onAllNodes(isRoot()).fetchSemanticsNodes().forEach { root ->
            val view = (root.root as ViewRootForTest).view
            out.append("ROOT ${root.id} provider=${view.accessibilityNodeProvider}\n")
            node(view, View.NO_ID, 0)
        }
    }

    private fun childIds(info: AccessibilityNodeInfo): List<Int> = runCatching {
        val get = AccessibilityNodeInfo::class.java.getMethod("getChildId", Int::class.java)
        (0 until info.childCount).map { ((get.invoke(info, it) as Long) shr 32).toInt() }
    }.getOrElse {
        out.append("!! ${it.cause ?: it}\n")
        emptyList()
    }

    private fun node(view: View, id: Int, depth: Int) {
        val info = view.accessibilityNodeProvider?.createAccessibilityNodeInfo(id)
        if (info == null) {
            out.append("  ".repeat(depth)).append("$id null\n")
            return
        }
        listOf(BEFORE, "androidx.compose.ui.semantics.testTraversalBefore").forEach {
            view.accessibilityNodeProvider?.addExtraDataToAccessibilityNodeInfo(id, info, it, null)
        }
        if (depth == 3) out.append("extras ${info.extras.keySet()}\n")
        val b = android.graphics.Rect().also(info::getBoundsInScreen)
        out.append("  ".repeat(depth)).append(
            listOfNotNull(
                "$id",
                "$b",
                info.className?.toString()?.substringAfterLast('.'),
                info.text?.let { "t='$it'" },
                info.contentDescription?.let { "d='$it'" },
                info.stateDescription?.let { "s='$it'" },
                info.hintText?.let { "hint='$it'" },
                info.paneTitle?.let { "pane='$it'" },
                info.extras?.getCharSequence("AccessibilityNodeInfo.roleDescription")
                    ?.let { "role='$it'" },
                "FOCUSABLE_SR".takeIf { info.isScreenReaderFocusable },
                "heading".takeIf { info.isHeading },
                "clickable".takeIf { info.isClickable },
                "focusable".takeIf { info.isFocusable },
                "checkable".takeIf { info.isCheckable },
                "checked".takeIf { info.isChecked },
                "selected".takeIf { info.isSelected },
                "disabled".takeIf { !info.isEnabled },
                "invisible".takeIf { !info.isVisibleToUser },
                "unimportant".takeIf { !info.isImportantForAccessibility },
                "scrollable".takeIf { info.isScrollable },
                info.liveRegion.takeIf { it != 0 }?.let { "live=$it" },
                info.collectionInfo?.let { "coll=${it.rowCount}x${it.columnCount}" },
                info.collectionItemInfo?.let { "item=${it.rowIndex},${it.columnIndex}" },
                before(info)?.let { "before=$it" },
                "actions=" + info.actionList.map { "${it.id}:${it.label ?: ""}" },
            ).joinToString(" "),
        ).append("\n")
        childIds(info).forEach { node(view, it, depth + 1) }
    }

    private fun before(info: AccessibilityNodeInfo): String =
        "${info.extras.getInt(BEFORE, -1)}/${runCatching { info.traversalBefore }}"

    private val BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"

    private fun done(): Nothing = throw AssertionError(out.toString())

    @Test
    fun share() {
        show("share-screen", QaDataSet.RunWithLaps)
        dump("share")
        done()
    }

    @Test
    fun today() {
        show("today", QaDataSet.TypicalDay)
        dump("today")
        val arrow = compose.onAllNodes(
            androidx.compose.ui.test.hasContentDescription("Previous day", substring = true),
        )
        out.append("arrows ${arrow.fetchSemanticsNodes().size}\n")
        val node: SemanticsNode = arrow.fetchSemanticsNodes().first()
        val view = (node.root as ViewRootForTest).view
        view.accessibilityNodeProvider.performAction(
            node.id,
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,
            null,
        )
        compose.settle(10)
        val sent = shadowOf(manager).sentAccessibilityEvents.size
        view.accessibilityNodeProvider
            .performAction(node.id, AccessibilityNodeInfo.ACTION_CLICK, null)
        compose.settle(60)
        shadowOf(manager).sentAccessibilityEvents.drop(sent).forEach {
            out.append("EVENT type=${it.eventType} change=${it.contentChangeTypes} ${it.text} " +
                "d=${it.contentDescription} src=${runCatching { sourceId(it) }}\n")
        }
        dump("today after")
        done()
    }

    @Test
    fun lap() {
        show("activity-detail", QaDataSet.RunWithLaps)
        dump("detail")
        val sent = shadowOf(manager).sentAccessibilityEvents.size
        io.github.saltboard.qa.QaLapSelector(compose) { compose.settle(it) }.select(2)
        shadowOf(manager).sentAccessibilityEvents.drop(sent).forEach {
            out.append("EVENT type=${it.eventType} change=${it.contentChangeTypes} ${it.text} " +
                "d=${it.contentDescription} src=${runCatching { sourceId(it) }}\n")
        }
        dump("detail after")
        done()
    }

    private fun sourceId(event: android.view.accessibility.AccessibilityEvent): Long {
        val get = android.view.accessibility.AccessibilityRecord::class.java
            .getMethod("getSourceNodeId")
        return (get.invoke(event) as Long) shr 32
    }
}
