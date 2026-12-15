package com.jason3x.r36sinstaller.dtb

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * What andr36oid_sdflasher does besides writing the image, for a card already flashed: the
 * hotfixes (BOOT/hotfix/<file>.zip, applied by the console at its next start) and the kernel updates
 * (Image and device trees on BOOT). Both only touch BOOT, and both are checked against the
 * card's exact build (andr36oid-build*.txt) and the SHA-256 the index publishes.
 */
object AndrBuild {
    private const val V1 = "andr36oid-build.txt"
    private const val V2 = "andr36oid-build-v2.txt"

    fun parse(text: String): Map<String, String> = text.lines().mapNotNull { raw ->
        val line = raw.trim()
        val i = line.indexOf('=')
        if (i <= 0 || line.startsWith("#")) null else line.substring(0, i) to line.substring(i + 1)
    }.toMap()

    /** The card's build facts: the v2 file first (each name only with its own format). */
    fun info(fs: BootFs): Map<String, String>? {
        for ((name, format) in listOf(V2 to "2", V1 to "1")) {
            if (!fs.isFile(name)) continue
            val m = parse(fs.readText(name))
            if (m["format"] == format) return m
        }
        return null
    }

    /** "ro.andr36oid.version|ro.product.build.version.incremental", null when the card doesn't say. */
    fun identity(fs: BootFs): String? {
        val m = info(fs) ?: return null
        val v = m["ro.andr36oid.version"]?.takeIf { it.isNotEmpty() } ?: return null
        val i = m["ro.product.build.version.incremental"]?.takeIf { it.isNotEmpty() } ?: return null
        return "$v|$i"
    }
}

/** Go-style semantic versions ("v1.1.0", "4.4.194-btrfs.1"): just enough to order kernel releases. */
object SemVer {
    private val RE = Regex("""^v(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""")

    fun valid(v: String) = v.length <= 128 && RE.matches(norm(v))
    private fun norm(v: String) = "v" + v.removePrefix("v")

    fun compare(a: String, b: String): Int {
        val x = RE.matchEntire(norm(a)) ?: return 0
        val y = RE.matchEntire(norm(b)) ?: return 0
        for (i in 1..3) {
            val c = (x.groupValues[i].ifEmpty { "0" }.toBigInteger()).compareTo(y.groupValues[i].ifEmpty { "0" }.toBigInteger())
            if (c != 0) return c
        }
        val p = x.groupValues[4]; val q = y.groupValues[4]
        if (p == q) return 0
        if (p.isEmpty()) return 1
        if (q.isEmpty()) return -1
        val pa = p.split('.'); val qa = q.split('.')
        for (i in 0 until minOf(pa.size, qa.size)) {
            val s = pa[i]; val t = qa[i]
            val sn = s.all { it.isDigit() }; val tn = t.all { it.isDigit() }
            val c = when {
                sn && tn -> s.toBigInteger().compareTo(t.toBigInteger())
                sn -> -1
                tn -> 1
                else -> s.compareTo(t)
            }
            if (c != 0) return c.coerceIn(-1, 1)
        }
        return pa.size.compareTo(qa.size)
    }
}

object Net {
    /** Downloads [url] into [dest] and checks its size and SHA-256; the file is removed when they differ. */
    fun download(url: String, dest: File, size: Long, sha256: String, progress: (Long, Long) -> Unit = { _, _ -> }) {
        val md = MessageDigest.getInstance("SHA-256")
        var n = 0L
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "R36S-Installer")
        c.connectTimeout = 20_000; c.readTimeout = 60_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            c.inputStream.use { ins ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = ins.read(buf); if (r < 0) break
                        n += r
                        if (n > size) throw IOException("file bigger than announced")
                        md.update(buf, 0, r); out.write(buf, 0, r); progress(n, size)
                    }
                }
            }
            if (n != size) throw IOException("size mismatch")
            if (!md.digest().joinToString("") { "%02x".format(it) }.equals(sha256, true)) throw IOException("SHA-256 mismatch")
        } catch (e: Exception) {
            dest.delete(); throw e
        } finally {
            c.disconnect()
        }
    }

    fun text(url: String, limit: Int = 2 shl 20): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "R36S-Installer")
        c.connectTimeout = 20_000; c.readTimeout = 30_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val b = c.inputStream.use { it.readNBytes(limit + 1) }
            if (b.size > limit) throw IOException("index too big")
            return String(b, Charsets.UTF_8)
        } finally { c.disconnect() }
    }

    fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}

// ----------------------------------------------------------------------------------- hotfixes

data class Hotfix(val name: String, val file: String, val title: String, val description: String, val build: String, val bugfix: Boolean, val size: Long, val sha256: String)
data class HotfixOffer(val build: String, val baseUrl: String, val hotfixes: List<Hotfix>)

object AndrHotfix {
    const val INDEX = "https://github.com/andr36oid/hotfixes/raw/main/hotfixes.json"
    /** Bigger hotfixes are refused: a file is held in memory while it is written to BOOT. */
    const val MAX = 200L shl 20
    private val FILE = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]*\\.zip$")

    fun parse(json: String, build: String): HotfixOffer {
        val o = JSONObject(json)
        if (o.optInt("format") != 1) throw IOException("hotfix index format not supported")
        val base = o.getString("base_url")
        if (!(base.startsWith("https://") || base.startsWith("http://")) || !base.endsWith("/") || '?' in base || '#' in base)
            throw IOException("invalid hotfix base URL")
        val a = o.getJSONArray("hotfixes")
        val seen = HashSet<String>()
        val out = mutableListOf<Hotfix>()
        for (i in 0 until a.length()) {
            val h = a.getJSONObject(i)
            val x = Hotfix(
                h.optString("name"), h.optString("file"), h.optString("title"), h.optString("description"),
                h.optString("build"), h.optString("type") == "bugfix", h.optLong("size"), h.optString("sha256"),
            )
            val ok = FILE.matches(x.file) && x.file.length <= 255 && x.size > 0 && x.build.isNotEmpty() && x.name.isNotEmpty() &&
                x.title.isNotEmpty() && Regex("^[0-9a-fA-F]{64}$").matches(x.sha256)
            if (!ok || !seen.add(x.build + "|" + x.file.lowercase())) throw IOException("invalid or duplicate hotfix entry")
            if (x.build == build) out += x
        }
        return HotfixOffer(build, base, out)
    }

    fun fetch(fs: BootFs): HotfixOffer {
        val build = AndrBuild.identity(fs) ?: throw IOException("NO_BUILD")
        return parse(Net.text(INDEX), build)
    }

    /** Downloads [h], checks it, writes it to BOOT/hotfix/ and reads it back. */
    fun apply(fs: BootFs, offer: HotfixOffer, h: Hotfix, tmp: File, progress: (Long, Long) -> Unit = { _, _ -> }) {
        if (AndrBuild.identity(fs) != offer.build || h.build != offer.build) throw IOException("BUILD_CHANGED")
        if (h.size > MAX) throw IOException("hotfix too big for this app: ${h.size / (1 shl 20)} MB")
        val f = File(tmp, "hotfix-${h.file}")
        try {
            Net.download(offer.baseUrl + h.file, f, h.size, h.sha256, progress)
            place(fs, h, f.readBytes())
        } finally { f.delete() }
    }

    /** Writes a verified hotfix ZIP to BOOT/hotfix/ and reads it back. */
    fun place(fs: BootFs, h: Hotfix, data: ByteArray) {
        if (data.size.toLong() != h.size || Net.sha256(data) != h.sha256.lowercase()) throw IOException("hotfix verification failed")
        fs.write("hotfix/${h.file}", data)
        fs.flush()
        if (Net.sha256(fs.read("hotfix/${h.file}")) != h.sha256.lowercase()) throw IOException("written hotfix did not verify")
    }
}

// ------------------------------------------------------------------------------ kernel updates

data class KernelRelease(
    val version: String, val title: String, val description: String, val file: String,
    val size: Long, val sha256: String, val builds: List<String>, val url: String,
)
data class KernelState(val build: String, val version: String?)

object AndrKernel {
    const val INDEX = "https://github.com/andr36oid/kernel-releases/raw/main/kernels.json"
    const val MARKER = "kernel-applied.txt"
    private const val ARCHIVE_MAX = 128L shl 20
    private val FILE = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]*\\.zip$")
    private val DTB = Regex("^[a-zA-Z0-9][a-zA-Z0-9_-]*-(kernel|uboot)\\.dtb$")
    private val LOAD = Regex("""(?m)^\s*(?:if\s+)?load\s+mmc\s+\S+\s+\S+\s+([^\s;]+\.dtb)\s*(?:;\s*then)?\s*$""")

    fun state(fs: BootFs): KernelState {
        val build = AndrBuild.identity(fs) ?: throw IOException("NO_BUILD")
        for (n in fs.listFiles()) if (n.equals(MARKER, true)) {
            val m = JSONObject(fs.readText(n))
            if (m.optInt("format") != 1 || !SemVer.valid(m.optString("version"))) throw IOException("invalid applied kernel marker")
            if (m.optString("build") == build) return KernelState(build, m.getString("version"))
        }
        val v = AndrBuild.info(fs)?.get("kernel_version")?.takeIf { SemVer.valid(it) }
        return KernelState(build, v)
    }

    /** The highest compatible kernel newer than the card's, null when there is none. */
    fun check(st: KernelState, indexJson: String): KernelRelease? {
        val o = JSONObject(indexJson)
        if (o.optInt("format") != 1) throw IOException("kernel index format not supported")
        val base = o.getString("base_url")
        if (!base.startsWith("https://github.com/andr36oid/kernel-releases/releases/download/") || !base.endsWith("/") ||
            '?' in base || '#' in base || base.contains("..")) throw IOException("invalid kernel base URL")
        val a = o.getJSONArray("kernels")
        var best: KernelRelease? = null
        val seen = HashSet<String>()
        for (i in 0 until a.length()) {
            val k = a.getJSONObject(i)
            val builds = k.getJSONArray("compatible_builds").let { b -> (0 until b.length()).map { b.getString(it) } }
            val r = KernelRelease(
                k.optString("version"), k.optString("title"), k.optString("description"), k.optString("file"),
                k.optLong("size"), k.optString("sha256"), builds, base + k.optString("file"),
            )
            val ok = SemVer.valid(r.version) && r.title.isNotBlank() && FILE.matches(r.file) && r.size in 1..ARCHIVE_MAX &&
                Regex("^[0-9a-fA-F]{64}$").matches(r.sha256) && r.builds.isNotEmpty()
            if (!ok || !seen.add(r.version.removePrefix("v")) ) throw IOException("invalid or duplicate kernel entry")
            if (st.build !in r.builds) continue
            if (st.version != null && SemVer.compare(r.version, st.version) <= 0) continue
            if (best == null || SemVer.compare(r.version, best.version) > 0) best = r
        }
        return best
    }

    fun fetchCheck(fs: BootFs): Pair<KernelState, KernelRelease?> {
        val st = state(fs)
        return st to check(st, Net.text(INDEX))
    }

    class Bundle(val version: String, val builds: List<String>, val files: Map<String, ByteArray>)

    private fun limit(name: String) = when {
        name == "Image" -> 96L shl 20
        name == "boot.ini" -> 128L shl 10
        name.length <= 255 && DTB.matches(name) -> 4L shl 20
        else -> 0L
    }

    /** Reads and fully checks the downloaded ZIP (same rules as the flasher: flat, listed, hashed). */
    fun readArchive(zip: File): Bundle {
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name
                val lim = if (name == "manifest.json") 64L shl 10 else limit(name)
                if (e.isDirectory || lim == 0L || entries.keys.any { it.equals(name, true) }) throw IOException("invalid kernel archive entry \"$name\"")
                val b = readLimited(z, lim)
                if (b.isEmpty()) throw IOException("empty kernel archive entry \"$name\"")
                total += b.size
                if (total > (128L shl 20) + (64L shl 10) || entries.size >= 65) throw IOException("kernel archive too big")
                entries[name] = b
            }
        }
        val manifest = JSONObject(String(entries["manifest.json"] ?: throw IOException("kernel archive has no manifest.json")))
        if (manifest.optInt("format") != 1 || !SemVer.valid(manifest.optString("version"))) throw IOException("invalid kernel manifest")
        val builds = manifest.getJSONArray("compatible_builds").let { b -> (0 until b.length()).map { b.getString(it) } }
        val list = manifest.getJSONArray("files")
        if (builds.isEmpty() || list.length() == 0 || list.length() > 64 || entries.size != list.length() + 1) throw IOException("kernel archive differs from manifest")
        val files = LinkedHashMap<String, ByteArray>()
        for (i in 0 until list.length()) {
            val f = list.getJSONObject(i)
            val name = f.getString("name")
            val data = entries[name] ?: throw IOException("kernel file $name missing")
            if (limit(name) == 0L || data.size.toLong() != f.getLong("size") || !Net.sha256(data).equals(f.getString("sha256"), true))
                throw IOException("kernel file $name checksum or size mismatch")
            files[name] = data
        }
        if (files.keys.none { it == "Image" }) throw IOException("kernel bundle has no Image")
        return Bundle(manifest.getString("version"), builds, files)
    }

    private fun readLimited(i: InputStream, limit: Long): ByteArray {
        val b = i.readNBytes((limit + 1).toInt())
        if (b.size > limit) throw IOException("kernel ZIP entry exceeds size limit")
        return b
    }

    /** A boot.ini of the bundle must keep the card's DTB selection ("load mmc ... x.dtb" lines, in order). */
    fun checkBootScript(fs: BootFs, script: ByteArray) {
        val old = LOAD.findAll(fs.readText("boot.ini")).map { it.groupValues[1] }.toList()
        val new = LOAD.findAll(String(script)).map { it.groupValues[1] }.toList()
        if (old.isEmpty() || old != new) throw IOException("kernel boot.ini must preserve the card's DTB selection")
    }

    fun apply(fs: BootFs, offer: KernelRelease, tmp: File, expected: KernelState, progress: (Long, Long) -> Unit = { _, _ -> }, log: (String) -> Unit = {}) {
        val f = File(tmp, "kernel-${offer.file}")
        try {
            Net.download(offer.url, f, offer.size, offer.sha256, progress)
            val b = readArchive(f)
            if (b.version != offer.version) throw IOException("kernel archive is not the offered release")
            install(fs, b, expected, log)
        } finally { f.delete() }
    }

    /** Writes a checked bundle to BOOT, reads every file back, then records it in kernel-applied.txt. */
    fun install(fs: BootFs, b: Bundle, expected: KernelState, log: (String) -> Unit = {}) {
        run {
            if (expected.build !in b.builds) throw IOException("kernel archive is not for this build")
            val now = state(fs)
            if (now != expected) throw IOException("BUILD_CHANGED")
            if (now.version != null && SemVer.compare(b.version, now.version) < 0) throw IOException("refusing to downgrade the installed kernel")
            b.files["boot.ini"]?.let { checkBootScript(fs, it) }
            for ((name, data) in b.files.toSortedMap()) { fs.write(name, data); log(name) }
            fs.flush()
            for ((name, data) in b.files) if (!fs.read(name).contentEquals(data)) throw IOException("$name did not verify after writing")
            // the marker last: only a fully verified kernel is recorded
            val marker = JSONObject().put("format", 1).put("build", now.build).put("version", b.version).toString() + "\n"
            fs.write(MARKER, marker.toByteArray())
            fs.flush()
            if (String(fs.read(MARKER)) != marker) throw IOException("kernel marker did not verify")
        }
    }

}
