// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The cards on the pages of the preview ([ShareCardModel.inFormat]): the same card in each format,
 * with the map of that format only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class ShareCardModelFormatTest {
    private val story = previewModel(
        PreviewCase(
            PreviewSport.entries.first(),
            ShareFormat.Story,
            mapMode = ShareMapMode.Map,
            style = ShareStyle.Sunset,
        ),
    )

    @Test
    fun theOtherFormatKeepsTheCardButWaitsForItsOwnMap() {
        val image = checkNotNull(story.mapImage)
        assertFalse(story.mapWaiting)
        val post = story.inFormat(ShareFormat.Post, ShareMap())
        assertEquals(ShareFormat.Post, post.format)
        assertNull(post.mapImage)
        assertTrue(post.mapWaiting)
        assertSame(image, story.inFormat(ShareFormat.Story, ShareMap(image)).mapImage)
        assertSame(story.content, post.content)
        assertEquals(story.mapMode, post.mapMode)
        assertEquals(story.secondary, post.secondary)
        assertEquals(story.showBrand, post.showBrand)
        assertEquals(story.sceneSetting, post.sceneSetting)
    }
}
