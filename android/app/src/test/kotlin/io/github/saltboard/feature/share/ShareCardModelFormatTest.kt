// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The card on the preview pager's other page ([ShareCardModel.inFormat]): the same card in the
 * other format, without the map image drawn for the chosen one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class ShareCardModelFormatTest {
    private val story = previewModel(
        SharePreviewRenderTest.PreviewCase(
            PreviewSport.entries.first(),
            ShareFormat.Story,
            mapMode = ShareMapMode.Map,
            style = ShareStyle.Sunset,
        ),
    )

    @Test
    fun theChosenFormatIsTheCardItself() {
        assertSame(story, story.inFormat(ShareFormat.Story))
    }

    @Test
    fun theOtherFormatKeepsTheCardButWaitsForItsOwnMap() {
        assertNotNull(story.mapImage)
        val post = story.inFormat(ShareFormat.Post)
        assertEquals(ShareFormat.Post, post.format)
        assertNull(post.mapImage)
        assertSame(story.content, post.content)
        assertEquals(story.mapMode, post.mapMode)
        assertEquals(story.secondary, post.secondary)
        assertEquals(story.showBrand, post.showBrand)
        assertEquals(story.sceneSetting, post.sceneSetting)
    }
}
