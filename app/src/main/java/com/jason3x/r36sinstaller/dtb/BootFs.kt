package com.jason3x.r36sinstaller.dtb

import com.jason3x.r36sinstaller.usb.CachedRawDisk
import com.jason3x.r36sinstaller.usb.PartitionDevice
import com.jason3x.r36sinstaller.usb.PartitionTable
import com.jason3x.r36sinstaller.usb.RawDisk
import de.waldheinz.fs.FileSystem
import de.waldheinz.fs.FileSystemFactory
import de.waldheinz.fs.FsDirectory
import de.waldheinz.fs.FsDirectoryEntry
import java.io.IOException
import java.nio.ByteBuffer

/**
 * The card's boot partition (FAT12/16/32), with paths like "consoles/r36h/boot.ini".
 * Names are matched without regard to case, as FAT does.
 *
 * [FatBootFs] reads the partition itself from a raw disk (Android, through USB). The desktop app
 * uses a folder instead: the card's boot partition as the operating system mounted it.
 */
interface BootFs : AutoCloseable {
    val partitionIndex: Int
    /**
     * Runs [block] (many writes) and saves the FAT and the folders only now and then instead of after every file:
     * on a big card each save rewrites the whole FAT, which made a backup of hundreds of files take hours.
     */
    fun <T> batch(block: () -> T): T = block()
    /** The partition's name (volume label), e.g. "R36SBOOT" on a ZyperOS card. */
    val label: String?

    fun exists(path: String): Boolean
    fun isDir(path: String): Boolean
    fun isFile(path: String): Boolean
    /** Names in a folder, "." and ".." left out. */
    fun list(path: String = ""): List<String>
    fun listDirs(path: String = ""): List<String>
    fun listFiles(path: String = ""): List<String>
    fun read(path: String): ByteArray
    /** The file's length. */
    fun fileSize(path: String): Long = read(path).size.toLong()
    /** The file as a stream, for files too big for the memory. */
    fun openRead(path: String): java.io.InputStream = read(path).inputStream()
    fun readText(path: String) = String(read(path), Charsets.UTF_8)
    fun write(path: String, data: ByteArray)
    /** Writes [size] bytes read from [input]; the card's FAT version does it by pieces, for files too big for the memory. */
    fun writeStream(path: String, size: Long, input: java.io.InputStream) = write(path, input.readBytes())
    fun writeText(path: String, text: String) = write(path, text.toByteArray(Charsets.UTF_8))
    /** Free bytes on the card, or null when not known. */
    val freeBytes: Long? get() = null
    fun delete(path: String)
    fun copyFile(src: String, dst: String) = write(dst, read(src))

    /** Copies a folder's content into [dst] (merged, files replaced). */
    fun copyDirContents(src: String, dst: String, skip: (String) -> Boolean = { false }) {
        for (name in list(src)) {
            if (skip(name)) continue
            val s = BootFs.join(src, name)
            val d = BootFs.join(dst, name)
            if (isDir(s)) copyDirContents(s, d) else copyFile(s, d)
        }
    }

    /** Removes every file or folder a write cut short left damaged. Returns the paths removed. */
    fun repairDamaged(): List<String>
    /** Removes [path] if it is a damaged file. Returns true if it was removed. */
    fun dropIfDamaged(path: String): Boolean
    fun flush()

    companion object {
        fun join(a: String, b: String) = if (a.isEmpty()) b else "$a/$b"

        /** Opens the first FAT partition of [raw] (the boot partition of every system here). */
        fun open(raw: RawDisk): BootFs = FatBootFs.open(raw)
    }
}

/** A file whose first cluster the FAT says is free: left by a write that was cut short. Its content is gone. */
class DamagedFile(path: String) : IOException("$path is damaged (its clusters are free)")

/** A FAT partition read straight from a raw disk. */
class FatBootFs(
    private val fs: FileSystem,
    override val partitionIndex: Int,
    private val disk: RawDisk? = null,
    private val device: de.waldheinz.fs.BlockDevice? = null,
) : BootFs {

    private var batchDepth = 0
    private var unsaved = 0L

    override fun <T> batch(block: () -> T): T {
        batchDepth++
        val r = try { block() } finally { batchDepth-- }
        if (batchDepth == 0) { unsaved = 0; fs.flush() }
        return r
    }

    /** Saves the FAT and [parent] now, or later when inside [batch] (every 128 MB, and at its end). */
    private fun saved(parent: FsDirectory, bytes: Long) {
        if (batchDepth > 0) {
            unsaved += bytes
            if (unsaved < (128L shl 20)) return
            unsaved = 0
        }
        fs.flush()
        parent.flush()
    }

    /** For folders fat32-lib refuses (two names differing only by case): read them ourselves. */
    private val raw: RawFat? by lazy { device?.let { runCatching { RawFat(it) }.getOrNull() } }

    private inline fun <T> orRaw(lib: () -> T, fallback: (RawFat) -> T): T = try {
        lib()
    } catch (e: DamagedFile) {
        throw e
    } catch (e: IllegalArgumentException) {
        // fat32-lib's "cluster N is free": say what it means
        if (e.message?.contains("is free") == true) throw DamagedFile("a file or folder (" + e.message + ")")
        fallback(raw ?: throw e)
    } catch (e: Exception) {
        fallback(raw ?: throw e)
    }

    private val root: FsDirectory get() = fs.root
    override val freeBytes: Long? get() = runCatching { fs.freeSpace }.getOrNull()

    private fun split(path: String) = path.split('/').filter { it.isNotEmpty() }

    private fun dir(path: String, create: Boolean = false): FsDirectory? {
        var d = root
        for (part in split(path)) {
            var e = d.getEntry(part)
            // A folder left by a cut-short write can point at clusters the FAT says are free: it has no content
            // to keep. Reading treats it as missing; writing replaces it.
            if (e != null && e.isDirectory && runCatching { e!!.directory }.isFailure) {
                if (!create) return null
                d.remove(part); d.flush(); e = null
            }
            d = when {
                e == null && create -> d.addDirectory(part).directory
                e == null || !e.isDirectory -> return null
                else -> e.directory
            }
        }
        return d
    }

    private fun entry(path: String): FsDirectoryEntry? {
        val parts = split(path)
        if (parts.isEmpty()) return null
        val parent = dir(parts.dropLast(1).joinToString("/")) ?: return null
        return parent.getEntry(parts.last())
    }

    override fun exists(path: String) = isDir(path) || isFile(path)
    override fun isDir(path: String) = path.isEmpty() || orRaw({ entry(path)?.isDirectory == true }) { it.isDir(path) }
    override fun isFile(path: String) = orRaw({ entry(path)?.isFile == true }) { it.isFile(path) }

    /** Names in a folder, "." and ".." left out. */
    override fun list(path: String): List<String> = orRaw({
        dir(path)?.iterator()?.asSequence()?.map { it.name }?.filter { it != "." && it != ".." }?.toList() ?: emptyList()
    }) { it.list(path) }

    override fun listDirs(path: String) = orRaw({ list(path).filter { entry(BootFs.join(path, it))?.isDirectory == true } }) { it.listDirs(path) }
    override fun listFiles(path: String) = orRaw({ list(path).filter { entry(BootFs.join(path, it))?.isFile == true } }) { it.listFiles(path) }

    override fun read(path: String): ByteArray = orRaw({
        val f = entry(path)?.takeIf { it.isFile }?.let { e -> try { e.file } catch (x: IllegalArgumentException) { throw DamagedFile(path) } } ?: throw IOException("Missing $path")
        val buf = ByteBuffer.allocate(f.length.toInt())
        f.read(0, buf)
        buf.array()
    }) { it.read(path) }

    override fun fileSize(path: String): Long =
        entry(path)?.takeIf { it.isFile }?.file?.length ?: throw IOException("Missing $path")

    override fun openRead(path: String): java.io.InputStream {
        val f = entry(path)?.takeIf { it.isFile }?.file ?: throw IOException("Missing $path")
        val len = f.length
        return object : java.io.InputStream() {
            var pos = 0L
            override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
            override fun read(b: ByteArray, off: Int, n: Int): Int {
                if (pos >= len) return -1
                val m = minOf(n.toLong(), len - pos, 1L shl 20).toInt()
                f.read(pos, ByteBuffer.wrap(b, off, m))
                pos += m
                return m
            }
        }
    }

    /**
     * Walks the whole card and removes every file or folder whose first cluster the FAT says is free (what a
     * write cut short leaves behind). Their content is already gone. Returns the paths removed.
     */
    override fun repairDamaged(): List<String> {
        val removed = mutableListOf<String>()
        fun walk(path: String) {
            val d = dir(path) ?: return
            for (e in d.iterator().asSequence().toList()) {
                val name = e.name
                if (name == "." || name == "..") continue
                val ok = runCatching { if (e.isDirectory) e.directory else e.file }.isSuccess
                if (!ok) { d.remove(name); removed += BootFs.join(path, name) }
                else if (e.isDirectory) walk(BootFs.join(path, name))
            }
            d.flush()
        }
        walk("")
        fs.flush()
        return removed
    }

    /**
     * Removes [path] if it is a file that cannot be opened because the FAT says its clusters are free.
     * Reading or backing it up would give garbage, and writing next to it would give it clusters that
     * belong to another file. Returns true if it was removed.
     */
    override fun dropIfDamaged(path: String): Boolean {
        val parts = split(path)
        val parent = dir(parts.dropLast(1).joinToString("/")) ?: return false
        val e = parent.getEntry(parts.last()) ?: return false
        if (!e.isFile || runCatching { e.file }.isSuccess) return false
        parent.remove(parts.last()); parent.flush(); fs.flush()
        return true
    }

    override fun readText(path: String) = String(read(path), Charsets.UTF_8)

    override fun write(path: String, data: ByteArray) {
        val parts = split(path)
        val parent = dir(parts.dropLast(1).joinToString("/"), create = true) ?: throw IOException("No folder for $path")
        val name = parts.last()
        var existing = parent.getEntry(name)
        if (existing != null && existing.isDirectory) throw IOException("$path is a folder")
        // An earlier write that was cut short (USB lost) can leave an entry whose first cluster the FAT
        // says is free ("cluster N is free"): the file is lost anyway, so replace it.
        var f = existing?.let { runCatching { it.file }.getOrNull() }
        if (existing != null && f == null) { parent.remove(name); parent.flush(); existing = null }
        if (f == null) f = parent.addFile(name).file
        f.setLength(data.size.toLong())
        f.write(0, ByteBuffer.wrap(data))
        f.flush()
        // the FAT (the chain) before the folder entry that points at it, so a cut never leaves a dangling entry
        saved(parent, data.size.toLong())
    }

    override fun writeStream(path: String, size: Long, input: java.io.InputStream) {
        val parts = split(path)
        val parent = dir(parts.dropLast(1).joinToString("/"), create = true) ?: throw IOException("No folder for $path")
        val name = parts.last()
        var existing = parent.getEntry(name)
        if (existing != null && existing.isDirectory) throw IOException("$path is a folder")
        var f = existing?.let { runCatching { it.file }.getOrNull() }
        if (existing != null && f == null) { parent.remove(name); parent.flush(); existing = null }
        if (f == null) f = parent.addFile(name).file
        f.setLength(size)
        val buf = ByteArray(1 shl 20)
        var off = 0L
        while (off < size) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), size - off).toInt())
            if (n < 0) throw IOException("$path: the archive ends before the file does")
            f.write(off, ByteBuffer.wrap(buf, 0, n))
            off += n
        }
        f.flush()
        saved(parent, size)
    }

    override fun writeText(path: String, text: String) = write(path, text.toByteArray(Charsets.UTF_8))

    override fun delete(path: String) {
        val parts = split(path)
        val parent = dir(parts.dropLast(1).joinToString("/")) ?: return
        val e = parent.getEntry(parts.last()) ?: return
        if (e.isDirectory) {
            val d = runCatching { e.directory }.getOrNull()
            if (d != null) for (child in d.iterator().asSequence().map { it.name }.filter { it != "." && it != ".." }.toList())
                delete(BootFs.join(path, child))
        }
        parent.remove(parts.last())
        parent.flush()
    }

    override fun copyFile(src: String, dst: String) = write(dst, read(src))

    /** Copies a folder's content into [dst] (merged, files replaced). */
    override fun copyDirContents(src: String, dst: String, skip: (String) -> Boolean) {
        for (name in list(src)) {
            if (skip(name)) continue
            val s = BootFs.join(src, name)
            val d = BootFs.join(dst, name)
            if (isDir(s)) {
                dir(d, create = true)
                copyDirContents(s, d)
            } else copyFile(s, d)
        }
    }

    /** The partition's name (volume label), e.g. "R36SBOOT" on a ZyperOS card. */
    override val label: String? get() = runCatching { (fs as? de.waldheinz.fs.fat.FatFileSystem)?.volumeLabel?.trim() }.getOrNull()?.ifBlank { null }

    override fun flush() { fs.flush(); disk?.sync() }
    override fun close() { runCatching { fs.flush() }; runCatching { fs.close() }; runCatching { disk?.sync() } }

    companion object {
        /**
         * fat32-lib refuses a FAT whose two copies differ. Android (MIUI and others) checks and
         * mounts a freshly written card on its own, and its fsck marks the volume clean in the
         * first FAT copy only: the copies then differ by that flag. Open it anyway; fat32-lib
         * writes FAT 0 to every copy when the card is changed, which puts them back in step.
         */
        private fun openFat(dev: de.waldheinz.fs.BlockDevice): de.waldheinz.fs.FileSystem = try {
            FileSystemFactory.create(dev, false)
        } catch (e: IOException) {
            if (e.message?.contains("differs from FAT") != true) throw e
            val ctor = de.waldheinz.fs.fat.FatFileSystem::class.java.getDeclaredConstructor(
                de.waldheinz.fs.BlockDevice::class.java, Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            ctor.isAccessible = true
            try { ctor.newInstance(dev, false, true) } catch (t: java.lang.reflect.InvocationTargetException) { throw t.cause ?: t }
        }

        /** Opens the first FAT partition of [raw] (the boot partition of every system here). */
        fun open(raw: RawDisk): FatBootFs {
            // Large USB transfers instead of one per 512-byte cluster
            // A stock HiChip card keeps its sector 0 scrambled: read it as a plain table
            val disk = CachedRawDisk(com.jason3x.r36sinstaller.usb.Sector0.auto(raw))
            val parts = PartitionTable.read(disk)
            val why = mutableListOf<String>()
            for (p in parts) {
                val dev = PartitionDevice(disk, p.startBytes, p.lengthBytes)
                val r = runCatching { openFat(dev) }
                r.getOrNull()?.let { return FatBootFs(it, p.index, disk, dev) }
                why += "p${p.index} ${p.type} @${p.startBytes / 512}: ${r.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }}"
            }
            // A card formatted without a partition table
            val whole = PartitionDevice(disk, 0, disk.sizeBytes)
            val fs = runCatching { openFat(whole) }.getOrNull()
                ?: throw IOException("No FAT boot partition on this card (" +
                    (if (parts.isEmpty()) "no partition table, card ${disk.sizeBytes / (1 shl 20)} MB, block ${disk.blockSize}" else why.joinToString("; ")) + ")")
            return FatBootFs(fs, 0, disk, whole)
        }
    }
}
