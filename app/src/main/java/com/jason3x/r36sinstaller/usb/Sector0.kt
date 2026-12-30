package com.jason3x.r36sinstaller.usb

import java.nio.ByteBuffer

/**
 * The HiChip consoles' stock cards keep their partition table (sector 0) scrambled: every 4 bytes
 * XOR EF BE AD DE. These helpers read and write such a card as if its sector 0 were plain.
 */
object Sector0 {
    val KEY = byteArrayOf(0xEF.toByte(), 0xBE.toByte(), 0xAD.toByte(), 0xDE.toByte())

    /** Scrambles or unscrambles a 512-byte sector (the same XOR both ways). */
    fun xor(sector: ByteArray): ByteArray = ByteArray(512) { (sector[it].toInt() xor KEY[it % 4].toInt()).toByte() }

    private fun hasMark(s: ByteArray) = (s[510].toInt() and 0xff) == 0x55 && (s[511].toInt() and 0xff) == 0xAA

    /** [disk] as is when its sector 0 is a plain table, unscrambled when it is a scrambled one. */
    fun auto(disk: RawDisk): RawDisk {
        if (disk.blockSize != 512) return disk
        val b = ByteBuffer.allocate(512)
        disk.readAligned(0, b)
        val s = ByteArray(512).also { b.flip(); b.get(it) }
        return if (!hasMark(s) && hasMark(xor(s))) DescrambledDisk(disk) else disk
    }

    fun isScrambled(disk: RawDisk) = disk is DescrambledDisk
}

/** A card whose sector 0 is scrambled, seen with it plain: reads and writes of sector 0 go through the XOR. */
class DescrambledDisk(private val inner: RawDisk) : RawDisk {
    override val blockSize get() = inner.blockSize
    override val sizeBytes get() = inner.sizeBytes
    override val label get() = inner.label

    override fun readAligned(offset: Long, dst: ByteBuffer) {
        val p = dst.position()
        inner.readAligned(offset, dst)
        if (offset == 0L && dst.limit() - p >= 512) {
            for (i in 0 until 512) dst.put(p + i, (dst.get(p + i).toInt() xor Sector0.KEY[i % 4].toInt()).toByte())
        }
    }

    override fun writeAligned(offset: Long, src: ByteBuffer) {
        if (offset != 0L) { inner.writeAligned(offset, src); return }
        val a = ByteArray(src.remaining()).also { src.get(it) }
        for (i in 0 until minOf(512, a.size)) a[i] = (a[i].toInt() xor Sector0.KEY[i % 4].toInt()).toByte()
        inner.writeAligned(0, ByteBuffer.wrap(a))
    }

    override fun sync() = inner.sync()
    override fun close() = inner.close()
}
