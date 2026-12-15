package com.jason3x.r36sinstaller.data

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.compress.utils.MultiReadOnlySeekableByteChannel
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.Collections
import java.util.zip.GZIPInputStream

/**
 * The disk image inside downloaded or picked files, as a stream of raw bytes.
 * [size] is the image's size when the format tells it (zip, 7z, raw), else null.
 * [compressedRead] says how far into the files the reader is, for a progress bar.
 */
class OpenedImage(val stream: InputStream, val size: Long?, private val counter: () -> Long, val compressedTotal: Long, private val onClose: () -> Unit) : AutoCloseable {
    val compressedRead get() = counter()
    override fun close() { runCatching { stream.close() }; onClose() }
}

object ImageReader {

    private class Counting(input: InputStream) : FilterInputStream(input) {
        @Volatile var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
        override fun skip(n: Long): Long = super.skip(n).also { count += it }
    }

    /** [files] are the parts in order (one file unless the archive is split); [name] the base name. */
    fun open(files: List<File>, name: String): OpenedImage {
        val format = ImageFormat.of(name) ?: throw IOException("Unknown image format: $name")
        val total = files.sumOf { it.length() }
        // A .img.xz merely stored in a (split) 7z, as ArkOS4Clone / dArkOS4Clone ship: read the .xz
        // straight from the parts, without the 7z layer
        if (format == ImageFormat.SEVEN_ZIP) storedXz(files)?.let { range ->
            val counting = Counting(BufferedInputStream(range, 1 shl 20))
            return OpenedImage(BufferedInputStream(XZInputStream(counting), 1 shl 20), null, { counting.count }, range.length(), { range.close() })
        }
        return when (format) {
            ImageFormat.RAW, ImageFormat.XZ, ImageFormat.GZIP -> {
                val joined: InputStream = if (files.size == 1) files[0].inputStream()
                else SequenceInputStream(Collections.enumeration(files.map { it.inputStream() }))
                val counting = Counting(BufferedInputStream(joined, 1 shl 20))
                val s = when (format) {
                    ImageFormat.XZ -> XZInputStream(counting)
                    ImageFormat.GZIP -> GZIPInputStream(counting, 1 shl 16)
                    else -> counting
                }
                OpenedImage(BufferedInputStream(s, 1 shl 20), if (format == ImageFormat.RAW) total else null, { counting.count }, total, {})
            }
            ImageFormat.ZIP -> {
                val channel = channelOf(files)
                val zip = ZipFile.builder().setSeekableByteChannel(channel).get()
                val entry = zip.entries.toList().filter { !it.isDirectory }
                    .maxByOrNull { if (it.name.lowercase().endsWith(".img")) Long.MAX_VALUE else it.size }
                    ?: throw IOException("The zip holds no image")
                val inner = zip.getInputStream(entry)
                val counting = Counting(inner)
                // A zip inside may still hold a compressed image (.img.xz / .img.gz)
                val s = wrapInner(entry.name, counting)
                val size = if (ImageFormat.of(entry.name) == ImageFormat.RAW) entry.size.takeIf { it > 0 } else null
                OpenedImage(BufferedInputStream(s, 1 shl 20), size, { counting.count }, entry.compressedSize.coerceAtLeast(1), { zip.close() })
            }
            ImageFormat.SEVEN_ZIP -> {
                val channel = channelOf(files)
                val sz = SevenZFile.builder().setSeekableByteChannel(channel).get()
                // Pick the image: an .img, else the largest file. SevenZFile reads entries in order.
                val all = sz.entries.toList().filter { !it.isDirectory }
                val best = all.firstOrNull { it.name.lowercase().endsWith(".img") } ?: all.maxByOrNull { it.size }
                    ?: throw IOException("The 7z holds no image")
                var entry = sz.nextEntry
                while (entry != null && entry.name != best.name) entry = sz.nextEntry
                if (entry == null) throw IOException("Can't reach ${best.name} in the 7z")
                val raw = sz.getInputStream(entry)
                val counting = Counting(raw)
                val size = best.size
                // Progress for 7z: uncompressed bytes against the entry size
                OpenedImage(BufferedInputStream(wrapInner(best.name, counting), 1 shl 20),
                    if (ImageFormat.of(best.name) == ImageFormat.RAW) size else null, { counting.count }, size.coerceAtLeast(1), { sz.close() })
            }
        }
    }

    /** Streamed formats only (.img, .xz, .gz): an image picked on the phone, read without a copy. */
    fun openStream(input: InputStream, name: String, total: Long): OpenedImage {
        val format = ImageFormat.of(name)
        val counting = Counting(BufferedInputStream(input, 1 shl 20))
        val s = when (format) {
            ImageFormat.XZ -> XZInputStream(counting)
            ImageFormat.GZIP -> GZIPInputStream(counting, 1 shl 16)
            ImageFormat.RAW -> counting
            else -> throw IOException("$name must be copied first")
        }
        return OpenedImage(BufferedInputStream(s, 1 shl 20), if (format == ImageFormat.RAW && total > 0) total else null,
            { counting.count }, total.coerceAtLeast(1), {})
    }

    /**
     * The size of the image inside [files], without unpacking it anywhere: told by the format when
     * it can (raw, zip/7z entry, xz index), else measured by reading the image once ([progress]
     * gets compressed bytes read and their total).
     */
    fun sizeOf(files: List<File>, name: String, progress: (Long, Long) -> Unit = { _, _ -> }): Long {
        // .xz (plain, split, or stored in a 7z): its index gives the size at once, no 12 GB pass
        val range = when (ImageFormat.of(name)) {
            ImageFormat.XZ -> PartsRange(files, 0, files.sumOf { it.length() })
            ImageFormat.SEVEN_ZIP -> runCatching { storedXz(files) }.getOrNull()
            else -> null
        }
        if (range != null) {
            val known = runCatching { org.tukaani.xz.SeekableXZInputStream(range).use { it.length() } }.getOrNull()
            runCatching { range.close() }
            if (known != null && known > 0) return known
        }
        open(files, name).use { img ->
            img.size?.let { return it }
            val buf = ByteArray(1 shl 20)
            var n = 0L
            var last = 0L
            while (true) {
                val r = img.stream.read(buf)
                if (r < 0) break
                n += r
                if (n - last > (16 shl 20)) { progress(img.compressedRead, img.compressedTotal); last = n }
            }
            return n
        }
    }

    /**
     * The .xz inside a 7z that only stores it (method COPY, one file): as a byte range of the parts,
     * or null for any other 7z. The stored data follows the 32-byte 7z signature header; the xz
     * magic at its start and footer magic at its end confirm it.
     */
    fun storedXz(files: List<File>): PartsRange? {
        val entry = SevenZFile.builder().setSeekableByteChannel(channelOf(files)).get().use { sz ->
            val all = generateSequence { sz.nextEntry }.filter { !it.isDirectory && it.hasStream() }.toList()
            val e = all.singleOrNull() ?: return null
            if (!e.name.lowercase().endsWith(".xz")) return null
            val copy = runCatching { e.contentMethods.all { it.method == org.apache.commons.compress.archivers.sevenz.SevenZMethod.COPY } }.getOrDefault(false)
            if (!copy) return null
            e
        }
        val range = PartsRange(files, 32, entry.size)
        val head = ByteArray(6)
        val foot = ByteArray(2)
        range.seek(0); range.readFully(head)
        range.seek(entry.size - 2); range.readFully(foot)
        range.seek(0)
        val ok = head.contentEquals(byteArrayOf(0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0x00)) && foot[0] == 'Y'.code.toByte() && foot[1] == 'Z'.code.toByte()
        if (!ok) { range.close(); return null }
        return range
    }

    /** Bytes [start, start + length) of [files] joined end to end, seekable. */
    class PartsRange(files: List<File>, private val start: Long, private val len: Long) : org.tukaani.xz.SeekableInputStream() {
        private val channel = channelOf(files)
        private var pos = 0L
        override fun length() = len
        override fun position() = pos
        override fun seek(p: Long) { if (p < 0) throw IOException("Negative seek"); pos = p }
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xFF }
        override fun read(b: ByteArray, off: Int, n: Int): Int {
            if (n == 0) return 0
            val left = len - pos
            if (left <= 0) return -1
            val want = minOf(n.toLong(), left).toInt()
            channel.position(start + pos)
            val r = channel.read(java.nio.ByteBuffer.wrap(b, off, want))
            if (r <= 0) return -1
            pos += r
            return r
        }
        fun readFully(b: ByteArray) {
            var o = 0
            while (o < b.size) { val r = read(b, o, b.size - o); if (r < 0) throw IOException("Truncated archive"); o += r }
        }
        override fun close() { channel.close() }
    }

    fun needsCopy(name: String) = ImageFormat.of(name).let { it == ImageFormat.ZIP || it == ImageFormat.SEVEN_ZIP }

    private fun wrapInner(name: String, s: InputStream): InputStream = when (ImageFormat.of(name)) {
        ImageFormat.XZ -> XZInputStream(BufferedInputStream(s, 1 shl 16))
        ImageFormat.GZIP -> GZIPInputStream(s, 1 shl 16)
        else -> s
    }

    internal fun channelOf(files: List<File>) =
        if (files.size == 1) FileChannel.open(files[0].toPath(), StandardOpenOption.READ)
        else MultiReadOnlySeekableByteChannel.forFiles(*files.toTypedArray())
}
