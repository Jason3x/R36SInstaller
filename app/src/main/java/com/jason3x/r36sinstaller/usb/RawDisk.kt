package com.jason3x.r36sinstaller.usb

import de.waldheinz.fs.BlockDevice
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A whole card, read and written by block. Offsets are in bytes and block aligned. */
interface RawDisk : AutoCloseable {
    val blockSize: Int
    val sizeBytes: Long
    val label: String
    fun readAligned(offset: Long, dst: ByteBuffer)
    fun writeAligned(offset: Long, src: ByteBuffer)
    fun sync() {}
    /** Resets the reader's USB link, for one that stopped answering. */
    fun reset() {}
}

/** The reader was lost for good: [ReconnectingDisk] already tried to get it back. */
class ReaderLost(message: String, cause: Throwable?) : IOException(message, cause)

/**
 * A card whose reader may drop the link in a long copy. The read or write that failed is done again after a reset
 * and a reconnection (writing the same blocks twice is harmless), so the copy goes on from where it was.
 */
class ReconnectingDisk(
    private var cur: RawDisk,
    private val attempts: Int = 5,
    private val waitMs: Long = 1500,
    private val onRetry: (Int, Exception) -> Unit = { _, _ -> },
    private val reopen: () -> RawDisk,
) : RawDisk {
    override val blockSize = cur.blockSize
    override val sizeBytes = cur.sizeBytes
    override val label = cur.label

    private var lost: ReaderLost? = null

    private fun run(op: (RawDisk) -> Unit) {
        lost?.let { throw it } // given up on: closing the card must not wait for it all over again
        var n = 0
        var open = true
        while (true) {
            try {
                if (!open) {
                    val d = reopen()
                    if (d.sizeBytes != sizeBytes || d.blockSize != blockSize) {
                        runCatching { d.close() }
                        throw ReaderLost("The card in the reader is not the same one any more", null)
                    }
                    cur = d; open = true
                }
                op(cur)
                return
            } catch (e: ReaderLost) {
                lost = e
                throw e
            } catch (e: Exception) {
                if (++n > attempts) throw ReaderLost(e.message ?: e.toString(), e).also { lost = it }
                onRetry(n, e)
                if (open) { runCatching { cur.reset() }; runCatching { cur.close() }; open = false }
                Thread.sleep(waitMs * n)
            }
        }
    }

    override fun readAligned(offset: Long, dst: ByteBuffer) {
        val start = dst.position()
        run { dst.position(start); it.readAligned(offset, dst) }
    }
    override fun writeAligned(offset: Long, src: ByteBuffer) {
        val start = src.position()
        run { src.position(start); it.writeAligned(offset, src) }
    }
    override fun sync() = run { it.sync() }
    override fun close() { runCatching { cur.close() } }
}

/** A disk image file as a [RawDisk], for tests and for a card the phone exposes as a file. */
class FileRawDisk(private val raf: RandomAccessFile, override val label: String = "file") : RawDisk {
    override val blockSize = 512
    override val sizeBytes get() = raf.length()
    override fun readAligned(offset: Long, dst: ByteBuffer) {
        raf.channel.read(dst, offset)
    }
    override fun writeAligned(offset: Long, src: ByteBuffer) {
        var pos = offset
        while (src.hasRemaining()) pos += raf.channel.write(src, pos)
    }
    override fun close() = raf.close()
}

/** One partition of a [RawDisk] for fat32-lib, with unaligned reads and writes made whole. */
class PartitionDevice(private val disk: RawDisk, private val start: Long, private val length: Long) : BlockDevice {
    private var closed = false
    private val bs = disk.blockSize

    override fun getSize() = length
    override fun getSectorSize() = bs
    override fun isClosed() = closed
    override fun isReadOnly() = false
    override fun close() { closed = true }
    override fun flush() = disk.sync()

    override fun read(devOffset: Long, dest: ByteBuffer) {
        val len = dest.remaining()
        if (devOffset < 0 || devOffset + len > length) throw IOException("read past the partition")
        val abs = start + devOffset
        val alignedStart = abs - abs % bs
        val end = abs + len
        val alignedEnd = ((end + bs - 1) / bs) * bs
        if (alignedStart == abs && alignedEnd == end) {
            disk.readAligned(abs, dest)
            return
        }
        val tmp = ByteBuffer.allocate((alignedEnd - alignedStart).toInt())
        disk.readAligned(alignedStart, tmp)
        tmp.position((abs - alignedStart).toInt()); tmp.limit(tmp.position() + len)
        dest.put(tmp)
    }

    override fun write(devOffset: Long, src: ByteBuffer) {
        val len = src.remaining()
        if (devOffset < 0 || devOffset + len > length) throw IOException("write past the partition")
        val abs = start + devOffset
        val alignedStart = abs - abs % bs
        val end = abs + len
        val alignedEnd = ((end + bs - 1) / bs) * bs
        if (alignedStart == abs && alignedEnd == end) {
            disk.writeAligned(abs, src)
            return
        }
        val tmp = ByteBuffer.allocate((alignedEnd - alignedStart).toInt())
        disk.readAligned(alignedStart, tmp)
        tmp.clear(); tmp.position((abs - alignedStart).toInt())
        tmp.put(src)
        tmp.clear()
        disk.writeAligned(alignedStart, tmp)
    }
}

data class PartitionInfo(val index: Int, val startBytes: Long, val lengthBytes: Long, val type: String)

/** The partitions of an MBR or GPT disk (a protective MBR sends us to the GPT). */
object PartitionTable {
    fun read(disk: RawDisk): List<PartitionInfo> {
        val bs = disk.blockSize
        val mbr = ByteBuffer.allocate(maxOf(bs, 512)).order(ByteOrder.LITTLE_ENDIAN)
        disk.readAligned(0, mbr)
        if ((mbr.get(510).toInt() and 0xff) != 0x55 || (mbr.get(511).toInt() and 0xff) != 0xAA) return emptyList()
        val out = mutableListOf<PartitionInfo>()
        var gpt = false
        for (i in 0 until 4) {
            val e = 446 + i * 16
            val type = mbr.get(e + 4).toInt() and 0xff
            val lba = mbr.getInt(e + 8).toLong() and 0xffffffffL
            val count = mbr.getInt(e + 12).toLong() and 0xffffffffL
            if (type == 0xEE) gpt = true
            if (type != 0 && count > 0) out += PartitionInfo(i + 1, lba * 512, count * 512, "0x%02x".format(type))
        }
        if (!gpt) return out
        return readGpt(disk)
    }

    private fun readGpt(disk: RawDisk): List<PartitionInfo> {
        val bs = disk.blockSize
        val hdr = ByteBuffer.allocate(bs).order(ByteOrder.LITTLE_ENDIAN)
        disk.readAligned(bs.toLong(), hdr)
        val sig = ByteArray(8).also { hdr.position(0); hdr.get(it) }
        if (String(sig, Charsets.US_ASCII) != "EFI PART") return emptyList()
        val entriesLba = hdr.getLong(72)
        val count = hdr.getInt(80)
        val size = hdr.getInt(84)
        val bytes = ((count.toLong() * size + bs - 1) / bs * bs).toInt()
        val table = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
        disk.readAligned(entriesLba * bs, table)
        val out = mutableListOf<PartitionInfo>()
        for (i in 0 until count) {
            val o = i * size
            var empty = true
            for (k in 0 until 16) if (table.get(o + k).toInt() != 0) { empty = false; break }
            if (empty) continue
            val first = table.getLong(o + 32)
            val last = table.getLong(o + 40)
            out += PartitionInfo(i + 1, first * bs, (last - first + 1) * bs, "gpt")
        }
        return out
    }
}

/**
 * Groups the small reads and writes of fat32-lib into large USB transfers. A boot partition with
 * 512-byte clusters (ArkOS4Clone / dArkOS4Clone) otherwise costs one SCSI command per 512 bytes:
 * about 50 000 of them to copy the 12 MB kernel, minutes over a phone's USB.
 * Reads go through a cache of [chunk]-sized pieces; contiguous writes are held in one buffer of up
 * to [maxPending] bytes and written at once on [sync], [close] or a jump elsewhere.
 */
class CachedRawDisk(private val inner: RawDisk, private val chunk: Int = 64 * 1024, maxChunks: Int = 128,
                    private val maxPending: Int = 1 shl 18) : RawDisk {
    override val blockSize get() = inner.blockSize
    override val sizeBytes get() = inner.sizeBytes
    override val label get() = inner.label

    private val cache = object : LinkedHashMap<Long, ByteArray>(maxChunks, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>) = size > maxChunks
    }
    private var pendingStart = -1L
    private val pending = java.io.ByteArrayOutputStream()

    private fun overlapsPending(start: Long, len: Long) =
        pendingStart >= 0 && start < pendingStart + pending.size() && pendingStart < start + len

    /** Hands a write to the card in pieces of at most [MAX_WRITE], each in an array of its own (see DriverRawDisk). */
    private fun writeInner(offset: Long, bytes: ByteArray) {
        var done = 0
        while (done < bytes.size) {
            val n = minOf(MAX_WRITE, bytes.size - done)
            inner.writeAligned(offset + done, ByteBuffer.wrap(bytes.copyOfRange(done, done + n)))
            done += n
        }
    }

    private fun flushPending() {
        if (pendingStart < 0) return
        writeInner(pendingStart, pending.toByteArray())
        pendingStart = -1; pending.reset()
    }

    private fun chunkAt(index: Long): ByteArray {
        cache[index]?.let { return it }
        val start = index * chunk
        val len = minOf(chunk.toLong(), sizeBytes - start).toInt()
        if (overlapsPending(start, len.toLong())) flushPending()
        val buf = ByteBuffer.allocate(len)
        inner.readAligned(start, buf)
        return buf.array().also { cache[index] = it }
    }

    override fun readAligned(offset: Long, dst: ByteBuffer) {
        var pos = offset
        while (dst.hasRemaining()) {
            val idx = pos / chunk
            val data = chunkAt(idx)
            val inChunk = (pos - idx * chunk).toInt()
            val n = minOf(dst.remaining(), data.size - inChunk)
            if (n <= 0) throw IOException("read past the card")
            dst.put(data, inChunk, n)
            pos += n
        }
    }

    override fun writeAligned(offset: Long, src: ByteBuffer) {
        val bytes = ByteArray(src.remaining()).also { src.get(it) }
        // Keep cached pieces up to date
        var pos = offset
        while (pos < offset + bytes.size) {
            val idx = pos / chunk
            val inChunk = (pos - idx * chunk).toInt()
            val n = minOf(chunk - inChunk, (offset + bytes.size - pos).toInt())
            cache[idx]?.let { data -> System.arraycopy(bytes, (pos - offset).toInt(), data, inChunk, minOf(n, data.size - inChunk)) }
            pos += n
        }
        if (pendingStart >= 0 && offset == pendingStart + pending.size() && pending.size() + bytes.size <= maxPending) {
            pending.write(bytes); return
        }
        if (overlapsPending(offset, bytes.size.toLong())) {
            // Rewriting what is still pending: patch it in place
            if (offset >= pendingStart && offset + bytes.size <= pendingStart + pending.size()) {
                val all = pending.toByteArray()
                System.arraycopy(bytes, 0, all, (offset - pendingStart).toInt(), bytes.size)
                pending.reset(); pending.write(all); return
            }
        }
        flushPending()
        if (bytes.size >= maxPending) { writeInner(offset, bytes); return }
        pendingStart = offset; pending.write(bytes)
    }

    override fun sync() { flushPending(); inner.sync() }
    override fun close() { runCatching { flushPending() }; inner.close() }

    companion object {
        /** The largest single write sent to the card (a multiple of any block size). */
        const val MAX_WRITE = 128 * 1024
    }
}
