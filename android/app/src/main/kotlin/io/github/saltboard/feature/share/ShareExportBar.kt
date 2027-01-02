// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.ui.session.SESSION_PAGE_WIDTH
import kotlinx.coroutines.launch

/**
 * The buttons that hand the image over, as wide as the page of an activity at most. The image is
 * drawn from the preview's [layer]; what came of it is reported on [snackbar] or by the share
 * sheet. While a part of the sessions or the map of the chosen format is still to come
 * ([mapWaiting]) there is nothing to hand over.
 */
@Composable
internal fun ShareExportBar(
    content: ShareContent,
    state: ShareUiState,
    mapWaiting: Boolean,
    actions: ShareActions,
    layer: GraphicsLayer,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    val summary = shareSummary(content, state.options.showName)
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val failedText = stringResource(R.string.share_failed)
    ExportReport(state.export, snackbar, actions.onExportHandled)

    // A tap while the image is drawn or written is ignored.
    var rendering by remember { mutableStateOf(false) }
    fun export(target: ShareTarget) {
        if (rendering || state.export == ShareExport.Running) return
        rendering = true
        scope.launch {
            val bitmap = layer.toShareBitmap(state.options.format)
            rendering = false
            if (bitmap == null) {
                snackbar.showSnackbar(failedText)
            } else {
                actions.onExport(bitmap, target)
            }
        }
    }
    ExportButtons(
        // Never an image with a part or the map silently left out.
        enabled = !state.sessions.waiting && !mapWaiting,
        onSave = { export(ShareTarget.Pictures) },
        onShare = { export(ShareTarget.Sheet(summary, chooserTitle)) },
        modifier = Modifier.widthIn(max = SESSION_PAGE_WIDTH),
    )
}

/** Reports the result of an export once ([onHandled]): on [snackbar], or by the share sheet. */
@Composable
private fun ExportReport(export: ShareExport, snackbar: SnackbarHostState, onHandled: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedText = stringResource(R.string.share_saved)
    val failedText = stringResource(R.string.share_failed)
    val handled by rememberUpdatedState(onHandled)
    LaunchedEffect(export) {
        val text = when (export) {
            ShareExport.Saved -> savedText

            ShareExport.Failed -> failedText

            is ShareExport.Ready -> try {
                context.startActivity(export.chooser)
                null
            } catch (_: ActivityNotFoundException) {
                failedText
            }

            ShareExport.Idle, ShareExport.Running -> return@LaunchedEffect
        }
        handled()
        // Outside this effect, which the state change above restarts.
        text?.let { scope.launch { snackbar.showSnackbar(it) } }
    }
}

/**
 * The preview's layer as a software copy at the exact size of [format], as a layer can be a
 * hardware bitmap and off by a pixel after rounding; null when it cannot be drawn.
 */
private suspend fun GraphicsLayer.toShareBitmap(format: ShareFormat): Bitmap? = suspendRunCatching {
    val image = toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
    if (image.width == format.widthPx && image.height == format.heightPx) {
        image
    } else {
        Bitmap.createScaledBitmap(image, format.widthPx, format.heightPx, true)
    }
}.getOrNull()
