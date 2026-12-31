package com.revlog.app.update

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    @Test fun `versions compare as numbers`() {
        assertTrue(isNewer("0.10.0", "0.9.0"))
        assertTrue(isNewer("v1.0", "0.9.9"))
        assertTrue(isNewer("1.0.1", "1.0"))
        for ((new, old) in listOf("1.0.0" to "1.0", "0.9.0" to "0.10.0", "1.0.0" to "1.0.0", "2.0-beta" to "1.0", "latest" to "1.0"))
            assertFalse("$new over $old", isNewer(new, old))
    }

    private fun download(sent: String, size: Long, digest: String?): String {
        val output = ByteArrayOutputStream()
        copyChecked(sent.byteInputStream(), output, Asset("revlog.apk", "https://x", size, digest))
        return output.toString()
    }

    @Test fun `only the exact file GitHub described is accepted`() {
        val sha = "sha256:2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824" // of "hello"
        assertEquals("hello", download("hello", 5, sha))
        assertEquals("hello", download("hello", 5, null))
        assertThrows(BadRelease::class.java) { download("jello", 5, sha) }
        assertThrows(BadRelease::class.java) { download("hello, and more", 5, sha) }
        assertThrows(IOException::class.java) { download("hel", 5, sha) }
    }

    @Test fun `reads GitHub's answer and finds the app file`() {
        val release = parseRelease(
            """{"tag_name":"v0.2.0","draft":false,"assets":[
               {"name":"notes.txt","browser_download_url":"https://x/notes.txt","size":3,"digest":null},
               {"name":"revlog.apk","browser_download_url":"https://x/revlog.apk","size":9,"digest":"sha256:ab"}]}""",
        )
        assertEquals("0.2.0", release.version)
        assertEquals("https://x/revlog.apk", release.apk?.url)
        assertNull(parseRelease("""{"tag_name":"v1"}""").apk)
    }

    @Test fun `a cancelled download stops at once`() {
        val out = ByteArrayOutputStream()
        val asset = Asset("revlog.apk", "", 5)
        assertThrows(CancellationException::class.java) {
            copyChecked("hello".byteInputStream(), out, asset) { throw CancellationException() }
        }
        assertEquals(0, out.size())
    }
}
