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

    private fun bad(raw: String): UrlReason {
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
        assertEquals(UrlReason.HTTP, bad("http://glasstodo.abdullah684u.workers.dev"))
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
        val check = SyncUrl.normalize("https://glasstodo.abdullah684u.workers.dev/api")
        assertTrue("expected Bad for the extra path but was $check", check is UrlCheck.Bad)
        check as UrlCheck.Bad
        assertEquals(UrlReason.PATH, check.reason)
        assertEquals("/api", check.detail)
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
