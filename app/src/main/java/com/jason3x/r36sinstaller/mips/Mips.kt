package com.jason3x.r36sinstaller.mips

import com.jason3x.r36sinstaller.data.Asset
import com.jason3x.r36sinstaller.data.ChecksumSource
import com.jason3x.r36sinstaller.data.GitHub
import com.jason3x.r36sinstaller.data.ImageChoice
import com.jason3x.r36sinstaller.dtb.BootFs
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import org.apache.commons.compress.archivers.sevenz.SevenZFile

/** The stock backup of one MIPS console, as the index lists it. [url] is null when no file is published for it. */
data class MipsBackup(val url: String?, val file: String?, val size: Long, val sha256: String?)

/** A MIPS handheld TreeFrogUI supports. [installFirst] is its folder under install_first/ in the TreeFrogUI package. */
data class MipsDevice(val id: String, val name: String, val installFirst: String, val note: String, val backup: MipsBackup) {
    val hasBackup get() = backup.url != null && backup.file != null && backup.size > 0

    /** The backup as a downloadable image, checked against its SHA-256. */
    fun choice(): ImageChoice? {
        if (!hasBackup) return null
        val b = backup
        val sum = b.sha256?.takeIf { it.length == 64 }?.lowercase()
        return ImageChoice("backups", false, b.file!!, listOf(Asset(b.file, b.size, b.url!!, sum)), sum?.let { ChecksumSource.Known(it) })
    }
}

/**
 * MIPS handhelds (Hichip: R36SX, R36HD, SF3000 family, GB350): restore the console's stock card backup,
 * then put TreeFrogUI on it. The backups are listed in a manifest in Jason3x/R36S-MIPS-Assets;
 * TreeFrogUI itself is always downloaded from its own releases.
 */
object Mips {
    const val MANIFEST_URL = "https://raw.githubusercontent.com/Jason3x/R36S-MIPS-Assets/main/manifest.json"
    const val TREEFROG_REPO = "tzubertowski/treefrog-ui"
    const val TREEFROG_PAGE = "https://github.com/tzubertowski/TreeFrogUI"
    const val ASSETS_PAGE = "https://github.com/Jason3x/R36S-MIPS-Assets"

    /** Credits shown in the app, by group: the program, the stock backups it restores, the files it downloads. */
    val creditsProgram = listOf("TreeFrogUI (tzubertowski, CC BY-NC-SA 4.0)" to TREEFROG_PAGE)
    val creditsBackups = listOf(
        "R36HD, SF3000HD without HDMI (tzubertowski)" to "https://github.com/tzubertowski/H.OS_stock_backup",
        "SF3000, SF3100, SF3500, GB350 (Q-ta-s)" to "https://github.com/Q-ta-s/q-ta-s.github.io/releases",
        "R36SX (SjslTech)" to "https://m.youtube.com/@SjslTech",
    )
    val creditsAssets = listOf("R36S-MIPS-Assets" to ASSETS_PAGE)

    /** Largest single file copied to the card: files are copied through memory. */
    const val MAX_FILE = 96L shl 20

    fun parseManifest(json: String): List<MipsDevice> {
        val arr = JSONObject(json).getJSONArray("devices")
        return (0 until arr.length()).map { arr.getJSONObject(it) }.map { d ->
            val b = d.optJSONObject("backup")
            MipsDevice(
                d.getString("id"), d.getString("name"), d.getString("installFirst"), d.optString("note"),
                MipsBackup(
                    b?.optString("url")?.takeIf { it.isNotEmpty() && it != "null" },
                    b?.optString("file")?.takeIf { it.isNotEmpty() && it != "null" },
                    b?.optLong("size", 0L) ?: 0L,
                    b?.optString("sha256")?.takeIf { it.length == 64 },
                ),
            )
        }
    }

    fun loadDevices(): List<MipsDevice> = parseManifest(GitHub.get(MANIFEST_URL, "application/json"))

    /** The newest full TreeFrogUI package (TreeFrogUI_*.zip, never update.zip) of its latest release. */
    fun latestPackage(): ImageChoice {
        val r = JSONObject(GitHub.get("https://api.github.com/repos/$TREEFROG_REPO/releases/latest"))
        val tag = r.optString("tag_name")
        val assets = r.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.getString("name")
            if (isPackage(name)) {
                val sum = a.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 }?.lowercase()
                return ImageChoice(tag, false, name, listOf(Asset(name, a.getLong("size"), a.getString("browser_download_url"), sum)), sum?.let { ChecksumSource.Known(it) })
            }
        }
        throw IOException("No TreeFrogUI package in the release $tag")
    }

    fun isPackage(name: String): Boolean {
        val n = name.lowercase()
        return n.startsWith("treefrogui") && n.endsWith(".zip") && !n.contains("update")
    }

    /** The payload folders copied to the card's root, as the install guide lists them. */
    private val PAYLOAD = listOf("cubegm", "frogui", "roms", "md")

    /** Where the package's top folder is: "" when its folders are at the root, "TreeFrogUI_1.8/" when it is wrapped. */
    fun rootPrefix(names: List<String>): String? {
        val marker = names.firstOrNull { it.lowercase().contains("install_first/") } ?: return null
        val at = marker.lowercase().indexOf("install_first/")
        return marker.substring(0, at)
    }

    /** What the package holds for [device]: the files to copy, as (zip entry, card path). */
    fun plan(names: List<String>, device: String): List<Pair<String, String>>? {
        val prefix = rootPrefix(names) ?: return null
        val first = "install_first/${device.lowercase()}/"
        val out = ArrayList<Pair<String, String>>()
        val boot = ArrayList<Pair<String, String>>()
        for (n in names) {
            if (n.endsWith("/") || !n.startsWith(prefix)) continue
            val rel = n.substring(prefix.length)
            val lower = rel.lowercase()
            when {
                lower.startsWith(first) -> boot += n to rel.substring(first.length)
                PAYLOAD.any { lower.startsWith("$it/") } -> out += n to rel
            }
        }
        if (boot.isEmpty()) return null
        // The boot files go last: they point the console's menu at TreeFrogUI
        return out + boot
    }

    /**
     * Copies TreeFrogUI from its package [zip] onto the card: its folders, then the boot files of [device].
     * [progress] gets the files done and their number.
     */
    fun install(fs: BootFs, zip: File, device: String, progress: (Int, Int) -> Unit = { _, _ -> }, log: (String) -> Unit = {}) {
        ZipFile(zip).use { z ->
            val entries = z.entries().asSequence().filter { !it.isDirectory }.associateBy { it.name }
            val plan = plan(entries.keys.toList(), device)
                ?: throw IOException("This TreeFrogUI package has no files for $device")
            fs.batch {
                plan.forEachIndexed { i, (src, dst) ->
                    val e = entries.getValue(src)
                    if (e.size > MAX_FILE) throw IOException("$dst is ${e.size / 1_000_000} MB, too big to copy from the phone")
                    val data = z.getInputStream(e).use { it.readBytes() }
                    log(dst)
                    fs.write(dst, data)
                    progress(i + 1, plan.size)
                }
            }
        }
    }

    /**
     * Copies a stock backup (a .7z holding the card's files, not a disk image) onto the card, at its root.
     * A single wrapping folder ("SF3000_sdcard/...") is dropped. [progress] gets the bytes done and their total.
     */
    fun restore(fs: BootFs, archive: File, progress: (Long, Long) -> Unit = { _, _ -> }, log: (String) -> Unit = {}) {
        SevenZFile.builder().setFile(archive).get().use { sz -> fs.batch {
            val all = sz.entries.toList()
            val files = all.filter { !it.isDirectory }
            val total = files.sumOf { it.size }.coerceAtLeast(1)
            val wrapper = wrapperFolder(files.map { it.name })
            var done = 0L
            while (true) {
                val e = sz.nextEntry ?: break
                if (e.isDirectory) continue
                val dst = cardPath(e.name, wrapper) ?: continue
                log(dst)
                var inFile = 0L
                val input = object : java.io.InputStream() {
                    override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        val n = sz.read(b, off, len)
                        if (n > 0) { inFile += n; progress(done + inFile, total) }
                        return n
                    }
                }
                if (e.size == 0L) fs.write(dst, ByteArray(0)) else fs.writeStream(dst, e.size, input)
                done += e.size
                progress(done, total)
            }
        } }
    }

    /** The one folder every file of the backup sits in ("SF3000_sdcard/"), or "" when they sit at the root. */
    fun wrapperFolder(names: List<String>): String {
        val tops = names.map { it.substringBefore('/', "") }.toSet()
        if (tops.size != 1 || names.any { !it.contains('/') }) return ""
        return tops.first() + "/"
    }

    /** The path on the card of an archive entry, or null for one that would leave the card's root. */
    fun cardPath(name: String, wrapper: String): String? {
        val rel = name.replace('\\', '/').removePrefix(wrapper).trim('/')
        if (rel.isEmpty() || rel.split('/').any { it == ".." || it.isEmpty() }) return null
        return rel
    }
}
