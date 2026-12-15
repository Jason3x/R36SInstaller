package com.jason3x.r36sinstaller.flash

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import com.jason3x.r36sinstaller.data.ImageReader
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * The image to write, as EtchDroid sees it: a plain .img of known size, but decompressed on the
 * fly from the downloaded archive each time it is opened (write, then verification). Nothing is
 * unpacked on the phone, so a 12 GB ArkOS image only needs its 4 GB download.
 */
class ImageProvider : ContentProvider() {

    /** What the provider serves: the archive parts, the name to read them by, and the image size. */
    data class Served(val parts: List<File>, val archiveName: String, val imageName: String, val size: Long)

    companion object {
        private const val TAG = "R36SInstaller"
        private const val PREFS = "r36_served"

        fun authority(ctx: Context) = ctx.packageName + ".r36image"

        /** Publishes [s] and returns the URI to hand to EtchDroid. */
        fun serve(ctx: Context, s: Served): Uri {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("parts", s.parts.joinToString("\n") { it.path })
                .putString("archive", s.archiveName)
                .putString("image", s.imageName)
                .putLong("size", s.size)
                .apply()
            return Uri.Builder().scheme("content").authority(authority(ctx)).appendPath(s.imageName).build()
        }

        fun served(ctx: Context): Served? {
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val parts = p.getString("parts", null)?.split("\n")?.filter { it.isNotEmpty() }?.map { File(it) } ?: return null
            val s = Served(parts, p.getString("archive", null) ?: return null, p.getString("image", null) ?: return null, p.getLong("size", -1))
            return s.takeIf { it.size > 0 && it.parts.isNotEmpty() && it.parts.all { f -> f.isFile } }
        }

        fun clear(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    override fun onCreate() = true

    private fun current(): Served = served(context!!) ?: throw FileNotFoundException("No image to serve")

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val s = current()
        val cols = projection?.filter { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE }?.toTypedArray()
            ?.takeIf { it.isNotEmpty() } ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(cols, 1).apply {
            addRow(cols.map { if (it == OpenableColumns.SIZE) s.size else s.imageName })
        }
    }

    override fun getType(uri: Uri) = "application/octet-stream"

    /** The stream being served: only one decoder at a time (dArkOSen's needs 256 MB of memory). */
    private class Job(val write: ParcelFileDescriptor) { var thread: Thread? = null }
    private val lock = Any()
    private var running: Job? = null

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read only")
        val s = current()
        val (read, write) = ParcelFileDescriptor.createReliablePipe()
        val job = Job(write)
        val previous = synchronized(lock) { running?.takeIf { it.thread?.isAlive == true }.also { running = job } }
        job.thread = Thread({
            // EtchDroid may hold several streams at once (it reads the image while writing): never
            // stop another one. A stream whose reader is gone ends by itself at its next write, so
            // just give it a moment to free its decoder memory before allocating another one.
            previous?.thread?.let { t -> runCatching { t.join(2_000) } }
            if (previous != null) System.gc()
            try {
                ImageReader.open(s.parts, s.archiveName).use { img ->
                    ParcelFileDescriptor.AutoCloseOutputStream(write).use { out ->
                        val buf = ByteArray(1 shl 20)
                        while (true) {
                            val n = img.stream.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
            } catch (e: IOException) {
                // The reader closed its end early (EtchDroid only peeked at the header, or the job
                // stopped): nothing to report. Anything else is passed on to the reader.
                if (e.message?.contains("EPIPE") != true && e.message?.contains("Broken pipe") != true) {
                    Log.w(TAG, "Serving the image failed", e)
                    runCatching { write.closeWithError(e.message ?: "Image read failed") }
                }
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "Out of memory while unpacking the image", e)
                runCatching { write.closeWithError("Not enough memory to unpack this image on the phone") }
            } catch (e: Throwable) {
                Log.w(TAG, "Serving the image failed", e)
                runCatching { write.closeWithError(e.message ?: e.javaClass.simpleName) }
            } finally {
                synchronized(lock) { if (running === job) running = null }
            }
        }, "R36 image stream")
        job.thread!!.start()
        return read
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
