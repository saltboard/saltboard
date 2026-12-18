// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/**
 * The map credit printed on share images (`docs/ux-activity-extras.md` §3.2): the OpenFreeMap,
 * OpenMapTiles and OpenStreetMap credits plus the ODbL reference openstreetmap.org/copyright, which an
 * image must print because it cannot carry a link.
 */
class ShareMapCreditTest {
    private val strings: File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }
        .resolve("values/strings_share.xml")

    private fun string(name: String): String {
        val list = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(strings)
            .documentElement.getElementsByTagName("string")
        return (0 until list.length).map { list.item(it) as Element }
            .single { it.getAttribute("name") == name }
            .textContent
    }

    @Test
    fun shareImageCreditNamesTheSourcesAndTheOdblReference() {
        val credit = shareMapCredit(string("share_map_credit"), string("share_map_licence"))

        assertEquals(
            "©\u00A0OpenFreeMap ©\u00A0OpenMapTiles ©\u00A0OpenStreetMap\n" +
                "openstreetmap.org/copyright",
            credit,
        )
    }
}
