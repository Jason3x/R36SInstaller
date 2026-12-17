package com.jason3x.r36sinstaller.desktop

import com.jason3x.r36sinstaller.data.ImageReader
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.Properties

/**
 * Writes an image to a disk (or, for tests, to a plain file) and reads it back to check it.
 * Runs in the elevated helper process: opening a physical disk needs administrator rights.
 */
object DiskWriter {
    /** Where the helper's log lines go (set by the helper; silent otherwise). */
    @Volatile var logger: (String) -> Unit = {}

    /**
     * Ways to name [path] for opening, best first. Java turns `\\.\PhysicalDrive1` into `\\.\PhysicalDrive1\`
     * (a volume root), which Windows answers "no known file system": the spellings below keep the
     * path from ending at the device name. Other systems and plain files: the path as it is.
     */
    fun deviceCandidates(path: String): List<String> {
        val m = Regex("""^\\\\[.?]\\PhysicalDrive(\d+)$""", RegexOption.IGNORE_CASE).find(path) ?: return listOf(path)
        val n = m.groupValues[1]
        return listOf("\\\\.\\GLOBALROOT\\Device\\Harddisk$n\\Partition0", "\\\\?\\PhysicalDrive$n", path)
    }

    /** Opens an existing disk or file; tries each spelling of the name and logs the ones that fail. */
    private fun openDevice(path: String, vararg opts: StandardOpenOption): FileChannel {
        var last: Exception? = null
        for (c in deviceCandidates(path)) {
            try { return FileChannel.open(java.nio.file.Paths.get(c), *opts).also { logger("opened $c") } }
            catch (e: Exception) { logger("cannot open $c: ${e.message}"); last = e }
        }
        throw last ?: IOException("Cannot open $path")
    }

    /** Reads [len] bytes at [pos] of the disk (both multiples of the sector size). */
    fun readRegion(path: String, pos: Long, len: Int): ByteArray {
        val b = ByteArray(len)
        openDevice(path, StandardOpenOption.READ).use { ch ->
            ch.position(pos)
            val bb = ByteBuffer.wrap(b)
            while (bb.hasRemaining()) if (ch.read(bb) < 0) break
        }
        return b
    }

    fun writeRegion(path: String, pos: Long, data: ByteArray) {
        openDevice(path, StandardOpenOption.WRITE).use { ch ->
            ch.position(pos)
            val bb = ByteBuffer.wrap(data)
            while (bb.hasRemaining()) ch.write(bb)
            runCatching { ch.force(true) }
        }
    }

    const val SECTOR = 4096          // padded to this: a multiple of every sector size in use
    private const val BUF = 4 shl 20

    /** [onProgress] gets the phase ("write" / "verify"), compressed bytes read and their total. */
    fun write(files: List<File>, name: String, device: File, verify: Boolean, cancelled: () -> Boolean, onProgress: (String, Long, Long) -> Unit): Long {
        var written = 0L
        ImageReader.open(files, name).use { img ->
            // FileChannel opens an existing file or device; RandomAccessFile "rw" asks Windows to create it
            // when missing, which it refuses for \\.\PhysicalDriveN ("Paramètre incorrect")
            var out = openDevice(device.path, StandardOpenOption.WRITE)
            try {
                val buf = ByteArray(BUF)
                while (true) {
                    if (cancelled()) throw IOException("CANCELLED")
                    var n = fill(img.stream, buf)
                    if (n <= 0) break
                    val last = n < buf.size
                    var len = n
                    if (len % SECTOR != 0) { len = (len + SECTOR - 1) / SECTOR * SECTOR; java.util.Arrays.fill(buf, n, len, 0) }
                    // Right after the disk was cleared Windows can still answer "device not ready" for a moment:
                    // the first block is tried again, with the device reopened, for up to about 40 seconds
                    var tries = 0
                    while (true) {
                        val bb = ByteBuffer.wrap(buf, 0, len)
                        try { while (bb.hasRemaining()) out.write(bb); break }
                        catch (e: IOException) {
                            if (written != 0L || device.isFile || ++tries > 40 || cancelled()) throw e
                            logger("first block refused (${e.message}), try $tries of 40")
                            runCatching { out.close() }
                            Thread.sleep(1000)
                            out = openDevice(device.path, StandardOpenOption.WRITE)
                        }
                    }
                    written += n
                    onProgress("write", img.compressedRead, img.compressedTotal)
                    if (last) break
                }
                runCatching { out.force(true) }
            } finally { runCatching { out.close() } }
        }
        onProgress("write", 1, 1)
        if (verify) verify(files, name, device, written, cancelled, onProgress)
        return written
    }

    internal fun verify(files: List<File>, name: String, device: File, expected: Long, cancelled: () -> Boolean, onProgress: (String, Long, Long) -> Unit) {
        ImageReader.open(files, name).use { img ->
            openDevice(device.path, StandardOpenOption.READ).use { dev ->
                val a = ByteArray(BUF); val b = ByteArray(BUF)
                var pos = 0L
                while (pos < expected) {
                    if (cancelled()) throw IOException("CANCELLED")
                    val want = minOf(BUF.toLong(), expected - pos).toInt()
                    val n = fill(img.stream, a, want)
                    if (n <= 0) throw IOException("The image ended early while checking")
                    // The device is read in whole sectors
                    val padded = (n + SECTOR - 1) / SECTOR * SECTOR
                    dev.position(pos)
                    val bb = ByteBuffer.wrap(b, 0, padded)
                    while (bb.hasRemaining()) if (dev.read(bb) < 0) throw IOException("The card ended early while checking")
                    for (i in 0 until n) if (a[i] != b[i]) throw IOException("VERIFY_FAILED at byte ${pos + i}")
                    pos += n
                    onProgress("verify", img.compressedRead, img.compressedTotal)
                }
            }
        }
        onProgress("verify", 1, 1)
    }

    /** Reads up to [max] bytes, looping until the buffer is full or the stream ends. */
    private fun fill(s: java.io.InputStream, buf: ByteArray, max: Int = buf.size): Int {
        var n = 0
        while (n < max) { val r = s.read(buf, n, max - n); if (r < 0) break; n += r }
        return n
    }
}

/** What the GUI hands the elevated helper (a properties file, so no quoting problems on any OS). */
data class WriteJob(val files: List<File>, val name: String, val disk: Disk, val verify: Boolean, val progress: File, val cancel: File) {
    fun save(f: File) {
        val p = Properties()
        p["count"] = files.size.toString()
        files.forEachIndexed { i, x -> p["file.$i"] = x.absolutePath }
        p["name"] = name; p["id"] = disk.id; p["path"] = disk.path; p["label"] = disk.label; p["size"] = disk.size.toString()
        p["verify"] = verify.toString(); p["progress"] = progress.absolutePath; p["cancel"] = cancel.absolutePath
        f.outputStream().use { p.store(it, null) }
    }
    companion object {
        fun load(f: File): WriteJob {
            val p = Properties().also { pr -> f.inputStream().use { pr.load(it) } }
            return WriteJob(
                (0 until p.getProperty("count").toInt()).map { File(p.getProperty("file.$it")) }, p.getProperty("name"),
                Disk(p.getProperty("id"), p.getProperty("path"), p.getProperty("label"), p.getProperty("size").toLong()),
                p.getProperty("verify").toBoolean(), File(p.getProperty("progress")), File(p.getProperty("cancel")),
            )
        }
    }
}

/**
 * The elevated process: `java -cp ... WriterHelper job.properties`. It writes "phase|done|total" lines to the
 * progress file, then "DONE" or "ERROR|message". Before touching anything it checks the target is still one
 * of the disks [Disks.list] offers (a USB / SD disk that is not the system disk).
 */
object WriterHelper {
    @JvmStatic
    fun main(args: Array<String>) {
        val job = WriteJob.load(File(args[0]))
        val progress = job.progress
        val logFile = File(progress.parentFile, "helper.log")
        fun log(s: String) { runCatching { logFile.appendText("${java.time.LocalTime.now()} $s\n") } }
        DiskWriter.logger = ::log
        runCatching { logFile.delete() }
        log("helper started: ${job.disk.path} (${job.disk.size} bytes), image ${job.name}, verify=${job.verify}; user=${System.getProperty("user.name")}")
        fun report(s: String) { runCatching { val t = File(progress.path + ".tmp"); t.writeText(s); t.renameTo(progress).also { if (!it) progress.writeText(s) } } }
        try {
            // Tests write to a plain file instead of a disk
            val testFile = System.getProperty("r36.testFileDevice") == "true"
            if (!testFile) {
                report("prepare|0|0")
                log("checking the target against the disk list")
                val listed = Disks.list().firstOrNull { it.path == job.disk.path && it.size == job.disk.size }
                    ?: throw IOException("The target is not a removable disk any more: ${job.disk.path}")
                log("target ok, releasing its volumes")
                prepare(listed, ::log)
                log("volumes released")
            }
            val dev = File(job.disk.path)
            var first = true
            DiskWriter.write(job.files, job.name, dev, job.verify, { job.cancel.exists() }) { phase, d, t ->
                if (first) { first = false; log("first block written") }
                report("$phase|$d|$t")
            }
            log("write and check finished")
            // What the image wrote at the start (partition table) and end of the card, to see if the OS changes it afterwards
            val head = 64 * 1024
            val tailPos = job.disk.size - head
            val before = if (testFile) null else runCatching { DiskWriter.readRegion(job.disk.path, 0, head) to DiskWriter.readRegion(job.disk.path, tailPos, head) }.getOrNull()
            // Looks at both ends of the card and says if the system changed them since the write
            fun check(label: String): Boolean {
                if (before == null) return true
                return runCatching {
                    val h2 = DiskWriter.readRegion(job.disk.path, 0, head)
                    val t2 = DiskWriter.readRegion(job.disk.path, tailPos, head)
                    val hs = h2.contentEquals(before.first); val ts = t2.contentEquals(before.second)
                    log("$label: start of the card " + (if (hs) "same" else "CHANGED by the system") + ", end of the card " + (if (ts) "same" else "CHANGED by the system"))
                    hs && ts
                }.getOrElse { log("could not compare ($label): ${it.message}"); true }
            }
            if (!testFile) finish(job.disk) { check(it) }
            if (before != null && !check("final check")) runCatching {
                // The system touched the partition table or the end of the card: put back exactly what the image wrote
                DiskWriter.writeRegion(job.disk.path, 0, before.first)
                DiskWriter.writeRegion(job.disk.path, tailPos, before.second)
                log("start and end of the card restored to the bytes written from the image")
                check("after the restore")
            }.onFailure { log("could not restore the partition table: ${it.message}") }
            log("done")
            report("DONE")
        } catch (e: Exception) {
            log("ERROR " + e.stackTraceToString())
            report("ERROR|" + (e.message ?: e.toString()).replace('\n', ' '))
            System.exit(1)
        }
    }

    private fun sha(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }.take(12)

    /** Lets go of the volumes of the disk, so the OS lets the raw writes through. */
    private fun prepare(d: Disk, log: (String) -> Unit) {
        when (HostOs.current) {
            HostOs.WINDOWS -> {
                val n = d.id.removePrefix("Disk ").trim().toInt()
                // Clear-Disk drops the partition table and the volumes; diskpart is the second try
                val (c1, o1) = runFull("powershell", "-NoProfile", "-NonInteractive", "-Command",
                    "Set-Disk -Number $n -IsOffline \$false -ErrorAction SilentlyContinue; " +
                        "Clear-Disk -Number $n -RemoveData -RemoveOEM -Confirm:\$false -ErrorAction Stop", timeoutSec = 90)
                log("Clear-Disk exit $c1: ${o1.trim().take(400)}")
                // The disk is rescanned after the clean: wait until it is online and answers before writing
                var ready = false
                for (i in 1..30) {
                    val st = run("powershell", "-NoProfile", "-NonInteractive", "-Command",
                        "Set-Disk -Number $n -IsOffline \$false -ErrorAction SilentlyContinue; (Get-Disk -Number $n).IsOffline", timeoutSec = 30)?.trim()
                    if (st.equals("False", true)) { ready = true; break }
                    Thread.sleep(1000)
                }
                log("disk online after the clean: $ready")
                Thread.sleep(2000)
                if (c1 != 0) {
                    val script = File.createTempFile("r36diskpart", ".txt").apply { writeText("select disk $n\r\nclean\r\n"); deleteOnExit() }
                    val (c2, o2) = runFull("diskpart", "/s", script.absolutePath, timeoutSec = 60)
                    log("diskpart exit $c2: ${o2.trim().take(400)}")
                    // Not fatal: a disk with no volumes can be written anyway, and a real refusal shows when writing
                }
            }
            HostOs.MAC -> if (run("diskutil", "unmountDisk", "force", d.path.removePrefix("/dev/r"), timeoutSec = 60) == null) throw IOException("diskutil could not unmount ${d.id}")
            HostOs.LINUX -> run("sh", "-c", "umount ${d.path}* 2>/dev/null; true")
        }
    }

    private fun finish(d: Disk, check: (String) -> Unit = {}) {
        when (HostOs.current) {
            HostOs.WINDOWS -> {
                val n = d.id.removePrefix("Disk ").trim().toInt()
                run("powershell", "-NoProfile", "-NonInteractive", "-Command", "Update-HostStorageCache; Update-Disk -Number $n", timeoutSec = 60)
                check("after the disk rescan")
                run("powershell", "-NoProfile", "-NonInteractive", "-Command",
                    "Get-Partition -DiskNumber $n | Where-Object { -not \$_.DriveLetter -and \$_.Type -ne 'Reserved' -and \$_.Size -gt 1MB } | Select-Object -First 1 | Add-PartitionAccessPath -AssignDriveLetter", timeoutSec = 60)
                check("after the drive letter")
            }
            HostOs.MAC -> Unit // the GUI mounts it as the user, so the user can write to it
            HostOs.LINUX -> run("sh", "-c", "sync; partprobe ${d.path} 2>/dev/null; true")
        }
    }
}
