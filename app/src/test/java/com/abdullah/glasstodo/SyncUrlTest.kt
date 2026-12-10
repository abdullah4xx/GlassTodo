package com.abdullah.glasstodo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncUrlTest {

    private fun ok(raw: String): String {
        val check = SyncUrl.normalize(raw)
        assertTrue("expected Ok for <$raw> but was $check", check is UrlCheck.Ok)
        return (check as UrlCheck.Ok).base
    }

    private fun bad(raw: String): String {
        val check = SyncUrl.normalize(raw)
        assertTrue("expected Bad for <$raw> but was $check", check is UrlCheck.Bad)
        return (check as UrlCheck.Bad).reason
    }

    @Test
    fun plainWorkerUrlStaysAsIs() {
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev"))
    }

    @Test
    fun trailingSlashIsStripped() {
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev/"))
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev///"))
    }

    @Test
    fun pastedEndpointIsStripped() {
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev/todos"))
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev/todos/"))
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev/todos/abc-123"))
    }

    @Test
    fun missingSchemeGetsHttps() {
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("glasstodo.abdullah684u.workers.dev"))
    }

    @Test
    fun spacesAndNewlinesFromPasteAreRemoved() {
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("  https://glasstodo.abdullah684u.workers.dev \n"))
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev /todos "))
    }

    @Test
    fun invisibleBidiMarksFromArabicKeyboardAreRemoved() {
        // RLM و zero-width space و NBSP
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("\u200Fhttps://glasstodo.abdullah684u.workers.dev\u200B\u00A0"))
    }

    @Test
    fun httpIsRejectedWithReason() {
        assertTrue(bad("http://glasstodo.abdullah684u.workers.dev").contains("https"))
    }

    @Test
    fun otherSchemeIsRejected() {
        bad("ftp://glasstodo.abdullah684u.workers.dev")
        bad("https:/glasstodo.abdullah684u.workers.dev")
    }

    @Test
    fun emptyUrlIsRejected() {
        bad("")
        bad("   ")
    }

    @Test
    fun hostWithoutDotIsRejected() {
        bad("https://glasstodo")
    }

    @Test
    fun extraPathIsRejectedNotSilentlyDropped() {
        assertTrue(bad("https://glasstodo.abdullah684u.workers.dev/api").contains("/api"))
    }

    @Test
    fun queryAndFragmentDoNotLeakIntoBase() {
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("https://glasstodo.abdullah684u.workers.dev/todos?x=1"))
    }

    @Test
    fun uppercaseSchemeAndHostAreNormalised() {
        assertEquals("https://glasstodo.abdullah684u.workers.dev", ok("HTTPS://Glasstodo.Abdullah684u.Workers.Dev/"))
    }

    @Test
    fun endpointIsBasePlusTodos() {
        assertEquals("https://a.b.dev/todos", SyncUrl.endpoint("https://a.b.dev"))
        assertEquals("https://a.b.dev/todos", SyncUrl.endpoint("https://a.b.dev/"))
    }
}
