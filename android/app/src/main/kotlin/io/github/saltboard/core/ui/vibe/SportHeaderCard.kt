// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Start and end inset of the header card's text. */
private val HEADER_TEXT_INSET = 20.dp

/** Top of the scrim: [SPORT_HEADER_SCRIM_LEAD_DP] above the text area. */
private val SCRIM_TOP = (SPORT_HEADER_SCENE_DP - SPORT_HEADER_SCRIM_LEAD_DP).dp

/** Space under the attribution line, to the card's bottom edge. */
private val HEADER_TEXT_BOTTOM = 8.dp

/**
 * The illustrated header card of a water sport without GPS (docs/ux-art.md §6.3): the sport
 * scene in full colour on top ([SPORT_HEADER_SCENE_DP], empty sky cut), the scene's front wave
 * colour continuing below it with a sea-ink scrim, and the title, [subtitle] (date · place) and
 * [attribution] in fixed light ink on that dark sea (≥ 7:1 in both themes). The card grows with
 * the font scale; the text never moves up into the scene. TalkBack reads it as one node; the
 * scene is decorative. The caller shows it only while "Surf art" is on.
 *
 * @param attribution the "Data from Garmin …" line, drawn in the ink colour it is given.
 * @param setting the local scene (docs/ux-art.md §7); its water palette also colours the sea
 *   under the text.
 */
@Composable
fun SportHeaderCard(
    motif: SportMotif,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    setting: SceneSetting = SceneSetting.Tropical,
    attribution: @Composable (ink: Color) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val water = setting.water?.takeIf { sceneChanges(motif, setting) }
    val sea = Color(sportHeaderSea(dark, water))
    val scrim = Color(sportHeaderScrim(dark))
    val ink = Color(SPORT_HEADER_INK)
    val inkSecondary = Color(SPORT_HEADER_INK_SECONDARY)
    val kneeAlpha = sportHeaderScrimAlpha(SPORT_HEADER_SCRIM_KNEE)
    Card(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = sea, contentColor = ink),
    ) {
        Box(Modifier.fillMaxWidth()) {
            SportArt(
                motif = motif,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SPORT_HEADER_SCENE_DP.dp)
                    .clearAndSetSemantics {},
                cropTop = sportHeaderCropTop(motif),
                nudgeX = sportHeaderNudgeX(motif),
                setting = setting,
            )
            // The scrim: from SPORT_HEADER_SCRIM_LEAD_DP above the text area to the bottom edge.
            Spacer(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val top = SCRIM_TOP.toPx()
                        val height = size.height - top
                        if (height <= 0f) return@drawBehind
                        drawRect(
                            Brush.verticalGradient(
                                0f to scrim.copy(alpha = 0f),
                                SPORT_HEADER_SCRIM_KNEE to scrim.copy(alpha = kneeAlpha),
                                1f to scrim.copy(alpha = SPORT_HEADER_SCRIM_ALPHA),
                                startY = top,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, top),
                            size = Size(size.width, height),
                        )
                    },
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = SPORT_HEADER_SCENE_DP.dp)
                    .heightIn(min = SPORT_HEADER_TEXT_DP.dp)
                    .padding(
                        start = HEADER_TEXT_INSET,
                        end = HEADER_TEXT_INSET,
                        bottom = HEADER_TEXT_BOTTOM,
                    ),
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = inkSecondary,
                    )
                }
                attribution(inkSecondary)
            }
        }
    }
}
