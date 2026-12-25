package io.github.michaelstetefeldt.pfotenwissen.core.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppVersionTest {

    private fun v(text: String) = AppVersion.parse(text) ?: error("not readable: $text")

    private fun assertAscending(vararg texts: String) {
        val versions = texts.map { v(it) }
        versions.zipWithNext().forEach { (a, b) ->
            assertTrue(a < b, "$a < $b")
            assertTrue(b > a, "$b > $a")
        }
        assertEquals(versions, versions.reversed().sorted(), "sorting gives the same order")
    }

    @Test
    fun `betas come before their release and patches after it`() {
        assertAscending("0.11.0-beta.1", "0.11.0-beta.2", "0.11.0", "0.11.1")
        assertAscending("0.9.0", "0.10.0-beta.1", "0.10.0", "0.11.0-beta.1", "1.0.0", "1.0.1", "1.1.0", "2.0.0")
    }

    @Test
    fun `pre-releases are ordered as semver org describes`() {
        // The example from the specification, point 11.
        assertAscending("1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta", "1.0.0-beta.2", "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0")
    }

    @Test
    fun `numbers compare as numbers - also long ones`() {
        assertAscending("0.11.0-beta.2", "0.11.0-beta.10", "0.11.0-beta.100")
        assertAscending("1.0.0-beta.99999999999999999999", "1.0.0-beta.100000000000000000000")
        assertAscending("0.9.0", "0.10.0", "0.100.0")
    }

    @Test
    fun `a leading v and build metadata are allowed - the metadata does not count`() {
        assertEquals(v("0.11.0-beta.1"), v("v0.11.0-beta.1"))
        assertEquals(v("1.0.0"), v(" V1.0.0 "))
        assertEquals(v("1.0.0"), v("1.0.0+42"))
        assertEquals(0, v("1.0.0-rc.1+build.5").compareTo(v("1.0.0-rc.1+build.6")))
        assertEquals(AppVersion(0, 11, 0, listOf("beta", "1")), v("v0.11.0-beta.1+sha.5114f85"))
    }

    @Test
    fun `it prints without v and without build metadata`() {
        assertEquals("0.11.0-beta.1", v("v0.11.0-beta.1+42").toString())
        assertEquals("0.11.0", v("v0.11.0").toString())
        assertEquals("1.0.0-x-y.7", v("1.0.0-x-y.7").toString())
    }

    @Test
    fun `everything else is no version and is never compared`() {
        listOf(
            null, "", " ", "v", "dev-12", "dev", "1.0", "1", "0.11", "1.0.0.0", "01.0.0", "1.02.0", "1.0.0-beta.01",
            "1.0.0-", "1.0.0-beta..1", "1.0.0+", "1.0.0-beta_1", "1.0.0 beta", "vv1.0.0", "1.0.0-ä", "１.０.０",
            "99999999999.0.0", "1.0.0-" + "a".repeat(200),
        ).forEach { assertNull(AppVersion.parse(it), "„$it“") }
    }
}
