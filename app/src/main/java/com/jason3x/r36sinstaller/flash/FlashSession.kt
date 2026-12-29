package com.jason3x.r36sinstaller.flash

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.StatFs
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.net.Uri
import com.jason3x.r36sinstaller.Phase
import com.jason3x.r36sinstaller.Source
import com.jason3x.r36sinstaller.data.Downloader
import com.jason3x.r36sinstaller.data.GitHub
import com.jason3x.r36sinstaller.data.ImageReader
import com.jason3x.r36sinstaller.data.ImageFormat
import com.jason3x.r36sinstaller.data.OsTarget
import eu.depau.etchdroid.R
import io.github.jason3x.zyperflasher.UpdateRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

enum class FlashStatus { IDLE, RUNNING, READY, FAILED }

/**
 * Gets the image ready for EtchDroid's writer: download and checksum, then measure the image.
 * The image is never unpacked on the phone: [ImageProvider] decompresses it on the fly each time
 * EtchDroid reads it. EtchDroid then picks the USB drive, writes, verifies and handles
 * unplug/replug; its last screen brings the user back here.
 */
object FlashSession {
    private const val TAG = "R36SInstaller"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var status by mutableStateOf(FlashStatus.IDLE); private set
    var phase by mutableStateOf(Phase.DOWNLOAD); private set
    var done by mutableStateOf(0L); private set
    var total by mutableStateOf(-1L); private set
    var error by mutableStateOf<String?>(null); private set
    var imageName by mutableStateOf(""); private set
    /** The image ready for EtchDroid (kept until the card is written, to try again). */
    var ready by mutableStateOf<ImageProvider.Served?>(null); private set
    /** A local raw .img is handed to EtchDroid as it is, without the provider. */
    private var readyUri: Uri? = null
    /** Set when the image has just been prepared: the screen opens EtchDroid once. */
    var autoLaunch by mutableStateOf(false)
    private var job: Job? = null

    val busy get() = status == FlashStatus.RUNNING

    /** Used by the screenshot test only: shows a given progress without running anything. */
    internal fun previewProgress(p: Phase, d: Long, t: Long, name: String) { phase = p; done = d; total = t; imageName = name }

    fun downloadsDir(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "images")
    /** Images unpacked by older versions; only cleaned now. */
    fun preparedDir(ctx: Context) = File(ctx.cacheDir, "r36/images")

    /** Read the card back after writing (slower, safer). Kept between sessions. */
    var verify by mutableStateOf(true); private set
    fun setVerify(ctx: Context, on: Boolean) {
        verify = on
        prefs(ctx.applicationContext).edit().putBoolean("verify_after_write", on).apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("r36", Context.MODE_PRIVATE)

    /** The system being written, so the app knows where to go when EtchDroid hands back. */
    fun flashedOs(ctx: Context): OsTarget? = prefs(ctx).getString("flash_os", null)?.let { OsTarget.byId(it) }

    /**
     * The outcome of the last write is taken into account once, whichever comes first: EtchDroid's
     * last screen sending the user back, or the writer's own "finished" broadcast (which still
     * arrives if that screen was closed, for example by the card reconnecting).
     */
    fun takeResult(ctx: Context): Boolean {
        val p = prefs(ctx.applicationContext)
        if (p.getBoolean("result_taken", false)) return false
        p.edit().putBoolean("result_taken", true).apply()
        return true
    }

    /** Restores the prepared image after the process was restarted. */
    fun restore(ctx: Context) {
        verify = prefs(ctx).getBoolean("verify_after_write", true)
        if (ready == null && !busy) ready = ImageProvider.served(ctx)?.takeIf { s -> s.parts.all { it.isFile } }
        if (ready == null && !busy) ImageProvider.clear(ctx)
    }

    fun start(context: Context, src: Source, os: OsTarget?) {
        if (busy) return
        val ctx = context.applicationContext
        prefs(ctx).edit().apply { if (os != null) putString("flash_os", os.id) else remove("flash_os") }.apply()
        status = FlashStatus.RUNNING; error = null; ready = null; readyUri = null; autoLaunch = false
        phase = Phase.DOWNLOAD; done = 0; total = -1; imageName = src.name
        ImageProvider.clear(ctx)
        job = scope.launch {
            try {
                val local = src as? Source.Local
                if (local != null && ImageFormat.of(local.name) == ImageFormat.RAW) {
                    // A plain .img picked on the phone: EtchDroid reads it directly
                    readyUri = local.uri
                    ready = ImageProvider.Served(emptyList(), local.name, local.name, local.size)
                } else {
                    val (files, name) = withContext(Dispatchers.IO) { fetch(ctx, src) }
                    phase = Phase.PREPARE; done = 0; total = -1
                    val size = withContext(Dispatchers.IO) { ImageReader.sizeOf(files, name) { n, t -> done = n; total = t } }
                    if (size <= 0) throw IOException(ctx.getString(R.string.r36_image_empty))
                    val base = name.replace(Regex("""(\.(xz|gz|zip|7z|\d{3}))+$""", RegexOption.IGNORE_CASE), "")
                    val served = ImageProvider.Served(files, name, if (base.endsWith(".img", true)) base else "$base.img", size)
                    readyUri = ImageProvider.serve(ctx, served)
                    ready = served
                }
                autoLaunch = true
                status = FlashStatus.READY
            } catch (e: CancellationException) {
                error = ctx.getString(R.string.r36_cancelled)
                status = FlashStatus.FAILED
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "Preparing the image failed", e)
                error = "Out of memory"
                status = FlashStatus.FAILED
            } catch (e: Exception) {
                Log.e(TAG, "Preparing the image failed", e)
                error = e.message ?: e.toString()
                status = FlashStatus.FAILED
            }
        }
    }

    /**
     * Opens EtchDroid's writer on the prepared image, as ZyperFlasher's "Flash" button does
     * (ACTION_VIEW on a FileProvider URI, same task, so its last screen comes back here).
     * Returns an error message, or null when EtchDroid was started.
     */
    fun launchWriter(activity: Activity): String? {
        autoLaunch = false
        prefs(activity.applicationContext).edit().putBoolean("result_taken", false).apply()
        restore(activity)
        val uri = readyUri ?: ready?.takeIf { it.parts.isNotEmpty() }?.let { ImageProvider.served(activity)?.let { s -> ImageProvider.serve(activity, s) } }
            ?: return activity.getString(R.string.r36_image_missing)
        return try {
            io.github.jason3x.zyperflasher.ZyperOptions.verifyAfterWrite = verify
            UpdateRegistry.clear() // a full write, never ZyperFlasher's "update card" mode
            val intent = Intent(Intent.ACTION_VIEW)
                .setClass(activity, eu.depau.etchdroid.ui.MainActivity::class.java)
                .setData(uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            activity.startActivity(intent)
            if (status == FlashStatus.READY) status = FlashStatus.IDLE
            null
        } catch (e: Exception) {
            Log.e(TAG, "Could not open EtchDroid", e)
            activity.getString(R.string.r36_etchdroid_failed, e.message ?: e.javaClass.simpleName)
        }
    }

    /** The card is written: the prepared image is no longer needed. */
    fun clearReady(ctx: Context) { ready = null; readyUri = null; autoLaunch = false; ImageProvider.clear(ctx) }

    fun cancel() { job?.cancel() }

    /** The screen took the result into account. */
    fun acknowledge() { if (!busy) { status = FlashStatus.IDLE; error = null } }

    /** Downloads (or copies, for a picked archive) the files holding the image; returns them and the name to read them by. */
    private suspend fun fetch(ctx: Context, src: Source): Pair<List<File>, String> = when (src) {
        is Source.Release -> {
            val choice = src.choice
            phase = Phase.DOWNLOAD
            val dir = downloadsDir(ctx).apply { mkdirs() }
            // Only the download needs room now: the image is never unpacked on the phone
            val missing = choice.parts.sumOf { a -> (a.size - File(dir, a.name).let { if (it.isFile) it.length() else 0L }).coerceAtLeast(0) }
            val free = StatFs(dir.path).availableBytes
            if (missing + (200L shl 20) > free) throw IOException(ctx.getString(R.string.r36_no_space_download, missing / 1_000_000, free / 1_000_000))
            val files = Downloader.download(choice, dir) { n, t -> done = n; total = t }
            choice.checksumSource?.let { cs ->
                val want = runCatching { GitHub.expectedSha256(cs) }.getOrNull()
                if (want != null && files.size == 1) {
                    phase = Phase.CHECKSUM
                    val got = Downloader.sha256(files.single()) { n, t -> done = n; total = t }
                    if (got != want) {
                        files.forEach { it.delete() }
                        throw IllegalStateException(ctx.getString(R.string.r36_checksum_mismatch))
                    }
                }
            }
            files to choice.displayName
        }
        is Source.Local -> {
            phase = Phase.PREPARE
            val dir = File(ctx.cacheDir, "picked").apply { deleteRecursively(); mkdirs() }
            val out = File(dir, src.name)
            if (src.size > 0 && src.size + (200L shl 20) > StatFs(dir.path).availableBytes)
                throw IOException(ctx.getString(R.string.r36_no_space_download, src.size / 1_000_000, StatFs(dir.path).availableBytes / 1_000_000))
            ctx.contentResolver.openInputStream(src.uri)!!.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(1 shl 20); var n: Int; var c = 0L
                    while (input.read(buf).also { n = it } >= 0) {
                        coroutineContext.ensureActive()
                        o.write(buf, 0, n); c += n; done = c; total = src.size
                    }
                }
            }
            listOf(out) to src.name
        }
    }
}
