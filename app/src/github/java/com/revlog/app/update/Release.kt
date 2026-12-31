package com.revlog.app.update

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Release(@SerialName("tag_name") val tag: String, val assets: List<Asset> = emptyList()) {
    val version: String get() = tag.removePrefix("v")
    val apk: Asset? get() = assets.firstOrNull { it.name.endsWith(".apk") }
}

@Serializable
data class Asset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    val size: Long,
    /** GitHub's own checksum, such as "sha256:0f3a...". Older releases do not have one. */
    val digest: String? = null,
)

private val json = Json { ignoreUnknownKeys = true }

fun parseRelease(text: String): Release = json.decodeFromString(Release.serializer(), text)

private fun parts(version: String): List<Int>? =
    version.removePrefix("v").split(".").map { it.toIntOrNull() ?: return null }

/** Compares number by number, so 0.10.0 is newer than 0.9.0. Anything that is not plain numbers is ignored. */
fun isNewer(candidate: String, installed: String): Boolean {
    val a = parts(candidate) ?: return false
    val b = parts(installed) ?: return false
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}

/** The release itself is wrong, so downloading it again soon would not help. */
class BadRelease(message: String) : Exception(message)

/** Copies the download and makes sure it is exactly the file GitHub described. */
fun copyChecked(input: InputStream, output: OutputStream, asset: Asset, checkCancelled: () -> Unit = {}) {
    val sha = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        checkCancelled()
        val n = input.read(buffer)
        if (n < 0) break
        total += n
        if (total > asset.size) throw BadRelease("The file is larger than expected")
        sha.update(buffer, 0, n)
        output.write(buffer, 0, n)
    }
    if (total != asset.size) throw IOException("The download is incomplete")
    val expected = asset.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
    val actual = sha.digest().joinToString("") { "%02x".format(it) }
    if (expected != null && !expected.equals(actual, ignoreCase = true)) throw BadRelease("The checksum is wrong")
}
