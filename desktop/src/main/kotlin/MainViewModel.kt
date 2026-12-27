package com.jason3x.r36sinstaller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jason3x.r36sinstaller.data.Downloader
import com.jason3x.r36sinstaller.data.GitHub
import com.jason3x.r36sinstaller.data.ImageChoice
import com.jason3x.r36sinstaller.data.ImageFormat
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.desktop.Disk
import com.jason3x.r36sinstaller.desktop.Disks
import com.jason3x.r36sinstaller.desktop.Elevation
import com.jason3x.r36sinstaller.desktop.Mounts
import com.jason3x.r36sinstaller.desktop.Strings
import com.jason3x.r36sinstaller.desktop.WriteJob
import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.dtb.CloneCatalog
import com.jason3x.r36sinstaller.dtb.CloneCatalogParser
import com.jason3x.r36sinstaller.dtb.CloneConsole
import com.jason3x.r36sinstaller.dtb.CloneFlow
import com.jason3x.r36sinstaller.dtb.DarkosenFlow
import com.jason3x.r36sinstaller.dtb.DarkosenModel
import com.jason3x.r36sinstaller.dtb.DirBootFs
import com.jason3x.r36sinstaller.dtb.OsDetector
import com.jason3x.r36sinstaller.dtb.Overclock
import com.jason3x.r36sinstaller.dtb.RocknixFlow
import com.jason3x.r36sinstaller.dtb.ZyperBoard
import com.jason3x.r36sinstaller.dtb.ZyperFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.prefs.Preferences

enum class Tab { INSTALL, DTB, HELP, ABOUT }
enum class InstallStep { OS, IMAGE, CARD, WORKING, DONE }
enum class Phase { DOWNLOAD, CHECKSUM, PREPARE, WRITE, VERIFY }

/** Where the image comes from: a release, or a file picked on the computer. */
sealed class Source {
    data class Release(val choice: ImageChoice) : Source()
    data class Local(val file: File, val fileName: String, val size: Long) : Source()
    val name get() = when (this) { is Release -> choice.displayName; is Local -> fileName }
}

/**
 * The desktop twin of the Android MainViewModel: same screens, same state names, so the DTB screen
 * is shared. The card is a disk of the computer: it is written by an elevated helper, then its boot
 * partition is read and changed as the folder the operating system mounted.
 */
class MainViewModel {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs = Preferences.userRoot().node("com/jason3x/r36sinstaller")
    private fun s(id: String, vararg a: Any) = Strings.get(id, *a)

    var tab by mutableStateOf(Tab.INSTALL)
    var step by mutableStateOf(InstallStep.OS)
    var os by mutableStateOf<OsTarget?>(null)

    var loadingImages by mutableStateOf(false)
    var imagesError by mutableStateOf<String?>(null)
    val images = mutableStateListOf<ImageChoice>()
    var source by mutableStateOf<Source?>(null)

    /** The disks the card can be (USB / SD readers). */
    val readers = mutableStateListOf<Disk>()
    var reader by mutableStateOf<Disk?>(null)
    var verify by mutableStateOf(prefs.getBoolean("verify", true))
        private set
    fun changeVerify(on: Boolean) { verify = on; prefs.putBoolean("verify", on) }

    var phase by mutableStateOf(Phase.DOWNLOAD)
    var done by mutableStateOf(0L)
    var total by mutableStateOf(-1L)
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var flashFailed by mutableStateOf(false)
    /** The disk the user must confirm to erase, or null. */
    var eraseConfirm by mutableStateOf<Disk?>(null)

    var dtbBusy by mutableStateOf(false)
    var dtbError by mutableStateOf<String?>(null)
    var dtbMessage by mutableStateOf<String?>(null)
    var cardOs by mutableStateOf<OsTarget?>(null)
    var cardOpen by mutableStateOf(false)
    val dtbLog = mutableStateListOf<String>()
    private var fs: BootFs? = null

    var catalog by mutableStateOf(CloneCatalog(emptyList(), emptyList()))
    val cloneConsoles = mutableStateListOf<CloneConsole>()
    val cloneKernels = mutableStateListOf<String>()
    val cloneBatteries = mutableStateListOf<String>()
    val darkosenModels = mutableStateListOf<DarkosenModel>()
    /** Zenith: the consoles of its list whose device tree the card holds (plus unknown .dtb files), and the DTB in use. */
    val zenithModels = mutableStateListOf<com.jason3x.r36sinstaller.dtb.ZenithModel>()
    var zenithCurrent by mutableStateOf<String?>(null)
    /** muOS: the models of the card's models.txt, and the one chosen (model.txt). */
    val muosModels = mutableStateListOf<com.jason3x.r36sinstaller.dtb.MuosModel>()
    var muosCurrent by mutableStateOf<String?>(null)
    private var zenithCatalog = emptyList<com.jason3x.r36sinstaller.dtb.ZenithModel>()
    val andrProfiles = mutableStateListOf<com.jason3x.r36sinstaller.dtb.AndrProfile>()
    var andrCurrent by mutableStateOf<String?>(null)
    var andrHotfixes by mutableStateOf<com.jason3x.r36sinstaller.dtb.HotfixOffer?>(null)
    val andrHotfixPicked = mutableStateListOf<String>()
    var andrKernel by mutableStateOf<com.jason3x.r36sinstaller.dtb.KernelRelease?>(null)
    var andrKernelState by mutableStateOf<com.jason3x.r36sinstaller.dtb.KernelState?>(null)
    var andrKernelChecked by mutableStateOf(false)
    var zyperCurrent by mutableStateOf<String?>(null)
    var zyperConsole by mutableStateOf<String?>(null)
    var zyperBoards by mutableStateOf(ZyperFlow.BOARDS.filter { it.group != "panel" })
    var zyperPanels by mutableStateOf(ZyperFlow.BOARDS.filter { it.group == "panel" })
    var zyperCloneIds by mutableStateOf<List<String>>(emptyList())
    val rocknixDevices = mutableStateListOf<String>()
    var rocknixCurrent by mutableStateOf<String?>(null)
    var rocknixPanels by mutableStateOf<List<GitHub.PanelOverlay>?>(null)
    var rocknixPanelsLoading by mutableStateOf(false)

    private var work: Job? = null
    private var writer: Process? = null
    private var cancelFile: File? = null

    init {
        catalog = runCatching {
            CloneCatalogParser.parse(MainViewModel::class.java.getResourceAsStream("/assets/clone_consoles.go")!!.bufferedReader().readText())
        }.getOrDefault(catalog)
        zenithCatalog = runCatching {
            com.jason3x.r36sinstaller.dtb.ZenithFlow.parseCatalog(MainViewModel::class.java.getResourceAsStream("/assets/zenith_catalog.json")!!.bufferedReader().readText())
        }.getOrDefault(emptyList())
        scope.launch(Dispatchers.IO) {
            runCatching {
                val parsed = CloneCatalogParser.parse(GitHub.get(CLONE_CONFIG_URL, "text/plain"))
                if (parsed.consoles.size >= 10) withContext(Dispatchers.Main) { catalog = parsed }
            }
            runCatching { ZyperFlow.parseBoards(GitHub.get(ZYPER_BOARDS_URL, "text/plain")) }.getOrNull()
                ?.let { b -> withContext(Dispatchers.Main) { zyperBoards = b } }
        }
        refreshReaders()
    }

    // ---------------------------------------------------------------- install

    fun pickOs(target: OsTarget) { os = target; source = null; step = InstallStep.IMAGE; loadImages() }

    var showPrereleases by mutableStateOf(prefs.getBoolean("show_prereleases", false))
        private set

    /** Zenith: its own switch for beta versions (the ones GitHub flags as pre-releases). */
    var showBeta by mutableStateOf(prefs.getBoolean("show_beta", false))
        private set

    /** Whether the switch of [target] (pre-releases, or beta versions for Zenith) is on. */
    fun prereleasesOn(target: OsTarget?) = target != null && target.includePrereleases && (if (target.betaLabel) showBeta else showPrereleases)

    fun togglePrereleases(on: Boolean) {
        if (os?.betaLabel == true) { showBeta = on; prefs.putBoolean("show_beta", on) } else { showPrereleases = on; prefs.putBoolean("show_prereleases", on) }
        loadImages()
    }

    fun loadImages() {
        val target = os ?: return
        loadingImages = true; imagesError = null; images.clear()
        scope.launch {
            try {
                val list = withContext(Dispatchers.IO) { GitHub.images(target, withPrereleases = prereleasesOn(target)) }
                images.addAll(list)
                if (list.isEmpty()) imagesError = s(if (target.includePrereleases && !prereleasesOn(target)) (if (target.betaLabel) "r36_no_stable_beta" else "r36_no_stable_image") else "r36_no_image_found")
            } catch (e: GitHub.RateLimited) {
                imagesError = s("r36_github_rate_limited")
            } catch (e: Exception) {
                imagesError = s("r36_github_unreachable", e.message ?: "")
            } finally { loadingImages = false }
        }
    }

    fun pickImage(choice: ImageChoice) { source = Source.Release(choice); step = InstallStep.CARD; refreshReaders() }

    fun pickLocal(file: File) {
        if (ImageFormat.of(file.name) == null) { imagesError = s("r36_unknown_format", file.name); return }
        source = Source.Local(file, file.name, file.length())
        step = InstallStep.CARD
        refreshReaders()
    }

    fun refreshReaders() {
        scope.launch {
            val list = withContext(Dispatchers.IO) { Disks.list() }
            readers.clear(); readers.addAll(list)
            if (reader == null || list.none { it == reader }) reader = list.firstOrNull()
        }
    }

    fun selectReader(r: Disk) { reader = r; flashFailed = false; error = null }

    fun back() {
        if (busy) return
        when (step) {
            InstallStep.IMAGE -> step = InstallStep.OS
            InstallStep.CARD -> step = InstallStep.IMAGE
            InstallStep.DONE -> { step = InstallStep.OS; source = null }
            else -> Unit
        }
    }

    val downloadsDir: File get() = File(dataDir(), "downloads")

    fun downloadedBytes() = downloadsDir.listFiles()?.sumOf { it.length() } ?: 0L
    fun clearDownloads() { downloadsDir.deleteRecursively() }

    /** "Write" pressed: the user must confirm which disk is erased first. */
    fun start() {
        val d = reader ?: run { error = s("r36_no_reader"); flashFailed = false; return }
        if (source == null || os == null) return
        eraseConfirm = d
    }

    fun dismissErase() { eraseConfirm = null }

    fun confirmErase() {
        val d = eraseConfirm ?: return
        eraseConfirm = null
        val src = source ?: return
        val target = os ?: return
        error = null; flashFailed = false
        closeCard()
        step = InstallStep.WORKING; busy = true; done = 0; total = -1; phase = Phase.DOWNLOAD
        work = scope.launch {
            try {
                val (files, name) = withContext(Dispatchers.IO) { fetch(src) }
                // The disk list may have changed while downloading: write only if that disk is still there
                val still = withContext(Dispatchers.IO) { Disks.list() }.firstOrNull { it.path == d.path && it.size == d.size }
                    ?: throw IOException(s("r36_no_reader"))
                writeImage(files, name, still)
                prefs.put("flashed_os", target.id)
                step = InstallStep.DONE
                withContext(Dispatchers.IO) { if (src is Source.Release) runCatching { files.forEach { it.delete() } } }
                if (target != OsTarget.ROCKNIX) configureDtbNow()
            } catch (e: CancellationException) {
                fail(s("r36_cancelled"))
            } catch (e: Exception) {
                fail(e.message ?: e.toString())
            } finally { busy = false }
        }
    }

    private fun fail(msg: String) { error = msg; flashFailed = true; step = InstallStep.CARD }

    private suspend fun fetch(src: Source): Pair<List<File>, String> = when (src) {
        is Source.Release -> {
            val choice = src.choice
            phase = Phase.DOWNLOAD
            val dir = downloadsDir.apply { mkdirs() }
            val missing = choice.parts.sumOf { a -> (a.size - File(dir, a.name).let { if (it.isFile) it.length() else 0L }).coerceAtLeast(0) }
            if (missing + (200L shl 20) > dir.usableSpace) throw IOException(s("r36_no_space_download", missing / 1_000_000, dir.usableSpace / 1_000_000))
            val files = Downloader.download(choice, dir) { n, t -> done = n; total = t }
            choice.checksumSource?.let { cs ->
                val want = runCatching { GitHub.expectedSha256(cs) }.getOrNull()
                if (want != null && files.size == 1) {
                    phase = Phase.CHECKSUM; done = 0; total = -1
                    val got = Downloader.sha256(files.single()) { n, t -> done = n; total = t }
                    if (got != want) { files.forEach { it.delete() }; throw IllegalStateException(s("r36_checksum_mismatch")) }
                }
            }
            files to choice.displayName
        }
        is Source.Local -> listOf(src.file) to src.fileName
    }

    /** Hands the image to the elevated helper and follows its progress file. */
    private suspend fun writeImage(files: List<File>, name: String, disk: Disk) = withContext(Dispatchers.IO) {
        val tmp = File(dataDir(), "job").apply { deleteRecursively(); mkdirs() }
        val progress = File(tmp, "progress.txt")
        val cancel = File(tmp, "cancel").also { cancelFile = it }
        val jobFile = File(tmp, "job.properties")
        WriteJob(files, name, disk, verify, progress, cancel).save(jobFile)
        withContext(Dispatchers.Main) { phase = Phase.PREPARE; done = 0; total = -1 }
        val started = System.currentTimeMillis()
        val full = Elevation.commandFor(jobFile)
        val guiLog = File(tmp, "gui.log")
        fun glog(t: String) { runCatching { guiLog.appendText("${java.time.LocalTime.now()} $t\n") } }
        runCatching { guiLog.delete() }
        glog("app ${com.jason3x.r36sinstaller.desktop.HostOs.current}, java ${System.getProperty("java.version")}, launcher=${System.getProperty("jpackage.app-path")}")
        glog("running: " + full.joinToString(" "))
        val p = Elevation.start(full).also { writer = it }
        // What the starter prints goes to gui.log (and never blocks it)
        Thread { runCatching { val t = p.inputStream.bufferedReader().readText(); if (t.isNotBlank()) glog("starter output: " + t.trim()) } }.apply { isDaemon = true }.start()
        try {
            while (p.isAlive) {
                readProgress(progress)
                // The helper reports as soon as it starts: nothing for a minute means it is stuck or never ran
                if (!progress.exists() && System.currentTimeMillis() - started > 60_000)
                    throw IOException(s("r36_desktop_helper_silent", File(tmp, "helper.log").absolutePath) + helperLog(tmp))
                delay(300)
            }
            readProgress(progress)
        } finally {
            glog("starter exit: " + (if (p.isAlive) "still running (stopped)" else p.exitValue().toString()))
            if (p.isAlive) p.destroyForcibly()
            writer = null
        }
        val last = runCatching { progress.readText().trim() }.getOrDefault("")
        when {
            last == "DONE" -> Unit
            last.startsWith("ERROR|") -> throw IOException(explain(last.removePrefix("ERROR|")) + helperLog(tmp))
            cancel.exists() -> throw CancellationException()
            else -> throw IOException(s("r36_desktop_not_authorized") + helperLog(tmp))
        }
    }

    /** The last lines of what the helper wrote, to show with an error (and to send when asking for help). */
    private fun helperLog(dir: File): String {
        val f = File(dir, "helper.log")
        val g = runCatching { File(dir, "gui.log").readLines().takeLast(4).joinToString("\n") }.getOrDefault("")
        val lines = runCatching { f.readLines().takeLast(6) }.getOrNull()
            ?: return "\n\n(" + s("r36_desktop_no_helper_log", f.absolutePath) + ")\n\n" + g
        return "\n\n" + lines.joinToString("\n") + "\n" + f.absolutePath + "\n\n" + g
    }

    private fun explain(m: String) = when {
        m == "CANCELLED" -> s("r36_cancelled")
        m.startsWith("VERIFY_FAILED") -> s("r36_desktop_verify_failed") + "\n\n" + m
        else -> m
    }

    private suspend fun readProgress(f: File) {
        val line = runCatching { f.readText().trim() }.getOrNull() ?: return
        val parts = line.split('|')
        if (parts.size != 3) return
        val ph = when (parts[0]) { "prepare" -> Phase.PREPARE; "write" -> Phase.WRITE; "verify" -> Phase.VERIFY; else -> return }
        val d = parts[1].toLongOrNull() ?: return
        val t = parts[2].toLongOrNull() ?: return
        withContext(Dispatchers.Main) { phase = ph; done = d; total = t }
    }

    fun cancel() {
        runCatching { cancelFile?.createNewFile() }
        work?.cancel()
        // Asking nicely first: the helper stops at the next block; an unanswered system prompt is closed here
        if (phase != Phase.WRITE && phase != Phase.VERIFY) writer?.destroyForcibly()
    }

    fun configureDtbNow() { tab = Tab.DTB; openCard() }

    // ---------------------------------------------------------------- DTB

    fun openCard() {
        if (busy) return
        val r = reader ?: run { refreshReaders(); reader } ?: run { dtbError = s("r36_no_reader"); return }
        closeCard()
        dtbError = null; dtbMessage = null; dtbLog.clear()
        dtbBusy = true
        scope.launch {
            try {
                // After a write the OS needs a moment to find the new partitions and give them a drive letter
                val folder = withContext(Dispatchers.IO) {
                    var f: File? = null
                    var tries = 0
                    while (f == null && tries++ < 30) { f = Mounts.bootFolder(r); if (f == null) delay(1000) }
                    f
                } ?: throw IOException(s("r36_desktop_not_mounted"))
                val label = withContext(Dispatchers.IO) { Mounts.label(folder) }
                fs = DirBootFs(folder, label)
                cardOpen = true
                val detected = withContext(Dispatchers.IO) { OsDetector.detect(fs!!) }
                    .let { d -> prefs.get("flashed_os", null)?.let { OsTarget.byId(it) }?.takeIf { it in CLONES && d in CLONES } ?: d }
                zyperConsole = withContext(Dispatchers.IO) { OsDetector.zyperConsole(fs!!) }
                chooseCardOs(detected)
            } catch (e: Exception) {
                closeCard()
                dtbError = e.message ?: e.toString()
            } finally { dtbBusy = false }
        }
    }

    fun chooseCardOs(target: OsTarget?) {
        cardOs = target
        val f = fs ?: return
        scope.launch {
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
                            withContext(Dispatchers.Main) { zyperCurrent = p; zyperCloneIds = clones; if (panels.isNotEmpty()) zyperPanels = panels }
                        }
                        OsTarget.ANDR36OID -> {
                            val l = com.jason3x.r36sinstaller.dtb.AndrFlow.profiles(f); val cur = com.jason3x.r36sinstaller.dtb.AndrFlow.current(f)
                            withContext(Dispatchers.Main) { andrProfiles.clear(); andrProfiles.addAll(l); andrCurrent = cur }
                        }
                        OsTarget.PAPERPLANE, OsTarget.X7GAME -> Unit
                        OsTarget.MUOS -> {
                            val m = com.jason3x.r36sinstaller.dtb.MuosFlow.modelsOnCard(f); val cur = com.jason3x.r36sinstaller.dtb.MuosFlow.current(f)
                            withContext(Dispatchers.Main) { muosModels.clear(); muosModels.addAll(m); muosCurrent = cur }
                        }
                        OsTarget.ZENITH -> {
                            val m = com.jason3x.r36sinstaller.dtb.ZenithFlow.modelsOnCard(f, zenithCatalog); val cur = com.jason3x.r36sinstaller.dtb.ZenithFlow.currentDtb(f)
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

    private fun runDtb(action: (BootFs) -> Unit) {
        val f = fs ?: return
        dtbBusy = true; dtbError = null; dtbMessage = null; dtbLog.clear()
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action(f); f.flush() }
                dtbMessage = s("r36_dtb_done")
                chooseCardOs(cardOs)
            } catch (e: Exception) {
                dtbError = e.message ?: e.toString()
            } finally { dtbBusy = false }
        }
    }

    private fun log(line: String) { scope.launch { dtbLog.add(line) } }

    data class DtbConfirm(val lines: List<Pair<String, String>>, val note: String?, val action: () -> Unit)
    var dtbConfirm by mutableStateOf<DtbConfirm?>(null)

    private fun ask(vararg lines: Pair<String, String>, note: String? = null, action: () -> Unit) {
        val sys = cardOs?.displayName ?: "?"
        dtbConfirm = DtbConfirm(listOf(s("r36_confirm_system") to sys) + lines.map { s(it.first) to it.second }, note, action)
    }

    fun confirmDtb() { val c = dtbConfirm ?: return; dtbConfirm = null; c.action() }
    fun dismissDtb() { dtbConfirm = null }

    fun applyClone(c: CloneConsole, label: String, kernel: String, battery: String, oc: Overclock?) {
        val lines = mutableListOf("r36_console" to label, "r36_kernel" to kernel)
        if (kernel == CloneFlow.K44) lines += "r36_battery_driver" to (if (battery == CloneFlow.BATTERY_ORIGINAL) "Original" else "ArkOS4Clone fix")
        lines += "r36_overclock" to (oc?.let {
            "CPU ${it.cpuMax} / boot ${it.cpuBoot} · GPU ${it.gpu} · DDR ${it.ddr} MHz" + if (it.voltage) " · +V" else ""
        } ?: s("r36_confirm_off"))
        ask(*lines.toTypedArray()) { runDtb { CloneFlow.apply(it, c, kernel, battery, oc, ::log) } }
    }

    fun applyDarkosen(m: DarkosenModel) =
        ask("r36_confirm_variant" to m.variant, "r36_confirm_board" to m.name) { runDtb { DarkosenFlow.apply(it, m, ::log) } }

    fun applyZenith(m: com.jason3x.r36sinstaller.dtb.ZenithModel) =
        ask("r36_confirm_variant" to m.familyName.ifEmpty { s("r36_zenith_on_card") }, "r36_confirm_board" to m.name, "r36_zenith_dtb_file" to m.dtb, note = s("r36_confirm_note_zenith")) {
            runDtb { com.jason3x.r36sinstaller.dtb.ZenithFlow.apply(it, m.dtb, ::log) }
            zenithCurrent = m.dtb
        }

    fun applyMuos(m: com.jason3x.r36sinstaller.dtb.MuosModel) =
        ask("r36_confirm_board" to m.name, "r36_muos_model_id" to m.id, note = s("r36_confirm_note_muos")) {
            runDtb { com.jason3x.r36sinstaller.dtb.MuosFlow.apply(it, m, ::log) }
            muosCurrent = m.id
        }

    fun applyAndr(p: com.jason3x.r36sinstaller.dtb.AndrProfile) =
        ask("r36_confirm_variant" to p.console, "r36_confirm_board" to p.name) {
            runDtb { com.jason3x.r36sinstaller.dtb.AndrFlow.apply(it, p, ::log) }
            andrCurrent = p.id
        }

    private fun andrError(e: Exception) = when (e.message) {
        "NO_BUILD" -> s("r36_andr_no_build")
        "BUILD_CHANGED" -> s("r36_andr_build_changed")
        else -> e.message ?: e.toString()
    }

    private fun andrTask(work: suspend (BootFs) -> Unit) {
        val f = fs ?: return
        dtbBusy = true; dtbError = null; dtbMessage = null; dtbLog.clear()
        scope.launch {
            try { withContext(Dispatchers.IO) { work(f) } }
            catch (e: Exception) { dtbError = andrError(e) }
            finally { dtbBusy = false }
        }
    }

    private fun progressTo(label: String): (Long, Long) -> Unit {
        var last = -1
        return { n, total ->
            val pct = if (total > 0) (n * 100 / total).toInt() else 0
            if (pct != last) { last = pct; scope.launch { dtbMessage = "$label $pct %" } }
        }
    }

    fun checkAndrHotfixes() = andrTask { f ->
        val offer = com.jason3x.r36sinstaller.dtb.AndrHotfix.fetch(f)
        withContext(Dispatchers.Main) {
            andrHotfixes = offer
            andrHotfixPicked.clear(); andrHotfixPicked.addAll(offer.hotfixes.filter { it.bugfix }.map { it.file })
            dtbMessage = if (offer.hotfixes.isEmpty()) s("r36_andr_no_hotfix") else null
        }
    }

    fun applyAndrHotfixes() {
        val offer = andrHotfixes ?: return
        val chosen = offer.hotfixes.filter { it.file in andrHotfixPicked }
        if (chosen.isEmpty()) return
        ask("r36_andr_hotfixes" to chosen.joinToString(", ") { it.title }) {
            andrTask { f ->
                for (h in chosen) {
                    com.jason3x.r36sinstaller.dtb.AndrHotfix.apply(f, offer, h, dataDir(), progressTo(h.title))
                    withContext(Dispatchers.Main) { dtbLog.add("hotfix/${h.file}") }
                }
                withContext(Dispatchers.Main) { dtbMessage = s("r36_andr_hotfix_done"); andrHotfixes = null }
            }
        }
    }

    fun checkAndrKernel() = andrTask { f ->
        val (st, k) = com.jason3x.r36sinstaller.dtb.AndrKernel.fetchCheck(f)
        withContext(Dispatchers.Main) {
            andrKernelState = st; andrKernel = k; andrKernelChecked = true
            dtbMessage = if (k == null) s("r36_andr_kernel_none") else null
        }
    }

    fun applyAndrKernel() {
        val k = andrKernel ?: return
        val st = andrKernelState ?: return
        ask("r36_andr_kernel" to "${k.title} (${k.version})") {
            andrTask { f ->
                com.jason3x.r36sinstaller.dtb.AndrKernel.apply(f, k, dataDir(), st, progressTo(k.title)) { n -> scope.launch { dtbLog.add(n) } }
                withContext(Dispatchers.Main) { dtbMessage = s("r36_andr_kernel_done", k.version); andrKernel = null }
            }
        }
    }

    fun applyZyper(b: ZyperBoard) =
        ask(
            "r36_confirm_board" to b.name, "r36_confirm_panel" to (b.clone?.let { "clone $it" } ?: b.panel ?: s("r36_panel_default")),
            note = s("r36_confirm_note_zyper", b.clone?.let { "clone-$it" } ?: "panel-${b.panel ?: "4"}"),
        ) { runDtb { ZyperFlow.apply(it, b) } }

    fun applyRocknix(device: String?) =
        ask("r36_confirm_device" to (device ?: s("r36_rocknix_auto"))) { runDtb { RocknixFlow.apply(it, device) } }

    fun installRocknixOverlay(file: File) =
        ask("r36_confirm_overlay" to "${file.name} → overlays/mipi-panel.dtbo") { runDtb { fs -> RocknixFlow.installPanelOverlay(fs, file.readBytes()) } }

    /** Kept for the shared screen: a folder mounted by the OS cannot hold damaged clusters. */
    fun repairCard() = ask("r36_repair_card" to "", note = s("r36_confirm_repair")) {
        runDtb { fs -> val removed = fs.repairDamaged(); if (removed.isEmpty()) log(s("r36_repair_none")) else removed.forEach { log("- $it") } }
    }

    fun loadRocknixPanels() {
        if (rocknixPanelsLoading) return
        rocknixPanelsLoading = true; dtbError = null
        scope.launch {
            try {
                rocknixPanels = withContext(Dispatchers.IO) { GitHub.panelOverlays() }
                if (rocknixPanels.isNullOrEmpty()) dtbError = s("r36_rocknix_panels_failed")
            } catch (e: Exception) {
                dtbError = s("r36_rocknix_panels_failed") + "\n\n" + (e.message ?: e.toString())
            } finally { rocknixPanelsLoading = false }
        }
    }

    fun installRocknixPanel(p: GitHub.PanelOverlay) =
        ask("r36_confirm_overlay" to "${p.label} → overlays/mipi-panel.dtbo") {
            runDtb { fs ->
                val data = GitHub.bytes(p.url)
                if (data.size < 64 || data[0] != 0xD0.toByte() || data[1] != 0x0D.toByte() || data[2] != 0xFE.toByte() || data[3] != 0xED.toByte())
                    throw IllegalStateException(s("r36_rocknix_panel_bad"))
                RocknixFlow.installPanelOverlay(fs, data)
            }
        }

    fun closeCard() { runCatching { fs?.close() }; fs = null; cardOpen = false }

    companion object {
        const val ZYPER_BOARDS_URL = "https://raw.githubusercontent.com/tarikbc/ZyperOS/main/installer/src-tauri/src/r36s.rs"
        const val CLONE_CONFIG_URL = "https://raw.githubusercontent.com/lcdyk0517/arkos4clone/main/dtbTools/internal/console/config.go"
        private val CLONES = setOf(OsTarget.ARKOS4CLONE, OsTarget.DARKOS4CLONE)

        /** Where downloads and work files go: the user's own application-data folder. */
        fun dataDir(): File {
            val home = System.getProperty("user.home")
            val dir = when (com.jason3x.r36sinstaller.desktop.HostOs.current) {
                com.jason3x.r36sinstaller.desktop.HostOs.WINDOWS -> File(System.getenv("LOCALAPPDATA") ?: "$home/AppData/Local", "R36SInstaller")
                com.jason3x.r36sinstaller.desktop.HostOs.MAC -> File(home, "Library/Application Support/R36SInstaller")
                com.jason3x.r36sinstaller.desktop.HostOs.LINUX -> File(System.getenv("XDG_CACHE_HOME") ?: "$home/.cache", "r36s-installer")
            }
            return dir.apply { mkdirs() }
        }
    }
}
