// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** [LogMasking]: known secrets, credentials, secret-named JSON fields and query parameters. */
class LogMaskingTest {
    @Test
    fun knownSecretsAreMaskedAnywhere() {
        val key = "synthetic-key-0123"
        assertEquals("a *** b ***c", LogMasking.mask("a $key b ${key}c", listOf(key)))
    }

    @Test
    fun shortSecretsAreNotSearchedFor() {
        assertEquals("a t b", LogMasking.mask("a t b", listOf("t")))
    }

    @Test
    fun credentialsAreMasked() {
        assertEquals(
            "Bearer *** and ApiKey ***",
            LogMasking.mask("Bearer abc.def and ApiKey k-1", emptyList()),
        )
    }

    @Test
    fun secretNamedJsonFieldsAreMasked() {
        val json = """{"access_token":"a1","accessToken":"a2","jwt":"a3",""" +
            """"personalApiToken":"a4","api_key":"a5","clientSecret":"a\"6",""" +
            """"heartRate":61,"name":"token"}"""
        assertEquals(
            """{"access_token":"***","accessToken":"***","jwt":"***",""" +
                """"personalApiToken":"***","api_key":"***","clientSecret":"***",""" +
                """"heartRate":61,"name":"token"}""",
            LogMasking.mask(json, emptyList()),
        )
    }

    @Test
    fun secretNamedQueryParametersAreMasked() {
        assertEquals(
            "/x?start=2026-12-01&access_token=***&apiKey=***&limit=10",
            LogMasking.mask(
                "/x?start=2026-12-01&access_token=abc&apiKey=def&limit=10",
                emptyList(),
            ),
        )
    }

    /** Whoever has the address has the picture; it is part of every activity list. */
    @Test
    fun theAddressOfTheProfilePictureIsMasked() {
        val json = """{"ownerProfileImageUrlLarge":"https://pictures.example/l.png",""" +
            """"profileImageUrlSmall" : "https:\/\/pictures.example\/s.png",""" +
            """"ownerProfileImageUrlMedium":null,"activityName":"Run"}"""
        assertEquals(
            """{"ownerProfileImageUrlLarge":"***","profileImageUrlSmall" : "***",""" +
                """"ownerProfileImageUrlMedium":null,"activityName":"Run"}""",
            LogMasking.mask(json, emptyList()),
        )
        // An answer cut in the middle of the address.
        val cut = """[{"ownerProfileImageUrlLarge":"https://pictures.example/pers"""
        assertEquals(
            """[{"ownerProfileImageUrlLarge":"***"""",
            LogMasking.mask(cut, emptyList()),
        )
        assertEquals(
            """[{"ownerProfileImageUrlLarge":"***"""",
            LogMasking.mask("$cut\\", emptyList()),
        )
    }

    @Test
    fun credentialOfAnAuthorizationHeader() {
        assertEquals("k-1", LogMasking.credentialOf("ApiKey k-1"))
        assertEquals("t", LogMasking.credentialOf(" Bearer t "))
        assertNull(LogMasking.credentialOf("Bearer"))
        assertNull(LogMasking.credentialOf(null))
    }
}
