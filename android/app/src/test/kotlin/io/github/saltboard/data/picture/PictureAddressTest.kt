// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Which addresses the app may load as the own profile picture, and where it finds one. */
class PictureAddressTest {
    @Test
    fun anyHttpsHostIsAnAddress() {
        listOf(
            "https://pictures.example/a.png",
            "https://pictures.example:443/a.png",
            "https://PICTURES.example/a.png?size=large",
            "  https://a.b.c.example/  ",
        ).forEach { assertNotNull(it, PictureAddress.parse(it)) }
    }

    @Test
    fun everythingElseIsNone() {
        listOf(
            null,
            "",
            "   ",
            "null",
            "avatar.png",
            "/profile/avatar.png",
            "http://pictures.example/a.png",
            "ftp://pictures.example/a.png",
            "file:///data/data/x",
            "content://media/1",
            "data:image/png;base64,AAAA",
            "javascript:alert(1)",
            "https://",
            "https://pictures.example:8443/a.png",
            "https://pictures.example:80/a.png",
            "https://user@pictures.example/a.png",
            "https://user:secret@pictures.example/a.png",
            "https://pictures.example/" + "a".repeat(2048),
        ).forEach { assertNull("$it", PictureAddress.parse(it)) }
    }

    @Test
    fun hostsOfAPhoneOrALocalNetworkAreNone() {
        listOf(
            "127.0.0.1", "10.0.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0", "2130706433",
            "127.1", "93.184.216.34", "[::1]", "[::]", "[fe80::1]", "[fd00::1]",
            "[::ffff:10.0.0.1]", "[2606:4700::1111]", "localhost", "localhost.", "router",
            "printer.local", "printer.LOCAL.",
        ).forEach { assertNull(it, PictureAddress.parse("https://$it/a.png")) }
    }

    @Test
    fun aRedirectPassesTheSameCheck() {
        val start = checkNotNull(PictureAddress.parse("https://pictures.example/old/a.png"))
        assertEquals("https://pictures.example/new.png", start.redirect("/new.png")?.url.toString())
        assertEquals("https://other.example/b", start.redirect("//other.example/b")?.url.toString())
        listOf(
            "http://pictures.example/a.png",
            "https://10.0.0.1/",
            "https://x.example:444/",
            "ftp:x",
        )
            .forEach { assertNull(it, start.redirect(it)) }
    }

    @Test
    fun theAddressIsNotToldByAccident() {
        val address = checkNotNull(PictureAddress.parse("https://pictures.example/person.png"))
        listOf("$address", address.fingerprint).forEach {
            assertFalse(it, "person" in it || "pictures" in it)
        }
        assertEquals(address.fingerprint, parsed("https://pictures.example/person.png"))
        assertNotEquals(address.fingerprint, parsed("https://pictures.example/person2.png"))
    }

    private fun parsed(text: String) = PictureAddress.parse(text)?.fingerprint

    // ---------------------------------------------------------------- the activity list

    @Test
    fun theLargestSizeWithAnAddressIsTaken() {
        assertEquals("l", taken("""[{$LARGE:"$URL/l",$MEDIUM:"$URL/m",$SMALL:"$URL/s"}]"""))
        assertEquals("m", taken("""[{$MEDIUM:"$URL/m",$SMALL:"$URL/s"}]"""))
        assertEquals("s", taken("""[{$LARGE:null,$MEDIUM:"",$SMALL:"$URL/s"}]"""))
        assertEquals("m", taken("""[{$LARGE:"http://pictures.example/l",$MEDIUM:"$URL/m"}]"""))
    }

    @Test
    fun noAddressMeansNoPicture() {
        listOf(
            """[{"activityId":1}]""",
            """[{$LARGE:null,$MEDIUM:null,$SMALL:null}]""",
            """[{$LARGE:"",$MEDIUM:"",$SMALL:""}]""",
            """[{$LARGE:"none",$MEDIUM:"avatar.png",$SMALL:"  "}]""",
            """[{$LARGE:7,$MEDIUM:{"url":"$URL/m"},$SMALL:["$URL/s"]}]""",
        ).forEach { json ->
            val own = OwnPicture.of(Json.parseToJsonElement(json))
            assertNotNull(json, own)
            assertNull(json, own?.address)
        }
    }

    @Test
    fun aListWithoutRowsOrWithSeveralPeopleSaysNothing() {
        listOf(
            "[]",
            "[1, null]",
            """{$LARGE:"$URL/l"}""",
            """[{"ownerId":1,$LARGE:"$URL/l"},{"ownerId":2,$LARGE:"$URL/x"}]""",
            """[{"ownerId":1,$LARGE:"$URL/l"},{$LARGE:"$URL/x"}]""",
        ).forEach { assertNull(it, OwnPicture.of(Json.parseToJsonElement(it))) }
        assertEquals("l", taken("""[{"ownerId":1,$LARGE:"$URL/l"},{"ownerId":1}]"""))
    }

    private fun taken(json: String): String? = OwnPicture.of(Json.parseToJsonElement(json))
        ?.address?.url?.encodedPath?.removePrefix("/")

    private companion object {
        const val URL = "https://pictures.example"
        const val LARGE = "\"ownerProfileImageUrlLarge\""
        const val MEDIUM = "\"ownerProfileImageUrlMedium\""
        const val SMALL = "\"ownerProfileImageUrlSmall\""
    }
}
