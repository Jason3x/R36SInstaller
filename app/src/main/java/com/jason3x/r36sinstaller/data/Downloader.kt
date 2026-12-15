package com.jason3x.r36sinstaller.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

object Downloader {

    /**
     * Downloads every part of [choice] into [dir], resuming files already partly there.
     * [progress] gets bytes done and total. Returns the downloaded files in order.
     */
    suspend fun download(choice: ImageChoice, dir: File, progress: (Long, Long) -> Unit): List<File> {
        dir.mkdirs()
        val total = choice.totalSize
        var before = 0L
        val files = mutableListOf<File>()
        for (asset in choice.parts) {
            val file = File(dir, asset.name)
            if (!(file.exists() && file.length() == asset.size)) {
                fetch(asset, file) { done -> progress(before + done, total) }
            }
            if (file.length() != asset.size) throw IOException("${asset.name}: download incomplete")
            before += asset.size
            progress(before, total)
            files += file
        }
        return files
    }

    private suspend fun fetch(asset: Asset, file: File, progress: (Long) -> Unit) {
        var start = if (file.exists() && file.length() < asset.size) file.length() else 0L
        var url = asset.url
        var c: HttpURLConnection
        // Follow GitHub's redirect to its CDN by hand so the Range header survives
        var hops = 0
        while (true) {
            c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "R36S-Installer")
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            if (start > 0) c.setRequestProperty("Range", "bytes=$start-")
            val code = c.responseCode
            if (code in 300..399 && hops++ < 8) {
                url = c.getHeaderField("Location"); c.disconnect(); continue
            }
            if (code == 200) start = 0
            else if (code != 206) throw IOException("HTTP $code for ${asset.name}")
            break
        }
        try {
            c.inputStream.use { input ->
                FileOutputStream(file, start > 0).use { out ->
                    val buf = ByteArray(256 * 1024)
                    var done = start
                    var last = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - last > 1_000_000) { progress(done); last = done }
                    }
                    progress(done)
                }
            }
        } finally {
            c.disconnect()
        }
    }

    suspend fun sha256(file: File, progress: (Long, Long) -> Unit = { _, _ -> }): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 20)
        var done = 0L
        file.inputStream().use { input ->
            while (true) {
                coroutineContext.ensureActive()
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
                done += n
                progress(done, file.length())
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
