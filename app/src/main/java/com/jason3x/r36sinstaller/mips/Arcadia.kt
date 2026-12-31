package com.jason3x.r36sinstaller.mips

import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.usb.RawDisk
import com.jason3x.r36sinstaller.usb.Sector0
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile

/** A file Project Arcadia publishes: where it is, how big, and the SHA-256 its author gave. */
data class ArcadiaFile(val name: String, val url: String, val size: Long, val sha256: String)

/**
 * Project Arcadia by Mehul Jain (GPLv3): a Debian system for the R36S V2.7 clone with the HiChip E3100 chip.
 * Only that console. The images are copied as files into nzeus\ of a FAT32 card; only sector 0 is written raw
 * (scrambled, like a stock card's). Sizes, addresses and layout are the ones the author gave.
 */
object Arcadia {
    const val PAGE = "https://github.com/mehuljain866/Project-Arcadia"
    const val SITE = "https://mehuljain866.github.io/Project-Arcadia/"
    private const val REL = "$PAGE/releases/download"

    val NZROOT_GZ = ArcadiaFile("nzroot.img.gz", "$REL/v2.1.5/nzroot.img.gz", 514_749_921L,
        "3946142c18610578636f0e7c38a38ed602ed3dcef310647e677bb1bb57fe6ffa")
    const val NZROOT_SIZE = 3_758_096_384L
    const val NZROOT_SHA = "5340410bafad556c29a01bf30c7170a6fcf3b08a1ebd77bb500ba00f0c73aad3"
    val NZDATA = ArcadiaFile("nzdata.img", "$REL/v2.0/nzdata.img", 1_073_741_824L,
        "d23a49458046f79661527e317b8378d2e0335299644125eff6ec633dd384f0e4")
    /** The small boot files (cubegm\, VERSION) and the rescue board file: the author's frozen "boot-v2.1.5" tag. */
    val PACK = ArcadiaFile("arcadia-hichip-boot-v2.1.5.zip", "$REL/boot-v2.1.5/arcadia-hichip-boot-v2.1.5.zip", 7_545_298L,
        "94dfd113497e69519d794246655180cea77e586f497fe93e12eb3a88e9c55be1")
    const val RESCUE_SHA = "39c32ffb787b16b76f9a76b99e8c6aecdcc6df85ceb5117221595c7133615c49"

    val creditsProgram = listOf("Project Arcadia (Mehul Jain, GPLv3)" to PAGE)
    val creditsBase = listOf(
        "NZEUS Deck (nzeuslab)" to "https://github.com/nzeuslab/nzeus-deck",
        "linux-hichip (SiarheiVolkau)" to "https://github.com/SiarheiVolkau/linux-hichip",
        "nano_j2me (lucinhu, MIT)" to "https://github.com/lucinhu/nano_j2me",
    )

    /** What the install needs from the boot zip. */
    class Pack(val applicationFrame: ByteArray, val logo: ByteArray, val advapi: ByteArray, val version: ByteArray, val rescueBoard: ByteArray)

    fun readPack(zip: File): Pack = ZipFile(zip).use { z ->
        fun get(n: String) = z.getEntry(n)?.let { e -> z.getInputStream(e).use { it.readBytes() } } ?: throw IOException("$n is missing from ${PACK.name}")
        Pack(get("cubegm/ApplicationFrame.dll"), get("cubegm/xgame-logo.bmp"), get("cubegm/advapi32.dll"),
            get("nzeus/VERSION"), get("rescue-board.scr"))
    }

    fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** Is this a device tree file (what cubegm\Bubbles.scr is), 64 B to 1 MB? Returns null, or why not. */
    fun boardProblem(b: ByteArray): String? = when {
        b.size < 64 || b.size > (1 shl 20) -> "the board file has a wrong size (${b.size} bytes)"
        b[0] != 0xD0.toByte() || b[1] != 0x0D.toByte() || b[2] != 0xFE.toByte() || b[3] != 0xED.toByte() -> "the board file is not a device tree"
        else -> null
    }

    /** Is this card a stock R36S/Arcadia one: a FAT32 with cubegm\advapi32.dll and cubegm\Bubbles.scr? Returns null, or why not. */
    fun stockProblem(fs: BootFs): String? = when {
        !fs.isFile("cubegm/advapi32.dll") -> "cubegm\\advapi32.dll is not on this card: it is not the console's own card"
        !fs.isFile("cubegm/Bubbles.scr") -> "cubegm\\Bubbles.scr is not on this card: it is not the console's own card"
        else -> null
    }

    // ------------------------------------------------------------------ a new card

    /** The FAT32 layout of a new card: partition at 1 MB, 16 KB clusters, data area on a cluster boundary. */
    class Layout(val start: Long, val count: Long, val reserved: Int, val fats: Int, val fatSize: Long, val spc: Int, val clusters: Long)

    fun layout(sizeBytes: Long): Layout {
        val start = 2048L; val spc = 32; val fats = 2
        var count = sizeBytes / 512 - start
        count -= count % 2048
        if (count > 0xFFFFFFFFL) throw IOException("this card is bigger than 2 TB, which FAT32 can't use")
        var reserved = 32L
        val fatSize = (count - reserved + (256L * spc + fats) / 2 - 1) / ((256L * spc + fats) / 2)
        reserved += (spc - ((start + reserved + fats * fatSize) % spc)) % spc
        val clusters = (count - reserved - fats * fatSize) / spc
        if (clusters < 65525) throw IOException("this card is too small")
        return Layout(start, count, reserved.toInt(), fats, fatSize, spc, clusters)
    }

    private fun le(b: ByteArray, o: Int, v: Long, n: Int) { for (i in 0 until n) b[o + i] = ((v shr (8 * i)) and 0xFF).toByte() }

    private fun dirEntry(name: String, attr: Int, cluster: Long): ByteArray {
        val e = ByteArray(32)
        name.toByteArray(Charsets.US_ASCII).copyInto(e)
        e[11] = attr.toByte()
        val c = java.util.Calendar.getInstance()
        val time = (c.get(java.util.Calendar.HOUR_OF_DAY) shl 11) or (c.get(java.util.Calendar.MINUTE) shl 5) or (c.get(java.util.Calendar.SECOND) / 2)
        val date = ((c.get(java.util.Calendar.YEAR) - 1980) shl 9) or ((c.get(java.util.Calendar.MONTH) + 1) shl 5) or c.get(java.util.Calendar.DAY_OF_MONTH)
        for (o in intArrayOf(14, 22)) le(e, o, time.toLong(), 2)
        for (o in intArrayOf(16, 18, 24)) le(e, o, date.toLong(), 2)
        le(e, 20, cluster shr 16, 2); le(e, 26, cluster and 0xFFFF, 2)
        return e
    }

    /**
     * ERASES the card and writes an empty R36S card: scrambled and flagged partition table (bytes 444-445 are 86 28
     * before scrambling: the bootloader's flag), FAT32 with an empty CUBEGM folder.
     */
    fun formatNewCard(raw: RawDisk) {
        if (raw.blockSize != 512) throw IOException("this card reader works with ${raw.blockSize}-byte blocks: only 512 is supported")
        val l = layout(raw.sizeBytes)
        val rnd = java.util.Random()
        val mbr = ByteArray(512)
        val sig = ByteArray(4); rnd.nextBytes(sig); sig.copyInto(mbr, 440)
        mbr[444] = 0x86.toByte(); mbr[445] = 0x28
        byteArrayOf(0x00, 0x20, 0x21, 0x00, 0x0C, 0xFE.toByte(), 0xFF.toByte(), 0xFF.toByte()).copyInto(mbr, 446)
        le(mbr, 454, l.start, 4); le(mbr, 458, l.count, 4)
        mbr[510] = 0x55; mbr[511] = 0xAA.toByte()
        val scrambled = Sector0.xor(mbr)

        val boot = ByteArray(512)
        byteArrayOf(0xEB.toByte(), 0x58, 0x90.toByte()).copyInto(boot)
        "MSDOS5.0".toByteArray(Charsets.US_ASCII).copyInto(boot, 3)
        le(boot, 11, 512, 2); boot[13] = l.spc.toByte(); le(boot, 14, l.reserved.toLong(), 2); boot[16] = l.fats.toByte()
        boot[21] = 0xF8.toByte(); le(boot, 24, 63, 2); le(boot, 26, 255, 2)
        le(boot, 28, l.start, 4); le(boot, 32, l.count, 4); le(boot, 36, l.fatSize, 4)
        le(boot, 44, 2, 4); le(boot, 48, 1, 2); le(boot, 50, 6, 2)
        boot[64] = 0x80.toByte(); boot[66] = 0x29
        val serial = ByteArray(4); rnd.nextBytes(serial); serial.copyInto(boot, 67)
        "EVM64      FAT32   ".toByteArray(Charsets.US_ASCII).copyInto(boot, 71)
        boot[510] = 0x55; boot[511] = 0xAA.toByte()
        val info = ByteArray(512)
        le(info, 0, 0x41615252, 4); le(info, 484, 0x61417272, 4); le(info, 488, l.clusters - 2, 4); le(info, 492, 4, 4); le(info, 508, 0xAA550000L, 4)
        val fat = ByteArray(512)
        le(fat, 0, 0x0FFFFFF8, 4); le(fat, 4, 0x0FFFFFFF, 4); le(fat, 8, 0x0FFFFFFF, 4); le(fat, 12, 0x0FFFFFFF, 4)
        val clusterBytes = l.spc * 512
        val root = ByteArray(clusterBytes); dirEntry("CUBEGM     ", 0x10, 3).copyInto(root)
        val cubegm = ByteArray(clusterBytes)
        dirEntry(".          ", 0x10, 3).copyInto(cubegm); dirEntry("..         ", 0x10, 0).copyInto(cubegm, 32)

        val p = l.start * 512
        val fatAt = p + l.reserved * 512L
        val dataAt = fatAt + l.fats * l.fatSize * 512
        // wipe from sector 0 to the end of the two folders, 1 MB at a time
        val end = dataAt + 2L * clusterBytes
        val zero = ByteArray(1 shl 20)
        var pos = 0L
        while (pos < end) {
            val n = minOf(zero.size.toLong(), end - pos).let { ((it + 511) / 512 * 512).toInt() }
            raw.writeAligned(pos, ByteBuffer.wrap(zero, 0, n)); pos += n
        }
        val writes = listOf(0L to scrambled, p to boot, p + 512 to info, p + 6 * 512 to boot, p + 7 * 512 to info,
            fatAt to fat, fatAt + l.fatSize * 512 to fat, dataAt to root, dataAt + clusterBytes to cubegm)
        for ((o, d) in writes) raw.writeAligned(o, ByteBuffer.wrap(d))
        raw.sync()
        for ((o, d) in writes) {
            val back = ByteBuffer.allocate(d.size); raw.readAligned(o, back)
            if (!back.array().contentEquals(d)) throw IOException("the new card read back differently: it may be failing or fake. Try another card.")
        }
    }

    // ------------------------------------------------------------------ the files

    class Job(
        val pack: Pack,
        val nzrootGz: File,
        val nzdata: File?,
        /** The console's board file, for a new card. */
        val board: ByteArray?,
        val newCard: Boolean,
        val rescue: Boolean,
        /** What the files must be: the author's figures (a test uses stand-ins). */
        val nzrootSize: Long = NZROOT_SIZE,
        val nzrootSha: String = NZROOT_SHA,
        val nzdataSha: String = NZDATA.sha256,
    )

    /** Bytes the card needs for [job], with the author's 100 MB margin. */
    fun needed(job: Job) = job.nzrootSize + (job.nzdata?.length() ?: 0L) + job.pack.advapi.size + job.pack.logo.size + (100L shl 20)

    private fun check(name: String, got: String, want: String) {
        if (got != want) throw IOException("$name does not match the SHA-256 Project Arcadia published: the file is damaged")
    }

    private fun streamFile(fs: BootFs, path: String, size: Long, input: InputStream, want: String, base: Long, total: Long, progress: (Long, Long) -> Unit) {
        val md = MessageDigest.getInstance("SHA-256")
        var done = 0L
        val counting = object : InputStream() {
            val src = DigestInputStream(input, md)
            override fun read(): Int = src.read().also { if (it >= 0) done++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int = src.read(b, off, len).also {
                if (it > 0) { done += it; progress(base + done, total) }
            }
        }
        fs.writeStream(path, size, counting)
        check(path, md.digest().joinToString("") { "%02x".format(it) }, want)
    }

    /** Copies Project Arcadia onto the open card. nzeus\VERSION goes last, so a cut-short copy is not taken for an install. */
    fun install(fs: BootFs, job: Job, progress: (Long, Long) -> Unit = { _, _ -> }, log: (String) -> Unit = {}) {
        val total = job.nzrootSize + (job.nzdata?.length() ?: 0L) + 1
        fs.freeBytes?.let { free ->
            // an existing nzroot.img is replaced, so its size counts as free
            val reuse = if (fs.isFile("nzeus/nzroot.img")) job.nzrootSize else 0L
            if (free + reuse < needed(job)) throw IOException("Not enough free space: ${needed(job) shr 20} MB are needed, ${(free + reuse) shr 20} MB are free. Free some space (for example delete games) and try again.")
        }
        if (!job.newCard) {
            stockProblem(fs)?.let { throw IOException(it) }
            saveStockFiles(fs, job.pack)
        }
        log("cubegm")
        fs.write("cubegm/ApplicationFrame.dll", job.pack.applicationFrame)
        fs.write("cubegm/xgame-logo.bmp", job.pack.logo)
        fs.write("cubegm/advapi32.dll", job.pack.advapi)
        if (job.newCard) {
            val board = job.board ?: throw IOException("No board file for the new card")
            boardProblem(board)?.let { throw IOException(it) }
            fs.write("cubegm/Bubbles.scr", board)
            fs.write("nzeus/new-card", ByteArray(0))
            if (job.rescue) fs.write("nzeus/rescue-card", ByteArray(0))
        }
        log("nzroot.img")
        GZIPInputStream(job.nzrootGz.inputStream().buffered(1 shl 20), 1 shl 16).use {
            streamFile(fs, "nzeus/nzroot.img", job.nzrootSize, it, job.nzrootSha, 0, total, progress)
        }
        if (job.nzdata != null) {
            log("nzdata.img")
            job.nzdata.inputStream().buffered(1 shl 20).use {
                streamFile(fs, "nzeus/nzdata.img", job.nzdata.length(), it, job.nzdataSha, job.nzrootSize, total, progress)
            }
        }
        fs.write("nzeus/VERSION", job.pack.version)
        progress(total, total)
        // the small files are read back
        for ((p, d) in listOf("cubegm/ApplicationFrame.dll" to job.pack.applicationFrame, "cubegm/xgame-logo.bmp" to job.pack.logo,
            "cubegm/advapi32.dll" to job.pack.advapi, "nzeus/VERSION" to job.pack.version)) {
            if (!fs.read(p).contentEquals(d)) throw IOException("$p reads back differently from what was written")
        }
    }

    private fun appendLog(fs: BootFs, text: String) {
        val old = if (fs.isFile("nzeus/install-log.txt")) fs.readText("nzeus/install-log.txt") else ""
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        fs.write("nzeus/install-log.txt", (old + stamp + " " + text + "\n").toByteArray())
    }

    /**
     * Keeps the console's own boot files once in nzeus\backup (never Arcadia's own files as "stock": nobody could give
     * the maker's back), with a SHA256SUMS list. The start-up picture is kept too, while the card still has the console's.
     */
    private fun saveStockFiles(fs: BootFs, pack: Pack) {
        if (fs.isFile("nzeus/new-card")) return // a new card never had the console's system
        val names = listOf("advapi32.dll", "ApplicationFrame.dll")
        val have = names.filter { fs.isFile("nzeus/backup/$it") }
        if (have.isEmpty()) {
            val left = listOf("VERSION", "nzroot.img", "nzdata.img", "install-log.txt").any { fs.isFile("nzeus/$it") }
            if (left || sha256(fs.read("cubegm/advapi32.dll")) == sha256(pack.advapi))
                throw IOException("This card already has Project Arcadia on it, but the saved stock files (nzeus\\backup) are missing, so they can't be saved again. Nothing was changed.")
            for (n in names) {
                if (!fs.isFile("cubegm/$n")) throw IOException("cubegm\\$n is not on this card: it is not the console's own card")
                fs.write("nzeus/backup/$n", fs.read("cubegm/$n"))
            }
            appendLog(fs, "saved the stock advapi32.dll and ApplicationFrame.dll to nzeus\\backup")
        } else if (have.size != 2) throw IOException("Only part of the saved stock files is on this card (nzeus\\backup). Nothing was changed.")
        if (!fs.isFile("nzeus/backup/SHA256SUMS"))
            fs.write("nzeus/backup/SHA256SUMS", names.joinToString("") { sha256(fs.read("nzeus/backup/$it")) + "  " + it + "\n" }.toByteArray())
        if (!fs.isFile("nzeus/backup/xgame-logo.bmp") && fs.isFile("cubegm/xgame-logo.bmp")) {
            val logo = fs.read("cubegm/xgame-logo.bmp")
            if (sha256(logo) != sha256(pack.logo)) {
                fs.write("nzeus/backup/xgame-logo.bmp", logo)
                fs.write("nzeus/backup/SHA256SUMS", (fs.readText("nzeus/backup/SHA256SUMS") + sha256(logo) + "  xgame-logo.bmp\n").toByteArray())
                appendLog(fs, "saved the stock start-up picture (xgame-logo.bmp) to nzeus\\backup")
            }
        }
    }

    // ------------------------------------------------------------------ tools for a card that has Arcadia

    val GAME_SYSTEMS = listOf("psx", "nes", "gb", "gbc", "gba", "snes", "megadrive", "mastersystem", "gamegear", "sg1000")

    fun isArcadia(fs: BootFs) = fs.isFile("nzeus/VERSION") || fs.isFile("nzeus/nzroot.img")

    /** Updates only nzeus\nzroot.img and VERSION: the games, saves, settings and the backup stay. */
    fun update(fs: BootFs, job: Job, progress: (Long, Long) -> Unit = { _, _ -> }, log: (String) -> Unit = {}) {
        if (!isArcadia(fs)) throw IOException("This card has no Project Arcadia on it (nzeus\\VERSION is missing): install it first")
        val need = job.nzrootSize + (100L shl 20)
        fs.freeBytes?.let { free ->
            val reuse = if (fs.isFile("nzeus/nzroot.img")) job.nzrootSize else 0L
            if (free + reuse < need) throw IOException("Not enough free space: ${need shr 20} MB are needed, ${(free + reuse) shr 20} MB are free. Free some space and try again.")
        }
        fs.delete("nzeus/VERSION") // goes back last: a cut-short update is not taken for a finished one
        log("nzroot.img")
        GZIPInputStream(job.nzrootGz.inputStream().buffered(1 shl 20), 1 shl 16).use {
            streamFile(fs, "nzeus/nzroot.img", job.nzrootSize, it, job.nzrootSha, 0, job.nzrootSize + 1, progress)
        }
        fs.write("nzeus/VERSION", job.pack.version)
        appendLog(fs, "updated Project Arcadia (nzroot.img and VERSION only)")
        progress(job.nzrootSize + 1, job.nzrootSize + 1)
    }

    /** Why this card can't go back to the console's own system, or null when it can. */
    fun noStockReason(fs: BootFs): String? = when {
        fs.isFile("nzeus/rescue-card") -> "This card was made without the console's original card, so the console's own system was never on it. There is no stock system to go back to: this card is Project Arcadia only. Nothing was changed."
        fs.isFile("nzeus/new-card") -> "This card was set up as a new card, so the console's own system was never on it. Use your original card for that. Nothing was changed."
        else -> null
    }

    /** Puts the console's own boot files back from nzeus\backup, and takes Arcadia's system off (its data stays unless [deleteData]). */
    fun restoreStock(fs: BootFs, deleteData: Boolean) {
        noStockReason(fs)?.let { throw IOException(it) }
        if (!fs.isFile("nzeus/backup/SHA256SUMS")) throw IOException("No Project Arcadia backup on this card (nzeus\\backup), so there is nothing to put back.")
        for (line in fs.readText("nzeus/backup/SHA256SUMS").lines().filter { it.isNotBlank() }) {
            val parts = line.trim().split(Regex("\\s+"), 2)
            val n = parts.getOrNull(1) ?: continue
            if (!fs.isFile("nzeus/backup/$n") || sha256(fs.read("nzeus/backup/$n")) != parts[0].lowercase())
                throw IOException("the saved $n is damaged. Nothing was changed.")
        }
        val names = mutableListOf("ApplicationFrame.dll", "advapi32.dll")
        if (fs.isFile("nzeus/backup/xgame-logo.bmp")) names += "xgame-logo.bmp"
        for (n in names) if (!fs.isFile("nzeus/backup/$n")) throw IOException("the saved $n is missing. Nothing was changed.")
        for (n in names) fs.write("cubegm/$n", fs.read("nzeus/backup/$n"))
        for (f in listOf("nzeus/VERSION", "nzeus/nzroot.img")) if (fs.isFile(f)) fs.delete(f)
        if (deleteData && fs.isFile("nzeus/nzdata.img")) fs.delete("nzeus/nzdata.img")
        appendLog(fs, "uninstalled Project Arcadia: stock boot files back" + if (deleteData) ", data deleted" else ", data kept in nzeus\\nzdata.img")
    }

    /** The log files Arcadia leaves on the card, for a bug report. */
    fun collectLogs(fs: BootFs): List<Pair<String, ByteArray>> =
        listOf("boot-log.txt", "boot-log-previous.txt", "install-log.txt", "VERSION").filter { fs.isFile("nzeus/$it") }.map { it to fs.read("nzeus/$it") }

    /** Copies one game to nzeus\games\roms\<system>. False when a file of that name and size is already there. */
    fun addGame(fs: BootFs, system: String, name: String, size: Long, input: InputStream): Boolean {
        require(system in GAME_SYSTEMS) { "unknown system $system" }
        val clean = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val path = "nzeus/games/roms/$system/$clean"
        if (fs.isFile(path) && fs.fileSize(path) == size) return false
        if (size == 0L) fs.write(path, ByteArray(0)) else fs.writeStream(path, size, input)
        return true
    }

    /** Libretro Thumbnails repositories by game system, and the ROM extensions looked at. */
    val COVER_REPOS = mapOf("gba" to "Nintendo_-_Game_Boy_Advance", "gbc" to "Nintendo_-_Game_Boy_Color", "gb" to "Nintendo_-_Game_Boy",
        "nes" to "Nintendo_-_Nintendo_Entertainment_System", "snes" to "Nintendo_-_Super_Nintendo_Entertainment_System",
        "megadrive" to "Sega_-_Mega_Drive_-_Genesis", "psx" to "Sony_-_PlayStation")
    val ROM_EXTS = setOf("gba", "gbc", "gb", "nes", "sfc", "smc", "md", "bin", "gen", "chd", "pbp", "cue", "iso", "zip")

    fun coverUrl(repo: String, name: String) =
        "https://raw.githubusercontent.com/libretro-thumbnails/$repo/master/Named_Boxarts/" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20") + ".png"

    /** The names a game's box art may have in Libretro Thumbnails, best first (the author's rules). */
    fun coverCandidates(stem: String): List<String> {
        val ic = RegexOption.IGNORE_CASE
        val out = LinkedHashSet<String>()
        val safe = stem.replace(Regex("[&*/:\"<>?\\\\|]"), "_")
        out += safe
        val noNum = safe.replace(Regex("^\\d+\\s*-\\s*"), "").replace(Regex("^\\[[^\\]]+\\][_\\s-]*"), "").trim()
        val noNumSp = noNum.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        if (noNum != safe) out += noNum
        if (noNumSp.isNotEmpty() && noNumSp != noNum) {
            val ti = noNumSp.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            out += noNumSp; out += "$ti (USA)"; out += "$ti (USA, Europe)"; out += "$ti (Europe)"; out += "$ti (Japan)"
        }
        val clean = noNum.replace(Regex("\\s*\\([^)]*\\)\\s*"), " ").replace(Regex("\\s+"), " ").trim()
        if (clean.isNotEmpty() && clean != noNum) { out += "$clean (USA)"; out += "$clean (USA, Europe)"; out += "$clean (USA, Australia)" }
        val squash = clean.replace("Fire Red", "FireRed", true).replace("Leaf Green", "LeafGreen", true)
        if (squash != clean) { out += "$squash (USA)"; out += "$squash (USA, Europe)"; out += "$squash Version (USA)"; out += "$squash Version (USA, Europe)" }
        if (Regex("Fire\\s*Red", ic).containsMatchIn(clean)) { out += "Pokemon - FireRed Version (USA)"; out += "Pokemon - FireRed Version (USA, Europe)" }
        if (Regex("Pokemon - Yellow", ic).containsMatchIn(clean)) {
            out += "Pokemon - Yellow Version - Special Pikachu Edition (USA, Europe) (CGB+SGB Enhanced)"
            out += "Pokemon - Yellow Version - Special Pikachu Edition (USA, Europe) (GBC,SGB Enhanced)"
        }
        return out.toList()
    }

    /** A short report on a card: what is on it, and whether it can be written (a locked card or reader refuses). */
    fun checkCard(fs: BootFs, raw: RawDisk): List<String> {
        val out = ArrayList<String>()
        out += "Card: ${raw.sizeBytes / 1_000_000} MB, ${raw.blockSize}-byte blocks"
        val plain = Sector0.auto(raw)
        val scrambled = plain !== raw
        val sec = ByteBuffer.allocate(maxOf(512, raw.blockSize)).also { plain.readAligned(0, it) }
        val flag = sec.get(444).toInt() and 0xff == 0x86 && sec.get(445).toInt() and 0xff == 0x28
        out += "Sector 0: " + (if (scrambled) "scrambled like a console's own card" else "plain") + (if (flag) ", console flag present" else ", console flag missing")
        com.jason3x.r36sinstaller.usb.PartitionTable.read(plain).forEach { out += "Partition ${it.index}: type ${it.type}, starts at ${it.startBytes shr 20} MB, ${it.lengthBytes shr 20} MB" }
        out += "Folder cubegm: " + if (fs.isDir("cubegm")) "found" else "missing (not a console card)"
        out += "Project Arcadia: " + if (isArcadia(fs)) "installed" + (if (fs.isFile("nzeus/VERSION")) " (version " + fs.readText("nzeus/VERSION").trim() + ")" else "") else "not installed"
        out += "Console's own boot files saved (nzeus\\backup): " + if (fs.isFile("nzeus/backup/SHA256SUMS")) "yes" else "no"
        fs.freeBytes?.let { out += "Free space: ${it shr 20} MB" }
        val probe = ByteArray(4096) { (it * 7).toByte() }
        try {
            fs.write("nzeus/.write-test", probe)
            val ok = fs.read("nzeus/.write-test").contentEquals(probe)
            fs.delete("nzeus/.write-test")
            out += if (ok) "Writing: works" else "Writing: what was written reads back differently. The card or the reader may be failing."
        } catch (e: Exception) {
            out += "Writing: FAILED (${e.message}). Check the lock slider of the SD adapter, try another reader, or the card may be at the end of its life."
        }
        return out
    }
}
