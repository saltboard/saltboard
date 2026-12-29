// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ViewParent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.window.DialogWindowProvider
import io.github.saltboard.feature.settings.RESET_ROW_TAG

/**
 * Opens the question of "Reset to defaults" on the settings the way a finger does, and draws what
 * the phone shows. A dialog is a window of its own, which no capture of the page holds: the image is
 * the page, dimmed as much as the dialog's window asks for, with the dialog in the middle.
 * [settle] lets the screen settle for a number of its steps (the test's clock).
 */
class QaResetDialog(private val compose: ComposeTestRule, private val settle: (Int) -> Unit) {
    fun openAndCapture(): Bitmap {
        compose.onNodeWithTag(RESET_ROW_TAG).performScrollTo()
        settle(STEPS)
        compose.onNodeWithTag(RESET_ROW_TAG).performSemanticsAction(SemanticsActions.OnClick)
        settle(STEPS)
        val page = compose.onNode(isRoot() and !hasAnyDescendant(isDialog()))
            .captureToImage().asAndroidBitmap()
        val node = compose.onNode(isDialog())
        val dialog = node.captureToImage().asAndroidBitmap()
        val image = page.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(image).apply {
            drawColor(Color.argb(dim(node.fetchSemanticsNode().root), 0f, 0f, 0f))
            drawBitmap(
                dialog.copy(Bitmap.Config.ARGB_8888, false),
                (image.width - dialog.width) / 2f,
                (image.height - dialog.height) / 2f,
                null,
            )
        }
        return image
    }

    /** How much the window of the dialog dims what is behind it, 0 to 1. */
    private fun dim(root: RootForTest?): Float {
        val view = (root as ViewRootForTest).view
        return generateSequence<ViewParent>(view.parent) { it.parent }
            .filterIsInstance<DialogWindowProvider>()
            .first().window.attributes.dimAmount
    }

    private companion object {
        /** Settle steps after the scroll and after the tap: the dialog fades in. */
        const val STEPS = 20
    }
}
