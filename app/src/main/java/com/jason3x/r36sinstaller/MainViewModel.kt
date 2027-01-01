package com.jason3x.r36sinstaller

import android.util.Log

import eu.depau.etchdroid.R

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jason3x.r36sinstaller.data.Downloader
import com.jason3x.r36sinstaller.data.GitHub
import com.jason3x.r36sinstaller.data.ImageChoice
import com.jason3x.r36sinstaller.data.ImageFormat
import com.jason3x.r36sinstaller.data.ImageReader
import com.jason3x.r36sinstaller.data.OpenedImage
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.dtb.CloneCatalog
import com.jason3x.r36sinstaller.dtb.CloneCatalogParser
import com.jason3x.r36sinstaller.dtb.CloneConsole
import com.jason3x.r36sinstaller.dtb.CloneFlow
import com.jason3x.r36sinstaller.dtb.DarkosenFlow
import com.jason3x.r36sinstaller.dtb.DarkosenModel
import com.jason3x.r36sinstaller.dtb.ZenithFlow
import com.jason3x.r36sinstaller.dtb.ZenithModel
import com.jason3x.r36sinstaller.dtb.MuosFlow
import com.jason3x.r36sinstaller.dtb.MuosModel
import com.jason3x.r36sinstaller.dtb.OsDetector
import com.jason3x.r36sinstaller.dtb.Overclock
import com.jason3x.r36sinstaller.dtb.RocknixFlow
import com.jason3x.r36sinstaller.dtb.ZyperBoard
import com.jason3x.r36sinstaller.dtb.ZyperFlow
import com.jason3x.r36sinstaller.usb.RawDisk
import com.jason3x.r36sinstaller.usb.UsbCard
import com.jason3x.r36sinstaller.usb.UsbReader
import androidx.compose.runtime.snapshotFlow
import com.jason3x.r36sinstaller.flash.FlashSession
import com.jason3x.r36sinstaller.flash.FlashStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.jason3x.r36sinstaller.mips.Arcadia
import com.jason3x.r36sinstaller.mips.ArcadiaFile
import com.jason3x.r36sinstaller.mips.Mips
import com.jason3x.r36sinstaller.mips.MipsDevice

enum class Tab { INSTALL, DTB, HELP, ABOUT }
enum class MipsStep { PICK, RESTORE, COPY, DONE }
enum class ArcadiaStep { MODE, BOARD, RUN, DONE }
enum class ArcadiaMode { IN_PLACE, NEW_CARD, UPDATE, RESTORE, LOGS, GAMES, COVERS, CHECK }
enum class InstallStep { OS, IMAGE, CARD, WORKING, DONE }
enum class Phase { DOWNLOAD, CHECKSUM, PREPARE, WRITE, VERIFY }

/** Where the image comes from: a release, or a file picked on the phone. */
sealed class Source {
    data class Release(val choice: ImageChoice) : Source()
    data class Local(val uri: Uri, val fileName: String, val size: Long) : Source()
    val name get() = when (this) { is Release -> choice.displayName; is Local -> fileName }
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    var tab by mutableStateOf(Tab.INSTALL)
    var step by mutableStateOf(InstallStep.OS)
    var os by mutableStateOf<OsTarget?>(null)

    // Releases
    var loadingImages by mutableStateOf(false)
    var imagesError by mutableStateOf<String?>(null)
    val images = mutableStateListOf<ImageChoice>()
    var source by mutableStateOf<Source?>(null)

    // Card readers
    val readers = mutableStateListOf<UsbReader>()
    var reader by mutableStateOf<UsbReader?>(null)
    var cardSize by mutableStateOf<Long?>(null)
    var verify by mutableStateOf(true)

    // Work in progress: it lives in FlashSession so it survives the screen
    val phase get() = FlashSession.phase
    val done get() = FlashSession.done
    val total get() = FlashSession.total
    val busy get() = FlashSession.busy
    var error by mutableStateOf<String?>(null)
    /** The last write failed (shows the failure icon on the card step). */
    var flashFailed by mutableStateOf(false)

    // DTB tab
    var dtbBusy by mutableStateOf(false)
    var dtbError by mutableStateOf<String?>(null)
    var dtbMessage by mutableStateOf<String?>(null)
    var cardOs by mutableStateOf<OsTarget?>(null)
    var cardOpen by mutableStateOf(false)
    val dtbLog = mutableStateListOf<String>()
    private var disk: RawDisk? = null
    private var fs: BootFs? = null

    var catalog by mutableStateOf(CloneCatalog(emptyList(), emptyList()))
    val cloneConsoles = mutableStateListOf<CloneConsole>()
    val cloneKernels = mutableStateListOf<String>()
    val cloneBatteries = mutableStateListOf<String>()
    val darkosenModels = mutableStateListOf<DarkosenModel>()
    /** Zenith: the consoles of its list whose device tree the card holds (plus unknown .dtb files), and the DTB in use. */
    val zenithModels = mutableStateListOf<ZenithModel>()
    var zenithCurrent by mutableStateOf<String?>(null)
    /** muOS: the models of the card's models.txt, and the one chosen (model.txt). */
    val muosModels = mutableStateListOf<MuosModel>()
    var muosCurrent by mutableStateOf<String?>(null)
    private var zenithCatalog = emptyList<ZenithModel>()
    val andrProfiles = mutableStateListOf<com.jason3x.r36sinstaller.dtb.AndrProfile>()
    var andrCurrent by mutableStateOf<String?>(null)
    var andrHotfixes by mutableStateOf<com.jason3x.r36sinstaller.dtb.HotfixOffer?>(null)
    val andrHotfixPicked = mutableStateListOf<String>()
    var andrKernel by mutableStateOf<com.jason3x.r36sinstaller.dtb.KernelRelease?>(null)
    var andrKernelState by mutableStateOf<com.jason3x.r36sinstaller.dtb.KernelState?>(null)
    var andrKernelChecked by mutableStateOf(false)
    var zyperCurrent by mutableStateOf<String?>(null)
    /** Console named by the ZyperOS partition (R36SBOOT → R36S, BRICKBOOT → TrimUI Brick...). */
    var zyperConsole by mutableStateOf<String?>(null)
    /** Boards from ZyperOS Installer (online when possible), plus one "by panel" entry per overlay on the card. */
    var zyperBoards by mutableStateOf(ZyperFlow.BOARDS.filter { it.group != "panel" })
    var zyperPanels by mutableStateOf(ZyperFlow.BOARDS.filter { it.group == "panel" })
    /** Clone boards the card holds an overlay for (overlays/clone-ID.dtbo). */
    var zyperCloneIds by mutableStateOf<List<String>>(emptyList())
    val rocknixDevices = mutableStateListOf<String>()
    var rocknixCurrent by mutableStateOf<String?>(null)
    /** ROCKNIX's own screen overlays (online), null until asked for. */
    var rocknixPanels by mutableStateOf<List<GitHub.PanelOverlay>?>(null)
    var rocknixPanelsLoading by mutableStateOf(false)

    init {
        FlashSession.restore(ctx)
        // The writer says "finished" even if its screen was closed meanwhile (the card
        // disconnecting and reconnecting after the write can do that): go on to the DTB all the same
        androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(ctx).registerReceiver(
            object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                    viewModelScope.launch {
                        delay(3000) // the success screen normally hands over first
                        onWriterResult(true)
                    }
                }
            },
            android.content.IntentFilter(eu.depau.etchdroid.Intents.FINISHED),
        )
        catalog = runCatching {
            CloneCatalogParser.parse(ctx.assets.open("clone_consoles.go").bufferedReader().readText())
        }.getOrDefault(catalog)
        zenithCatalog = runCatching { ZenithFlow.parseCatalog(ctx.assets.open("zenith_catalog.json").bufferedReader().readText()) }.getOrDefault(emptyList())
        viewModelScope.launch(Dispatchers.IO) {
            // The console list follows lcdyk's repository when the phone is online
            runCatching {
                val text = GitHub.get(CLONE_CONFIG_URL, "text/plain")
                val parsed = CloneCatalogParser.parse(text)
                if (parsed.consoles.size >= 10) withContext(Dispatchers.Main) { catalog = parsed }
            }
            // Same for ZyperOS: its installer's board list is the reference
            runCatching {
                ZyperFlow.parseBoards(GitHub.get(ZYPER_BOARDS_URL, "text/plain"))
            }.getOrNull()?.let { b -> withContext(Dispatchers.Main) { zyperBoards = b } }
        }
        refreshReaders()
        // Leftovers from an interrupted session, older than 12 h
        if (!FlashSession.busy) viewModelScope.launch(Dispatchers.IO) { runCatching { purgeCache(12L * 3600 * 1000) } }
        // Follows the preparation of the image, including one started before the screen was rebuilt
        viewModelScope.launch {
            snapshotFlow { FlashSession.status }.collect { st ->
                when (st) {
                    FlashStatus.RUNNING -> step = InstallStep.WORKING
                    // MainActivity hands the image to EtchDroid; if the user backs out of it, this is where they land
                    FlashStatus.READY -> step = InstallStep.CARD
                    FlashStatus.FAILED -> { flashFailed = true; step = InstallStep.CARD; error = FlashSession.error; FlashSession.acknowledge() }
                    FlashStatus.IDLE -> Unit
                }
            }
        }
    }

    /** Hands the prepared image to EtchDroid; shows why if it can't. */
    fun openWriter(activity: android.app.Activity) {
        FlashSession.launchWriter(activity)?.let { error = it; flashFailed = false }
    }

    /** EtchDroid's last screen brought the user back: [success] = the card was written (and verified). */
    fun onWriterResult(success: Boolean) {
        if (!FlashSession.takeResult(ctx)) return
        if (mipsRestoring) {
            mipsRestoring = false
            tab = Tab.INSTALL; mipsOpen = true
            if (!success) { mipsError = ctx.getString(R.string.r36_write_not_finished); return }
            mipsError = null; mipsStep = MipsStep.COPY
            FlashSession.clearReady(ctx)
            viewModelScope.launch(Dispatchers.IO) { runCatching { purgeCache(0L) } }
            viewModelScope.launch { delay(2500); refreshReaders() }
            return
        }
        val flashed = FlashSession.flashedOs(ctx) ?: os
        os = flashed
        if (!success) {
            tab = Tab.INSTALL
            flashFailed = true
            error = ctx.getString(R.string.r36_write_not_finished)
            step = if (source != null) InstallStep.CARD else InstallStep.OS
            return
        }
        error = null; flashFailed = false
        step = InstallStep.DONE
        tab = Tab.INSTALL
        // The image is on the card now: free the phone's storage, as ZyperFlasher does
        FlashSession.clearReady(ctx)
        viewModelScope.launch(Dispatchers.IO) { runCatching { purgeCache(0L) } }
        // Straight on to the DTB / panel, except ROCKNIX which finds its device by itself
        if (flashed != null && flashed != OsTarget.ROCKNIX) viewModelScope.launch {
            delay(2500) // let EtchDroid release the reader, and Android finish scanning the new card
            refreshReaders()
            configureDtbNow()
        }
    }

    // ---------------------------------------------------------------- install

    fun pickOs(target: OsTarget) {
        os = target
        source = null
        step = InstallStep.IMAGE
        loadImages()
    }

    /** ZyperOS: also offer pre-releases (otherwise only the stable version). Kept between sessions. */
    var showPrereleases by mutableStateOf(ctx.getSharedPreferences("r36", android.content.Context.MODE_PRIVATE).getBoolean("show_prereleases", false))
        private set

    /** Zenith: also offer its beta versions (the ones GitHub flags as pre-releases). Its own switch, kept between sessions. */
    var showBeta by mutableStateOf(ctx.getSharedPreferences("r36", android.content.Context.MODE_PRIVATE).getBoolean("show_beta", false))
        private set

    /** Whether the switch of [target] (pre-releases, or beta versions for Zenith) is on. */
    fun prereleasesOn(target: OsTarget?) = target != null && target.includePrereleases && (if (target.betaLabel) showBeta else showPrereleases)

    fun togglePrereleases(on: Boolean) {
        val prefs = ctx.getSharedPreferences("r36", android.content.Context.MODE_PRIVATE).edit()
        if (os?.betaLabel == true) { showBeta = on; prefs.putBoolean("show_beta", on) } else { showPrereleases = on; prefs.putBoolean("show_prereleases", on) }
        prefs.apply()
        loadImages()
    }

    fun loadImages() {
        val target = os ?: return
        loadingImages = true
        imagesError = null
        images.clear()
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { GitHub.images(target, withPrereleases = prereleasesOn(target)) }
                images.addAll(list)
                if (list.isEmpty()) imagesError = ctx.getString(if (target.includePrereleases && !prereleasesOn(target)) (if (target.betaLabel) R.string.r36_no_stable_beta else R.string.r36_no_stable_image) else R.string.r36_no_image_found)
            } catch (e: GitHub.RateLimited) {
                imagesError = ctx.getString(R.string.r36_github_rate_limited)
            } catch (e: Exception) {
                imagesError = ctx.getString(R.string.r36_github_unreachable, e.message ?: "")
            } finally {
                loadingImages = false
            }
        }
    }

    fun pickImage(choice: ImageChoice) { source = Source.Release(choice); step = InstallStep.CARD; refreshReaders() }

    fun pickLocal(uri: Uri) {
        var name = "image.img"
        var size = -1L
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        if (ImageFormat.of(name) == null) {
            imagesError = ctx.getString(R.string.r36_unknown_format, name)
            return
        }
        source = Source.Local(uri, name, size)
        step = InstallStep.CARD
        refreshReaders()
    }

    fun refreshReaders() {
        val list = UsbCard.readers(ctx)
        readers.clear(); readers.addAll(list)
        if (reader == null || list.none { it.device.deviceId == reader?.device?.deviceId }) {
            reader = list.firstOrNull(); cardSize = null
        }
    }

    fun selectReader(r: UsbReader) { reader = r; cardSize = null; flashFailed = false; error = null }

    fun checkCard() {
        val r = reader ?: return
        closeCard()
        viewModelScope.launch {
            error = null
            try {
                if (!UsbCard.requestPermission(ctx, r)) { error = ctx.getString(R.string.r36_usb_denied); return@launch }
                cardSize = withContext(Dispatchers.IO) { UsbCard.open(ctx, r).use { it.sizeBytes } }
            } catch (e: Exception) {
                error = e.message
            }
        }
    }

    fun back() {
        when (step) {
            InstallStep.IMAGE -> step = InstallStep.OS
            InstallStep.CARD -> step = InstallStep.IMAGE
            InstallStep.DONE -> { step = InstallStep.OS; source = null }
            else -> Unit
        }
    }

    private fun downloadsDir() = FlashSession.downloadsDir(ctx)

    fun downloadedBytes() = downloadsDir().listFiles()?.sumOf { it.length() } ?: 0L

    /**
     * Deletes downloaded images and the copy of a picked file. [olderThanMs] = 0: everything;
     * otherwise only what is older, so a download in progress or a fresh one is never touched.
     */
    private fun purgeCache(olderThanMs: Long) {
        if (olderThanMs > 0 && FlashSession.busy) return
        val limit = System.currentTimeMillis() - olderThanMs
        listOf(downloadsDir(), File(ctx.cacheDir, "picked"), FlashSession.preparedDir(ctx)).forEach { dir ->
            dir.walkBottomUp().forEach { f ->
                if (f == dir) return@forEach
                if (f.isFile && (olderThanMs == 0L || f.lastModified() < limit)) f.delete()
                else if (f.isDirectory && f.listFiles().isNullOrEmpty()) f.delete()
            }
        }
        // An image left ready to write whose files were just removed: forget it
        FlashSession.ready?.let { r -> if (!r.parts.all { it.isFile }) viewModelScope.launch(Dispatchers.Main) { FlashSession.clearReady(ctx) } }
    }

    fun clearDownloads() { purgeCache(0L) }

    fun start() {
        val src = source ?: return
        val target = os ?: return
        error = null
        flashFailed = false
        // One USB connection at a time: the DTB tab must let go of the reader before EtchDroid writes
        closeCard()
        step = InstallStep.WORKING
        FlashSession.start(ctx, src, target)
    }

    fun cancel() = FlashSession.cancel()

    fun configureDtbNow() {
        tab = Tab.DTB
        openCard()
    }

    // ---------------------------------------------------------------- DTB

    fun openCard() {
        if (busy) return // the card is being written
        val r = reader ?: run { refreshReaders(); reader } ?: run { dtbError = ctx.getString(R.string.r36_no_reader); return }
        closeCard()
        dtbError = null; dtbMessage = null; dtbLog.clear()
        dtbBusy = true
        viewModelScope.launch {
            try {
                if (!UsbCard.requestPermission(ctx, r)) throw IllegalStateException(ctx.getString(R.string.r36_usb_denied))
                withContext(Dispatchers.IO) {
                    // Just after a write the reader can still answer badly for a moment (Android
                    // scans the new partitions too): reconnect and try again before giving up
                    var attempt = 0
                    while (true) {
                        var d: com.jason3x.r36sinstaller.usb.RawDisk? = null
                        try {
                            d = UsbCard.open(ctx, r)
                            fs = BootFs.open(d)
                            disk = d
                            break
                        } catch (e: Exception) {
                            runCatching { d?.close() }
                            if (++attempt >= 4) throw e
                            Log.w("R36SInstaller", "Opening the card failed, retrying", e)
                            delay(1500L * attempt)
                        }
                    }
                }
                cardOpen = true
                var detected = withContext(Dispatchers.IO) { OsDetector.detect(fs!!) }
                // ArkOS4Clone and dArkOS4Clone cards look alike (both have clone.sh): trust what was just flashed
                val clones = setOf(OsTarget.ARKOS4CLONE, OsTarget.DARKOS4CLONE)
                FlashSession.flashedOs(ctx)?.takeIf { it in clones && detected in clones }?.let { detected = it }
                zyperConsole = withContext(Dispatchers.IO) { OsDetector.zyperConsole(fs!!) }
                chooseCardOs(detected)
            } catch (e: Exception) {
                closeCard()
                dtbError = e.message ?: e.toString()
            } finally {
                dtbBusy = false
            }
        }
    }

    fun chooseCardOs(target: OsTarget?) {
        cardOs = target
        val f = fs ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    when (target) {
                        OsTarget.ARKOS4CLONE, OsTarget.DARKOS4CLONE -> {
                            val c = CloneFlow.consolesOnCard(f, catalog); val k = CloneFlow.kernels(f); val b = CloneFlow.batteries(f)
                            withContext(Dispatchers.Main) {
                                cloneConsoles.clear(); cloneConsoles.addAll(c)
                                cloneKernels.clear(); cloneKernels.addAll(k)
                                cloneBatteries.clear(); cloneBatteries.addAll(b)
                            }
                        }
                        OsTarget.DARKOSEN -> DarkosenFlow.models(f).let { m -> withContext(Dispatchers.Main) { darkosenModels.clear(); darkosenModels.addAll(m) } }
                        OsTarget.ZYPEROS -> {
                            val p = if (f.isFile(ZyperFlow.BOOT_TXT)) ZyperFlow.currentIn(f.readText(ZyperFlow.BOOT_TXT)) else null
                            val panels = ZyperFlow.panelsOnCard(f)
                            val clones = ZyperFlow.cloneIdsOnCard(f)
                            withContext(Dispatchers.Main) {
                                zyperCurrent = p
                                zyperCloneIds = clones
                                if (panels.isNotEmpty()) zyperPanels = panels
                            }
                        }
                        OsTarget.ANDR36OID -> {
                            val l = com.jason3x.r36sinstaller.dtb.AndrFlow.profiles(f); val cur = com.jason3x.r36sinstaller.dtb.AndrFlow.current(f)
                            withContext(Dispatchers.Main) { andrProfiles.clear(); andrProfiles.addAll(l); andrCurrent = cur }
                        }
                        OsTarget.PAPERPLANE, OsTarget.X7GAME -> Unit
                        OsTarget.MUOS -> {
                            val m = MuosFlow.modelsOnCard(f); val cur = MuosFlow.current(f)
                            withContext(Dispatchers.Main) { muosModels.clear(); muosModels.addAll(m); muosCurrent = cur }
                        }
                        OsTarget.ZENITH -> {
                            val m = ZenithFlow.modelsOnCard(f, zenithCatalog); val cur = ZenithFlow.currentDtb(f)
                            withContext(Dispatchers.Main) { zenithModels.clear(); zenithModels.addAll(m); zenithCurrent = cur }
                        }
                        OsTarget.ROCKNIX -> {
                            val d = RocknixFlow.devices(f); val cur = RocknixFlow.current(f)
                            withContext(Dispatchers.Main) { rocknixDevices.clear(); rocknixDevices.addAll(d); rocknixCurrent = cur }
                        }
                        null -> Unit
                    }
                }.onFailure { withContext(Dispatchers.Main) { dtbError = it.message } }
            }
        }
    }

    /** Opens the card again on a fresh USB connection (the old one is dropped without flushing what a failed write left half done). */
    private suspend fun reopenCard(r: UsbReader) = withContext(Dispatchers.IO) {
        runCatching { disk?.close() }
        var attempt = 0
        while (true) {
            var d: com.jason3x.r36sinstaller.usb.RawDisk? = null
            try {
                d = UsbCard.open(ctx, r)
                fs = BootFs.open(d)
                disk = d
                break
            } catch (e: Exception) {
                runCatching { d?.close() }
                if (++attempt >= 4) throw e
                delay(1500L * attempt)
            }
        }
    }

    private fun isUsbFailure(e: Exception) =
        e is java.io.IOException || e.cause is java.io.IOException || e.message?.contains("MAX_RECOVERY_ATTEMPTS") == true

    private fun runDtb(action: (BootFs) -> Unit) {
        if (fs == null) return
        dtbBusy = true; dtbError = null; dtbMessage = null; dtbLog.clear()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    // The reader can lose the link in the middle of a long copy (the phone resets it, Android
                    // grabs it back). The operations can be repeated safely, so reconnect and start again.
                    var attempt = 0
                    while (true) {
                        try {
                            val f = fs!!
                            action(f); f.flush()
                            break
                        } catch (e: Exception) {
                            val r = reader
                            if (!isUsbFailure(e) || r == null || ++attempt > 3) throw e
                            Log.w("R36SInstaller", "USB failure, reconnecting", e)
                            log("USB: reconnecting ($attempt/3)")
                            delay(1500L * attempt)
                            reopenCard(r)
                        }
                    }
                }
                dtbMessage = ctx.getString(R.string.r36_dtb_done)
                chooseCardOs(cardOs)
            } catch (e: Exception) {
                dtbError = if (isUsbFailure(e)) ctx.getString(R.string.r36_usb_lost) + "\n\n" + (e.message ?: e.toString()) else e.message ?: e.toString()
            } finally {
                dtbBusy = false
            }
        }
    }

    private fun log(s: String) { viewModelScope.launch { dtbLog.add(s) } }

    /** What is about to be written to the card, waiting for the user's OK. */
    data class DtbConfirm(val lines: List<Pair<String, String>>, val note: String?, val action: () -> Unit)
    var dtbConfirm by mutableStateOf<DtbConfirm?>(null)

    private fun ask(vararg lines: Pair<Int, String>, note: String? = null, action: () -> Unit) {
        val sys = cardOs?.displayName ?: "?"
        dtbConfirm = DtbConfirm(listOf(ctx.getString(R.string.r36_confirm_system) to sys) + lines.map { ctx.getString(it.first) to it.second }, note, action)
    }

    fun confirmDtb() { val c = dtbConfirm ?: return; dtbConfirm = null; c.action() }
    fun dismissDtb() { dtbConfirm = null }

    fun applyClone(c: CloneConsole, label: String, kernel: String, battery: String, oc: Overclock?) {
        val lines = mutableListOf(R.string.r36_console to label, R.string.r36_kernel to kernel)
        if (kernel == CloneFlow.K44) lines += R.string.r36_battery_driver to (if (battery == CloneFlow.BATTERY_ORIGINAL) "Original" else "ArkOS4Clone fix")
        lines += R.string.r36_overclock to (oc?.let {
            "CPU ${it.cpuMax} / boot ${it.cpuBoot} · GPU ${it.gpu} · DDR ${it.ddr} MHz" + if (it.voltage) " · +V" else ""
        } ?: ctx.getString(R.string.r36_confirm_off))
        ask(*lines.toTypedArray()) { runDtb { CloneFlow.apply(it, c, kernel, battery, oc, ::log) } }
    }

    fun applyDarkosen(m: DarkosenModel) =
        ask(R.string.r36_confirm_variant to m.variant, R.string.r36_confirm_board to m.name) { runDtb { DarkosenFlow.apply(it, m, ::log) } }

    fun applyZenith(m: ZenithModel) =
        ask(R.string.r36_confirm_variant to m.familyName.ifEmpty { ctx.getString(R.string.r36_zenith_on_card) }, R.string.r36_confirm_board to m.name, R.string.r36_zenith_dtb_file to m.dtb,
            note = ctx.getString(R.string.r36_confirm_note_zenith)) {
            runDtb { ZenithFlow.apply(it, m.dtb, ::log) }
            zenithCurrent = m.dtb
        }

    fun applyMuos(m: MuosModel) =
        ask(R.string.r36_confirm_board to m.name, R.string.r36_muos_model_id to m.id, note = ctx.getString(R.string.r36_confirm_note_muos)) {
            runDtb { MuosFlow.apply(it, m, ::log) }
            muosCurrent = m.id
        }

    fun applyAndr(p: com.jason3x.r36sinstaller.dtb.AndrProfile) =
        ask(R.string.r36_confirm_variant to p.console, R.string.r36_confirm_board to p.name) {
            runDtb { com.jason3x.r36sinstaller.dtb.AndrFlow.apply(it, p, ::log) }
            andrCurrent = p.id
        }

    // ---- AndR36oid extras: hotfixes and kernel updates (BOOT only, checked against the card's build)

    private fun andrError(e: Exception) = when (e.message) {
        "NO_BUILD" -> ctx.getString(R.string.r36_andr_no_build)
        "BUILD_CHANGED" -> ctx.getString(R.string.r36_andr_build_changed)
        else -> e.message ?: e.toString()
    }

    private fun andrTask(work: suspend (BootFs) -> Unit) {
        val f = fs ?: return
        dtbBusy = true; dtbError = null; dtbMessage = null; dtbLog.clear()
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { work(f) } }
            catch (e: Exception) { dtbError = andrError(e) }
            finally { dtbBusy = false }
        }
    }

    private fun progressTo(label: String): (Long, Long) -> Unit {
        var last = -1
        return { n, total ->
            val pct = if (total > 0) (n * 100 / total).toInt() else 0
            if (pct != last) { last = pct; viewModelScope.launch { dtbMessage = "$label $pct %" } }
        }
    }

    fun checkAndrHotfixes() = andrTask { f ->
        val offer = com.jason3x.r36sinstaller.dtb.AndrHotfix.fetch(f)
        withContext(Dispatchers.Main) {
            andrHotfixes = offer
            andrHotfixPicked.clear(); andrHotfixPicked.addAll(offer.hotfixes.filter { it.bugfix }.map { it.file })
            dtbMessage = if (offer.hotfixes.isEmpty()) ctx.getString(R.string.r36_andr_no_hotfix) else null
        }
    }

    fun applyAndrHotfixes() {
        val offer = andrHotfixes ?: return
        val chosen = offer.hotfixes.filter { it.file in andrHotfixPicked }
        if (chosen.isEmpty()) return
        ask(R.string.r36_andr_hotfixes to chosen.joinToString(", ") { it.title }) {
            andrTask { f ->
                for (h in chosen) {
                    com.jason3x.r36sinstaller.dtb.AndrHotfix.apply(f, offer, h, ctx.cacheDir, progressTo(h.title))
                    withContext(Dispatchers.Main) { dtbLog.add("hotfix/${h.file}") }
                }
                withContext(Dispatchers.Main) { dtbMessage = ctx.getString(R.string.r36_andr_hotfix_done); andrHotfixes = null }
            }
        }
    }

    fun checkAndrKernel() = andrTask { f ->
        val (st, k) = com.jason3x.r36sinstaller.dtb.AndrKernel.fetchCheck(f)
        withContext(Dispatchers.Main) {
            andrKernelState = st; andrKernel = k; andrKernelChecked = true
            dtbMessage = if (k == null) ctx.getString(R.string.r36_andr_kernel_none) else null
        }
    }

    fun applyAndrKernel() {
        val k = andrKernel ?: return
        val st = andrKernelState ?: return
        ask(R.string.r36_andr_kernel to "${k.title} (${k.version})") {
            andrTask { f ->
                com.jason3x.r36sinstaller.dtb.AndrKernel.apply(f, k, ctx.cacheDir, st, progressTo(k.title)) { n -> viewModelScope.launch { dtbLog.add(n) } }
                withContext(Dispatchers.Main) { dtbMessage = ctx.getString(R.string.r36_andr_kernel_done, k.version); andrKernel = null }
            }
        }
    }

    fun applyZyper(b: ZyperBoard) =
        ask(
            R.string.r36_confirm_board to b.name, R.string.r36_confirm_panel to (b.clone?.let { "clone $it" } ?: b.panel ?: ctx.getString(R.string.r36_panel_default)),
            note = ctx.getString(R.string.r36_confirm_note_zyper, b.clone?.let { "clone-$it" } ?: "panel-${b.panel ?: "4"}"),
        ) { runDtb { ZyperFlow.apply(it, b) } }

    fun applyRocknix(device: String?) =
        ask(R.string.r36_confirm_device to (device ?: ctx.getString(R.string.r36_rocknix_auto))) { runDtb { RocknixFlow.apply(it, device) } }

    fun installRocknixOverlay(uri: Uri) {
        var name = uri.lastPathSegment ?: "mipi-panel.dtbo"
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
        }
        ask(R.string.r36_confirm_overlay to "$name → overlays/mipi-panel.dtbo") { writeRocknixOverlay(uri) }
    }

    /** Removes the files and folders left damaged by a write that was cut short ("cluster N is free"). */
    fun repairCard() = ask(R.string.r36_repair_card to "", note = ctx.getString(R.string.r36_confirm_repair)) {
        runDtb { fs ->
            val removed = fs.repairDamaged()
            if (removed.isEmpty()) log(ctx.getString(R.string.r36_repair_none)) else removed.forEach { log("- $it") }
        }
    }

    fun loadRocknixPanels() {
        if (rocknixPanelsLoading) return
        rocknixPanelsLoading = true; dtbError = null
        viewModelScope.launch {
            try {
                rocknixPanels = withContext(Dispatchers.IO) { GitHub.panelOverlays() }
                if (rocknixPanels.isNullOrEmpty()) dtbError = ctx.getString(R.string.r36_rocknix_panels_failed)
            } catch (e: Exception) {
                dtbError = ctx.getString(R.string.r36_rocknix_panels_failed) + "\n\n" + (e.message ?: e.toString())
            } finally { rocknixPanelsLoading = false }
        }
    }

    /** Downloads one of ROCKNIX's overlays and writes it as overlays/mipi-panel.dtbo. */
    fun installRocknixPanel(p: GitHub.PanelOverlay) =
        ask(R.string.r36_confirm_overlay to "${p.label} → overlays/mipi-panel.dtbo") {
            runDtb { fs ->
                val data = GitHub.bytes(p.url)
                // a device tree overlay starts with the FDT magic
                if (data.size < 64 || data[0] != 0xD0.toByte() || data[1] != 0x0D.toByte() || data[2] != 0xFE.toByte() || data[3] != 0xED.toByte())
                    throw IllegalStateException(ctx.getString(R.string.r36_rocknix_panel_bad))
                RocknixFlow.installPanelOverlay(fs, data)
            }
        }

    private fun writeRocknixOverlay(uri: Uri) = runDtb { fs ->
        val data = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        RocknixFlow.installPanelOverlay(fs, data)
    }

    // ---------------------------------------------------------------- MIPS (TreeFrogUI)

    /** The TreeFrogUI screen (opened from its tile in the Install tab) is showing. */
    var mipsOpen by mutableStateOf(false)
    /** The console picked on the first Install screen; null = ask. */
    var family by mutableStateOf<com.jason3x.r36sinstaller.data.ConsoleFamily?>(null)
    var mipsStep by mutableStateOf(MipsStep.PICK)
    var mipsDevices by mutableStateOf<List<MipsDevice>?>(null)
    var mipsLoading by mutableStateOf(false)
    var mipsDevice by mutableStateOf<MipsDevice?>(null)
    var mipsError by mutableStateOf<String?>(null)
    var mipsBusy by mutableStateOf(false)
    /** 0 = downloading TreeFrogUI, 1 = checking it, 2 = copying to the card. */
    var mipsPhase by mutableStateOf(0)
    var mipsDone by mutableStateOf(0L)
    var mipsTotal by mutableStateOf(-1L)
    var mipsCurrent by mutableStateOf("")
    private var mipsLocal: Source.Local? = null

    /** The write of a stock backup is running or waiting for EtchDroid (kept across a process restart). */
    var mipsRestoring: Boolean
        get() = ctx.getSharedPreferences("r36", android.content.Context.MODE_PRIVATE).getBoolean("mips_restoring", false)
        private set(v) { ctx.getSharedPreferences("r36", android.content.Context.MODE_PRIVATE).edit().putBoolean("mips_restoring", v).apply() }

    fun loadMips() {
        if (mipsLoading) return
        mipsLoading = true; mipsError = null
        viewModelScope.launch {
            try {
                mipsDevices = withContext(Dispatchers.IO) { Mips.loadDevices() }
            } catch (e: Exception) {
                mipsError = ctx.getString(R.string.r36_mips_load_failed) + "\n\n" + (e.message ?: e.toString())
            } finally { mipsLoading = false }
        }
    }

    fun pickMips(d: MipsDevice) { mipsDevice = d; mipsLocal = null; mipsError = null; mipsStep = MipsStep.RESTORE }

    fun mipsBack() {
        if (mipsBusy || FlashSession.busy) return
        mipsError = null
        if (mipsStep == MipsStep.PICK) { mipsOpen = false; return }
        mipsStep = when (mipsStep) { MipsStep.RESTORE -> MipsStep.PICK; MipsStep.COPY -> MipsStep.RESTORE; MipsStep.DONE -> MipsStep.PICK; else -> MipsStep.PICK }
    }

    fun mipsSkipRestore() { mipsError = null; mipsStep = MipsStep.COPY; refreshReaders() }

    /** A backup file picked on the phone, for a model that has none published. */
    fun mipsPickLocal(uri: Uri) {
        var name = "backup.img"
        var size = -1L
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        if (!name.lowercase().endsWith(".7z")) { mipsError = ctx.getString(R.string.r36_unknown_format, name); return }
        mipsLocal = Source.Local(uri, name, size)
        mipsError = null
        mipsStartRestore()
    }

    /**
     * Step 1: downloads the stock backup (or takes the picked one), formats the card (MBR + one FAT32 partition)
     * and copies the backup's files onto it. The backups are archives of the card's files, not disk images.
     */
    fun mipsStartRestore() {
        val d = mipsDevice ?: return
        if (mipsBusy) return
        val r = reader ?: run { refreshReaders(); reader } ?: run { mipsError = ctx.getString(R.string.r36_no_reader); return }
        val choice = d.choice()
        val local = mipsLocal
        if (choice == null && local == null) return
        closeCard()
        mipsBusy = true; mipsError = null; error = null; mipsPhase = 3; mipsDone = 0; mipsTotal = -1; mipsCurrent = ""
        viewModelScope.launch {
            val dir = File(ctx.cacheDir, "mips")
            try {
                if (!UsbCard.requestPermission(ctx, r)) throw IllegalStateException(ctx.getString(R.string.r36_usb_denied))
                val archive: File = if (local != null) {
                    mipsCurrent = local.fileName
                    withContext(Dispatchers.IO) {
                        dir.mkdirs()
                        File(dir, "backup.7z").also { f ->
                            ctx.contentResolver.openInputStream(local.uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                        }
                    }
                } else {
                    mipsCurrent = choice!!.displayName
                    val f = withContext(Dispatchers.IO) { Downloader.download(choice, dir) { n, t -> mipsDone = n; mipsTotal = t }.single() }
                    (choice.checksumSource as? com.jason3x.r36sinstaller.data.ChecksumSource.Known)?.let { k ->
                        mipsPhase = 4; mipsDone = 0
                        val got = withContext(Dispatchers.IO) { Downloader.sha256(f) { n, t -> mipsDone = n; mipsTotal = t } }
                        if (got != k.hex) { f.delete(); throw IllegalStateException(ctx.getString(R.string.r36_checksum_mismatch)) }
                    }
                    f
                }
                withContext(Dispatchers.IO) {
                    var formatted = false
                    var attempt = 0
                    while (true) {
                        var dk: com.jason3x.r36sinstaller.usb.RawDisk? = null
                        try {
                            dk = UsbCard.openForCopy(ctx, r) { n -> mipsCurrent = "USB… $n/5" }
                            if (!formatted) {
                                mipsPhase = 5; mipsDone = 0; mipsTotal = -1; mipsCurrent = ""
                                com.jason3x.r36sinstaller.mips.CardFormat.format(dk, onProgress = { n, t -> mipsDone = n; mipsTotal = t })
                                formatted = true
                            }
                            mipsPhase = 6; mipsDone = 0; mipsTotal = -1
                            val f = BootFs.open(dk)
                            fs = f; disk = dk
                            Mips.restore(f, archive, { n, t -> mipsDone = n; mipsTotal = t }, { mipsCurrent = it })
                            f.flush()
                            break
                        } catch (e: Exception) {
                            runCatching { fs?.close() }; runCatching { dk?.close() }
                            fs = null; disk = null
                            if (e is com.jason3x.r36sinstaller.usb.ReaderLost || !isUsbFailure(e) || ++attempt > 3) throw e
                            Log.w("R36SInstaller", "USB failure, reconnecting", e)
                            delay(1500L * attempt)
                        }
                    }
                }
                closeCard()
                mipsError = null; mipsStep = MipsStep.COPY; refreshReaders()
            } catch (e: Exception) {
                mipsError = if (isUsbFailure(e)) ctx.getString(R.string.r36_usb_lost) + "\n\n" + (e.message ?: e.toString()) else e.message ?: e.toString()
            } finally {
                closeCard()
                mipsBusy = false
                withContext(Dispatchers.IO) { runCatching { dir.deleteRecursively() } }
            }
        }
    }

    /** Step 2: downloads the latest TreeFrogUI and copies it, with the model's boot files, to the restored card. */
    fun mipsCopy() {
        val dev = mipsDevice ?: return
        if (mipsBusy) return
        val r = reader ?: run { refreshReaders(); reader } ?: run { mipsError = ctx.getString(R.string.r36_no_reader); return }
        closeCard()
        mipsBusy = true; mipsError = null; mipsPhase = 0; mipsDone = 0; mipsTotal = -1; mipsCurrent = ""
        viewModelScope.launch {
            val dir = File(ctx.cacheDir, "mips")
            try {
                if (!UsbCard.requestPermission(ctx, r)) throw IllegalStateException(ctx.getString(R.string.r36_usb_denied))
                val choice = withContext(Dispatchers.IO) { Mips.latestPackage() }
                mipsCurrent = choice.displayName
                val zip = withContext(Dispatchers.IO) { Downloader.download(choice, dir) { n, t -> mipsDone = n; mipsTotal = t }.single() }
                (choice.checksumSource as? com.jason3x.r36sinstaller.data.ChecksumSource.Known)?.let { k ->
                    mipsPhase = 1; mipsDone = 0
                    val got = withContext(Dispatchers.IO) { Downloader.sha256(zip) { n, t -> mipsDone = n; mipsTotal = t } }
                    if (got != k.hex) { zip.delete(); throw IllegalStateException(ctx.getString(R.string.r36_checksum_mismatch)) }
                }
                mipsPhase = 2; mipsDone = 0; mipsTotal = -1
                withContext(Dispatchers.IO) {
                    // The reader can lose the link in a long copy: the copy can be repeated, so reconnect and start again
                    var attempt = 0
                    while (true) {
                        var d: com.jason3x.r36sinstaller.usb.RawDisk? = null
                        try {
                            d = UsbCard.openForCopy(ctx, r) { n -> mipsCurrent = "USB… $n/5" }
                            val f = BootFs.open(d)
                            fs = f; disk = d
                            Mips.install(f, zip, dev.installFirst, { n, t -> mipsDone = n.toLong(); mipsTotal = t.toLong() }, { mipsCurrent = it })
                            f.flush()
                            break
                        } catch (e: Exception) {
                            runCatching { fs?.close() }; runCatching { d?.close() }
                            fs = null; disk = null
                            if (e is com.jason3x.r36sinstaller.usb.ReaderLost || !isUsbFailure(e) || ++attempt > 3) throw e
                            Log.w("R36SInstaller", "USB failure, reconnecting", e)
                            delay(1500L * attempt)
                        }
                    }
                }
                mipsStep = MipsStep.DONE
            } catch (e: Exception) {
                mipsError = if (isUsbFailure(e)) ctx.getString(R.string.r36_usb_lost) + "\n\n" + (e.message ?: e.toString()) else e.message ?: e.toString()
            } finally {
                closeCard()
                mipsBusy = false
                withContext(Dispatchers.IO) { runCatching { dir.deleteRecursively() } }
            }
        }
    }

    // ---------------------------------------------------------------- Project Arcadia (HiChip E3100)

    var arcadiaOpen by mutableStateOf(false)
    var arcadiaStep by mutableStateOf(ArcadiaStep.MODE)
    var arcadiaMode by mutableStateOf(ArcadiaMode.IN_PLACE)
    var arcadiaBusy by mutableStateOf(false)
    var arcadiaError by mutableStateOf<String?>(null)
    /** 0 = downloading, 1 = checking, 2 = formatting, 3 = copying. */
    var arcadiaPhase by mutableStateOf(0)
    var arcadiaDone by mutableStateOf(0L)
    var arcadiaTotal by mutableStateOf(-1L)
    var arcadiaCurrent by mutableStateOf("")
    /** The console's board file, read off its original card, or Arcadia's own (rescue). */
    private var arcadiaBoard: ByteArray? = null
    var arcadiaRescue by mutableStateOf(false)
    var arcadiaHaveBoard by mutableStateOf(false)
    var arcadiaOverwriteData by mutableStateOf(false)
    var arcadiaErase by mutableStateOf(false)
    /** The lines a finished tool reports (card check, logs found, games copied, covers found). */
    var arcadiaResult by mutableStateOf<List<String>>(emptyList())
    var arcadiaDeleteData by mutableStateOf(false)
    var arcadiaGameSystem by mutableStateOf(Arcadia.GAME_SYSTEMS.first())
    /** The logs read off the card, waiting for the person to pick where to save them. */
    var arcadiaLogs by mutableStateOf<ByteArray?>(null)

    fun arcadiaBack() {
        if (arcadiaBusy) return
        arcadiaError = null
        when (arcadiaStep) {
            ArcadiaStep.MODE, ArcadiaStep.DONE -> { arcadiaOpen = false; arcadiaStep = ArcadiaStep.MODE }
            ArcadiaStep.BOARD -> arcadiaStep = ArcadiaStep.MODE
            ArcadiaStep.RUN -> arcadiaStep = if (arcadiaMode == ArcadiaMode.NEW_CARD) ArcadiaStep.BOARD else ArcadiaStep.MODE
        }
    }

    fun arcadiaChoose(m: ArcadiaMode) {
        arcadiaMode = m; arcadiaError = null; arcadiaErase = false; arcadiaResult = emptyList(); arcadiaLogs = null
        if (m == ArcadiaMode.NEW_CARD) { arcadiaBoard = null; arcadiaHaveBoard = false; arcadiaRescue = false; arcadiaStep = ArcadiaStep.BOARD }
        else arcadiaStep = ArcadiaStep.RUN
        refreshReaders()
    }

    /** New card, step 1: the board file is read off the console's original card, which is only read. */
    fun arcadiaReadBoard() {
        val r = reader ?: run { arcadiaError = ctx.getString(R.string.r36_no_reader); return }
        if (arcadiaBusy) return
        closeCard()
        arcadiaBusy = true; arcadiaError = null; arcadiaPhase = 1; arcadiaDone = 0; arcadiaTotal = -1; arcadiaCurrent = ""
        viewModelScope.launch {
            try {
                if (!UsbCard.requestPermission(ctx, r)) throw IllegalStateException(ctx.getString(R.string.r36_usb_denied))
                val b = withContext(Dispatchers.IO) {
                    val dk = UsbCard.open(ctx, r)
                    try {
                        val f = BootFs.open(dk)
                        try {
                            Arcadia.stockProblem(f)?.let { throw IllegalStateException(it) }
                            f.read("cubegm/Bubbles.scr").also { Arcadia.boardProblem(it)?.let { m -> throw IllegalStateException(m) } }
                        } finally { runCatching { f.close() } }
                    } finally { runCatching { dk.close() } }
                }
                arcadiaBoard = b; arcadiaRescue = false; arcadiaHaveBoard = true
                arcadiaStep = ArcadiaStep.RUN
            } catch (e: Exception) {
                arcadiaError = if (isUsbFailure(e)) ctx.getString(R.string.r36_usb_lost) + "\n\n" + (e.message ?: e.toString()) else e.message ?: e.toString()
            } finally { arcadiaBusy = false }
        }
    }

    /** New card without the original one: Arcadia's own board file (checked against its published SHA-256) is used. */
    fun arcadiaUseRescue() { arcadiaBoard = null; arcadiaRescue = true; arcadiaHaveBoard = true; arcadiaError = null; arcadiaStep = ArcadiaStep.RUN }

    private suspend fun arcadiaFetch(f: ArcadiaFile, dir: File): File {
        arcadiaPhase = 0; arcadiaDone = 0; arcadiaTotal = f.size; arcadiaCurrent = f.name
        val choice = com.jason3x.r36sinstaller.data.ImageChoice("Arcadia", false, f.name,
            listOf(com.jason3x.r36sinstaller.data.Asset(f.name, f.size, f.url, f.sha256)), null)
        val file = withContext(Dispatchers.IO) { Downloader.download(choice, dir) { n, t -> arcadiaDone = n; arcadiaTotal = t }.single() }
        arcadiaPhase = 1; arcadiaDone = 0; arcadiaTotal = -1
        val got = withContext(Dispatchers.IO) { Downloader.sha256(file) { n, t -> arcadiaDone = n; arcadiaTotal = t } }
        if (got != f.sha256) { file.delete(); throw IllegalStateException(ctx.getString(R.string.r36_checksum_mismatch)) }
        return file
    }

    fun arcadiaInstall() {
        val r = reader ?: run { arcadiaError = ctx.getString(R.string.r36_no_reader); return }
        if (arcadiaBusy) return
        val newCard = arcadiaMode == ArcadiaMode.NEW_CARD
        if (newCard && !arcadiaErase) return
        closeCard()
        arcadiaBusy = true; arcadiaError = null; arcadiaPhase = 0; arcadiaDone = 0; arcadiaTotal = -1; arcadiaCurrent = ""
        viewModelScope.launch {
            val dir = File(ctx.cacheDir, "arcadia")
            try {
                if (!UsbCard.requestPermission(ctx, r)) throw IllegalStateException(ctx.getString(R.string.r36_usb_denied))
                // an install over the console's own card: look at it first, and keep nzdata.img (the saves) unless asked
                var keepData = false
                if (!newCard) {
                    arcadiaPhase = 1; arcadiaCurrent = ""
                    keepData = withContext(Dispatchers.IO) {
                        val dk = UsbCard.open(ctx, r)
                        try {
                            val f = BootFs.open(dk)
                            try {
                                Arcadia.stockProblem(f)?.let { throw IllegalStateException(it) }
                                f.isFile("nzeus/nzdata.img") && !arcadiaOverwriteData
                            } finally { runCatching { f.close() } }
                        } finally { runCatching { dk.close() } }
                    }
                }
                val packFile = arcadiaFetch(Arcadia.PACK, dir)
                val pack = withContext(Dispatchers.IO) { Arcadia.readPack(packFile) }
                var board = arcadiaBoard
                if (newCard && arcadiaRescue) {
                    board = pack.rescueBoard
                    if (Arcadia.sha256(board) != Arcadia.RESCUE_SHA) throw IllegalStateException(ctx.getString(R.string.r36_checksum_mismatch))
                }
                val gz = arcadiaFetch(Arcadia.NZROOT_GZ, dir)
                val data = if (keepData) null else arcadiaFetch(Arcadia.NZDATA, dir)
                val job = Arcadia.Job(pack, gz, data, board, newCard, newCard && arcadiaRescue)
                withContext(Dispatchers.IO) {
                    var formatted = !newCard
                    var attempt = 0
                    while (true) {
                        var dk: RawDisk? = null
                        try {
                            dk = UsbCard.openForCopy(ctx, r) { n -> arcadiaCurrent = "USB… $n/5" }
                            if (!formatted) {
                                arcadiaPhase = 2; arcadiaDone = 0; arcadiaTotal = -1; arcadiaCurrent = ""
                                Arcadia.formatNewCard(dk)
                                formatted = true
                                dk.close()
                                dk = UsbCard.openForCopy(ctx, r) { n -> arcadiaCurrent = "USB… $n/5" }
                            }
                            arcadiaPhase = 3; arcadiaDone = 0; arcadiaTotal = -1
                            val f = BootFs.open(dk)
                            fs = f; disk = dk
                            Arcadia.install(f, job, { n, t -> arcadiaDone = n; arcadiaTotal = t }, { arcadiaCurrent = it })
                            f.flush()
                            break
                        } catch (e: Exception) {
                            runCatching { fs?.close() }; runCatching { dk?.close() }
                            fs = null; disk = null
                            if (e is com.jason3x.r36sinstaller.usb.ReaderLost || !isUsbFailure(e) || ++attempt > 3) throw e
                            Log.w("R36SInstaller", "USB failure, reconnecting", e)
                            delay(1500L * attempt)
                        }
                    }
                }
                closeCard()
                arcadiaStep = ArcadiaStep.DONE
            } catch (e: Exception) {
                arcadiaError = if (isUsbFailure(e)) ctx.getString(R.string.r36_usb_lost) + "\n\n" + (e.message ?: e.toString()) else e.message ?: e.toString()
            } finally {
                closeCard()
                arcadiaBusy = false
                withContext(Dispatchers.IO) { runCatching { dir.deleteRecursively() } }
            }
        }
    }

    // ---- tools for a card that has Project Arcadia on it (as in the Windows manager)

    /** Opens the card, runs [block] on it (read/write), closes it. USB drops are retried [retries] times. */
    private suspend fun <T> arcadiaOnCard(r: UsbReader, retries: Int = 3, block: (BootFs, RawDisk) -> T): T = withContext(Dispatchers.IO) {
        var attempt = 0
        while (true) {
            var dk: RawDisk? = null
            try {
                dk = UsbCard.open(ctx, r)
                val f = BootFs.open(dk)
                fs = f; disk = dk
                val out = block(f, dk)
                f.flush()
                return@withContext out
            } catch (e: Exception) {
                if (!isUsbFailure(e) || ++attempt > retries) throw e
                Log.w("R36SInstaller", "USB failure, reconnecting", e)
                runCatching { fs?.close() }; runCatching { dk?.close() }; fs = null; disk = null
                delay(1500L * attempt)
            }
        }
        @Suppress("UNREACHABLE_CODE") error("unreachable")
    }

    private fun arcadiaTool(retries: Int = 3, prepare: suspend () -> Unit = {}, block: (BootFs, RawDisk) -> List<String>) {
        val r = reader ?: run { arcadiaError = ctx.getString(R.string.r36_no_reader); return }
        if (arcadiaBusy) return
        closeCard()
        arcadiaBusy = true; arcadiaError = null; arcadiaPhase = 1; arcadiaDone = 0; arcadiaTotal = -1; arcadiaCurrent = ""
        viewModelScope.launch {
            val dir = File(ctx.cacheDir, "arcadia")
            try {
                if (!UsbCard.requestPermission(ctx, r)) throw IllegalStateException(ctx.getString(R.string.r36_usb_denied))
                prepare()
                arcadiaPhase = 3; arcadiaDone = 0; arcadiaTotal = -1
                arcadiaResult = arcadiaOnCard(r, retries, block)
                closeCard()
                arcadiaStep = ArcadiaStep.DONE
            } catch (e: Exception) {
                arcadiaError = if (isUsbFailure(e)) ctx.getString(R.string.r36_usb_lost) + "\n\n" + (e.message ?: e.toString()) else e.message ?: e.toString()
            } finally {
                closeCard(); arcadiaBusy = false
                withContext(Dispatchers.IO) { runCatching { dir.deleteRecursively() } }
            }
        }
    }

    /** Update: only nzroot.img and VERSION are replaced; the games, saves and the backup stay. */
    fun arcadiaUpdate() {
        val dir = File(ctx.cacheDir, "arcadia")
        var job: Arcadia.Job? = null
        arcadiaTool(prepare = {
            arcadiaPhase = 0
            val pack = withContext(Dispatchers.IO) { Arcadia.readPack(arcadiaFetch(Arcadia.PACK, dir)) }
            job = Arcadia.Job(pack, arcadiaFetch(Arcadia.NZROOT_GZ, dir), null, null, false, false)
        }) { f, _ ->
            arcadiaPhase = 3
            Arcadia.update(f, job!!, { n, t -> arcadiaDone = n; arcadiaTotal = t }, { arcadiaCurrent = it })
            listOf(ctx.getString(R.string.r36_arc_update_done))
        }
    }

    /** Uninstall: the console's own boot files come back from nzeus/backup. */
    fun arcadiaRestoreStock() {
        val del = arcadiaDeleteData
        arcadiaTool(retries = 1) { f, _ ->
            Arcadia.restoreStock(f, del)
            listOf(ctx.getString(if (del) R.string.r36_arc_restore_done_deleted else R.string.r36_arc_restore_done))
        }
    }

    /** Logs: read off the card (nothing on it changes), then saved wherever the person picks. */
    fun arcadiaReadLogs() {
        arcadiaTool(retries = 1) { f, _ ->
            val logs = Arcadia.collectLogs(f)
            if (logs.isEmpty()) throw IllegalStateException(ctx.getString(R.string.r36_arc_logs_none))
            val sb = StringBuilder()
            for ((n, d) in logs) sb.append("===== ").append(n).append(" =====\n").append(String(d, Charsets.UTF_8)).append("\n")
            arcadiaLogs = sb.toString().toByteArray()
            logs.map { it.first }
        }
    }

    fun arcadiaSaveLogs(uri: android.net.Uri) {
        val data = arcadiaLogs ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(data) } }
                arcadiaResult = arcadiaResult + ctx.getString(R.string.r36_arc_logs_saved)
            } catch (e: Exception) { arcadiaError = e.message ?: e.toString() }
        }
    }

    /** Games: the picked files are copied to nzeus/games/roms/<system>. */
    fun arcadiaAddGames(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        val system = arcadiaGameSystem
        arcadiaTool(retries = 1) { f, _ ->
            if (!Arcadia.isArcadia(f)) throw IllegalStateException(ctx.getString(R.string.r36_arc_not_installed))
            var copied = 0; var skipped = 0
            val cr = ctx.contentResolver
            val items = uris.map { u ->
                var name = u.lastPathSegment?.substringAfterLast('/') ?: "game"
                var size = -1L
                cr.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) { c.getString(0)?.let { name = it }; size = c.getLong(1) }
                }
                Triple(u, name, size)
            }
            val need = items.sumOf { maxOf(it.third, 0L) }
            f.freeBytes?.let { if (it < need + (20L shl 20)) throw IllegalStateException(ctx.getString(R.string.r36_arc_games_space, need shr 20, it shr 20)) }
            arcadiaTotal = need; arcadiaDone = 0
            for ((u, name, size) in items) {
                arcadiaCurrent = name
                val sz = if (size >= 0) size else cr.openAssetFileDescriptor(u, "r")?.use { it.length } ?: -1L
                if (sz < 0) throw IllegalStateException(ctx.getString(R.string.r36_arc_games_size, name))
                val counted = object : java.io.FilterInputStream(cr.openInputStream(u)!!) {
                    override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, len).also { if (it > 0) arcadiaDone += it }
                }
                counted.use { if (Arcadia.addGame(f, system, name, sz, it)) copied++ else { skipped++; arcadiaDone += sz } }
            }
            listOf(ctx.getString(R.string.r36_arc_games_done, copied, skipped, system))
        }
    }

    /** Covers: 200x200 box art from Libretro Thumbnails for the games that have none. */
    fun arcadiaCovers() {
        arcadiaTool(retries = 1) { f, _ ->
            if (!Arcadia.isArcadia(f)) throw IllegalStateException(ctx.getString(R.string.r36_arc_not_installed))
            var ok = 0; var have = 0; var missing = 0
            for ((system, repo) in Arcadia.COVER_REPOS) {
                val roms = if (!f.isDir("nzeus/games/roms/$system")) emptyList() else f.listFiles("nzeus/games/roms/$system").filter { it.substringAfterLast('.', "").lowercase() in Arcadia.ROM_EXTS }
                for (rom in roms) {
                    val stem = rom.substringBeforeLast('.')
                    val out = "nzeus/games/covers/$system/$stem.png"
                    arcadiaCurrent = "$system/$stem"
                    if (f.isFile(out)) { have++; continue }
                    var done = false
                    for (cand in Arcadia.coverCandidates(stem)) {
                        val png = runCatching { fetchCover(Arcadia.coverUrl(repo, cand)) }.getOrNull() ?: continue
                        f.write(out, png); ok++; done = true; break
                    }
                    if (!done) missing++
                }
            }
            listOf(ctx.getString(R.string.r36_arc_covers_done, ok, have, missing))
        }
    }

    private fun fetchCover(url: String): ByteArray? {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 10000
        try {
            if (c.responseCode != 200) return null
            val bytes = c.inputStream.use { it.readBytes() }
            if (bytes.size <= 1024) return null
            val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val side = minOf(bmp.width, bmp.height)
            val square = android.graphics.Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            val scaled = android.graphics.Bitmap.createScaledBitmap(square, 200, 200, true)
            return java.io.ByteArrayOutputStream().also { scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } finally { c.disconnect() }
    }

    /** Card check: what is on it, and a write test. A failed write is the sign of a locked or failing card. */
    fun arcadiaCheck() = arcadiaTool(retries = 1) { f, d -> Arcadia.checkCard(f, d) }

    fun closeCard() {
        runCatching { fs?.close() }
        runCatching { disk?.close() }
        fs = null; disk = null
        cardOpen = false
    }

    override fun onCleared() { closeCard() }

    companion object {
        const val ZYPER_BOARDS_URL = "https://raw.githubusercontent.com/tarikbc/ZyperOS/main/installer/src-tauri/src/r36s.rs"
        const val CLONE_CONFIG_URL = "https://raw.githubusercontent.com/lcdyk0517/arkos4clone/main/dtbTools/internal/console/config.go"
    }
}
