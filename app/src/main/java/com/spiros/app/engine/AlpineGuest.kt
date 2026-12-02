package com.spiros.app.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Track B2 test guest: Alpine Linux "virt" kernel + initramfs (~30 MB), downloaded on
 * demand into app-private storage. The initramfs fetches the rest of the system
 * (modloop) through QEMU's user-mode network and boots to a root shell.
 *
 * The kernel, initramfs and modloop come from SpirOS's "lab-alpine" release, where CI
 * mirrors one Alpine netboot set (so the three always match) and publishes their
 * SHA-256. Each download is checked against it before QEMU ever runs it.
 */
object AlpineGuest {
    private const val BRANCH = "v3.20"
    private const val BASE = "https://github.com/inzohussein-blip/SpirOS/releases/download/lab-alpine"
    // Alpine packages are signed by Alpine and checked by apk inside the guest.
    private const val GUEST_MIRROR = "http://dl-cdn.alpinelinux.org/alpine/$BRANCH"

    data class Files(val kernel: File, val initrd: File)

    // "alpine2": files from before checksums were checked are never used again.
    fun dir(context: Context) = File(context.noBackupFilesDir, "lab/alpine2")

    fun isDownloaded(context: Context): Boolean =
        File(dir(context), "vmlinuz-virt").isFile && File(dir(context), "initramfs-virt").isFile

    suspend fun ensure(context: Context, onProgress: (Float) -> Unit): Files = withContext(Dispatchers.IO) {
        synchronized(this@AlpineGuest) { download(context, onProgress) }
    }

    private fun download(context: Context, onProgress: (Float) -> Unit): Files {
        File(context.noBackupFilesDir, "lab/alpine").deleteRecursively() // unverified, older layout
        val dir = dir(context).apply { mkdirs() }
        val names = listOf("vmlinuz-virt", "initramfs-virt")
        names.forEachIndexed { i, name ->
            val target = File(dir, name)
            if (target.isFile) return@forEachIndexed
            val expected = text("$BASE/$name.sha256").trim().substringBefore(' ').lowercase()
            check(expected.length == 64) { "No checksum published for $name" }
            download("$BASE/$name", target, expected) { p -> onProgress((i + p) / names.size) }
        }
        onProgress(1f)
        return Files(File(dir, names[0]), File(dir, names[1]))
    }

    /** Kernel command line: serial console, DHCP, and where to fetch the rest of Alpine. */
    fun kernelArgs(): String = listOf(
        "console=ttyAMA0",
        "ip=dhcp",
        "alpine_repo=$GUEST_MIRROR/main",
        "modloop=$BASE/modloop-virt",
    ).joinToString(" ")

    private fun text(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode} for $url" }
            return connection.inputStream.use { String(it.readBytes()) }
        } finally {
            connection.disconnect()
        }
    }

    /** Downloads [url] to [target] only if its SHA-256 is [sha256]. */
    private fun download(url: String, target: File, sha256: String, onProgress: (Float) -> Unit) {
        val tmp = File(target.path + ".part")
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode} for $url" }
            val total = connection.contentLengthLong
            val md = MessageDigest.getInstance("SHA-256")
            connection.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        md.update(buffer, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            val actual = md.digest().joinToString("") { "%02x".format(it) }
            check(actual == sha256) { "Checksum mismatch: the download is damaged or was altered" }
            check(tmp.renameTo(target)) { "rename failed" }
        } finally {
            connection.disconnect()
            tmp.delete()
        }
    }
}
