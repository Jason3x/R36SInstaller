package com.jason3x.r36sinstaller.dtb

import de.waldheinz.fs.BlockDevice
import java.io.IOException
import java.nio.ByteBuffer

/**
 * A small read-only FAT16/FAT32 reader, for the folders fat32-lib refuses to open.
 *
 * fat32-lib compares names without case and gives up on a whole folder as soon as two of its
 * entries differ only by case. dArkOSen ships such a folder (dtb/soysauce has both
 * "Y3506_V03_20241210" and "Y3506_v03_20241210"), which hid every model from the list. This
 * reader keeps every entry as it is on the card.
 */
class RawFat(private val dev: BlockDevice) {

    data class Entry(val name: String, val isDir: Boolean, val cluster: Long, val size: Long)

    private val bs = bytes(0, 512)
    private fun u8(b: ByteArray, o: Int) = b[o].toInt() and 0xFF
    private fun u16(b: ByteArray, o: Int) = u8(b, o) or (u8(b, o + 1) shl 8)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o).toLong()) or (u16(b, o + 2).toLong() shl 16)

    private val bps = u16(bs, 11).also { if (it !in listOf(512, 1024, 2048, 4096)) throw IOException("Not a FAT partition") }
    private val spc = u8(bs, 13).also { if (it == 0) throw IOException("Not a FAT partition") }
    private val reserved = u16(bs, 14)
    private val fats = u8(bs, 16)
    private val rootEntries = u16(bs, 17)
    private val fatSectors = u16(bs, 22).toLong().takeIf { it != 0L } ?: u32(bs, 36)
    private val totalSectors = u16(bs, 19).toLong().takeIf { it != 0L } ?: u32(bs, 32)
    private val rootDirSectors = ((rootEntries * 32L) + bps - 1) / bps
    private val firstDataSector = reserved + fats * fatSectors + rootDirSectors
    private val clusterCount = (totalSectors - firstDataSector) / spc
    // FAT32 by its fields too: a small FAT32 volume has fewer than 65525 clusters
    private val fat32 = clusterCount >= 65525 || (u16(bs, 22) == 0 && u32(bs, 36) != 0L && rootEntries == 0)
    private val rootCluster = if (fat32) u32(bs, 44) else 0L
    private val clusterBytes = bps.toLong() * spc

    init {
        if (clusterCount < 4085) throw IOException("FAT12 is not supported")
    }

    private fun bytes(offset: Long, n: Int): ByteArray {
        val a = ByteArray(n)
        dev.read(offset, ByteBuffer.wrap(a))
        return a
    }

    private fun next(cluster: Long): Long {
        val fatStart = reserved.toLong() * bps
        return if (fat32) u32(bytes(fatStart + cluster * 4, 4), 0) and 0x0FFFFFFF
        else u16(bytes(fatStart + cluster * 2, 2), 0).toLong()
    }

    private fun isEnd(c: Long) = c < 2 || (if (fat32) c >= 0x0FFFFFF7 else c >= 0xFFF7)

    private fun chain(first: Long, limit: Long = Long.MAX_VALUE): List<Long> {
        val out = ArrayList<Long>()
        var c = first
        while (!isEnd(c) && out.size < limit && out.size <= clusterCount) {
            out += c
            c = next(c)
        }
        return out
    }

    private fun clusterOffset(c: Long) = (firstDataSector + (c - 2) * spc) * bps

    /** The bytes of a cluster chain, contiguous runs read in one go. */
    private fun readChain(first: Long, size: Long?): ByteArray {
        val clusters = chain(first, size?.let { (it + clusterBytes - 1) / clusterBytes } ?: Long.MAX_VALUE)
        val total = size ?: (clusters.size * clusterBytes)
        if (total > Int.MAX_VALUE) throw IOException("File too large")
        val out = ByteArray(total.toInt())
        var pos = 0
        var i = 0
        while (i < clusters.size && pos < out.size) {
            var j = i
            while (j + 1 < clusters.size && clusters[j + 1] == clusters[j] + 1) j++
            val n = minOf((j - i + 1) * clusterBytes, (out.size - pos).toLong()).toInt()
            dev.read(clusterOffset(clusters[i]), ByteBuffer.wrap(out, pos, n))
            pos += n
            i = j + 1
        }
        return out
    }

    private fun rootBytes(): ByteArray =
        if (fat32) readChain(rootCluster, null)
        else bytes((reserved + fats * fatSectors) * bps, (rootEntries * 32))

    private fun parse(raw: ByteArray): List<Entry> {
        val out = ArrayList<Entry>()
        val lfn = ArrayList<String>()
        var o = 0
        while (o + 32 <= raw.size) {
            val first = u8(raw, o)
            if (first == 0) break
            val attr = u8(raw, o + 11)
            when {
                first == 0xE5 -> lfn.clear()
                attr == 0x0F -> {
                    if (first and 0x40 != 0) lfn.clear()
                    val sb = StringBuilder()
                    for (p in listOf(1, 3, 5, 7, 9, 14, 16, 18, 20, 22, 24, 28, 30)) {
                        val ch = u16(raw, o + p)
                        if (ch == 0 || ch == 0xFFFF) break
                        sb.append(ch.toChar())
                    }
                    lfn.add(0, sb.toString())
                }
                attr and 0x08 != 0 -> lfn.clear()
                else -> {
                    val name = if (lfn.isNotEmpty()) lfn.joinToString("") else shortName(raw, o)
                    lfn.clear()
                    if (name != "." && name != "..") {
                        val cluster = (u16(raw, o + 20).toLong() shl 16) or u16(raw, o + 26).toLong()
                        out += Entry(name, attr and 0x10 != 0, if (fat32) cluster else cluster and 0xFFFF, u32(raw, o + 28))
                    }
                }
            }
            o += 32
        }
        return out
    }

    private fun shortName(raw: ByteArray, o: Int): String {
        val case = u8(raw, o + 12)
        var base = String(raw, o, 8, Charsets.ISO_8859_1).trimEnd()
        var ext = String(raw, o + 8, 3, Charsets.ISO_8859_1).trimEnd()
        if (base.startsWith('\u0005')) base = "å" + base.substring(1)
        if (case and 0x08 != 0) base = base.lowercase()
        if (case and 0x10 != 0) ext = ext.lowercase()
        return if (ext.isEmpty()) base else "$base.$ext"
    }

    private fun entries(dir: Entry?): List<Entry> =
        parse(if (dir == null) rootBytes() else readChain(dir.cluster, null))

    /** The entry at [path]: exact name first, then without regard to case. Null for the root. */
    private fun find(path: String): Pair<Boolean, Entry?> {
        var cur: Entry? = null
        for (part in path.split('/').filter { it.isNotEmpty() }) {
            if (cur != null && !cur.isDir) return false to null
            val list = entries(cur)
            cur = list.firstOrNull { it.name == part } ?: list.firstOrNull { it.name.equals(part, true) } ?: return false to null
        }
        return true to cur
    }

    fun list(path: String): List<String> {
        val (found, e) = find(path)
        if (!found || (e != null && !e.isDir)) return emptyList()
        return entries(e).map { it.name }
    }

    private fun children(path: String): List<Entry> {
        val (found, e) = find(path)
        if (!found || (e != null && !e.isDir)) return emptyList()
        return entries(e)
    }

    fun listDirs(path: String) = children(path).filter { it.isDir }.map { it.name }
    fun listFiles(path: String) = children(path).filter { !it.isDir }.map { it.name }

    fun isDir(path: String): Boolean = find(path).let { (f, e) -> f && (e == null || e.isDir) }
    fun isFile(path: String): Boolean = find(path).let { (f, e) -> f && e != null && !e.isDir }

    fun read(path: String): ByteArray {
        val (found, e) = find(path)
        if (!found || e == null || e.isDir) throw IOException("Missing $path")
        if (e.size == 0L) return ByteArray(0)
        return readChain(e.cluster, e.size)
    }
}
