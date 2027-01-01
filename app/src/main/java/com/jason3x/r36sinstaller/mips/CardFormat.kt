package com.jason3x.r36sinstaller.mips

import com.jason3x.r36sinstaller.usb.CachedRawDisk
import com.jason3x.r36sinstaller.usb.PartitionDevice
import com.jason3x.r36sinstaller.usb.RawDisk
import de.waldheinz.fs.fat.FatType
import de.waldheinz.fs.fat.SuperFloppyFormatter
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Gives a card a new partition table (MBR) with one FAT32 partition, as a stock card for these consoles has. */
object CardFormat {
    private const val START = 1L shl 20 // 1 MiB: the partition starts aligned

    /** Counts the bytes written to the card, to show how far the formatting is. */
    private class Counting(private val inner: RawDisk, private val total: Long, private val onProgress: (Long, Long) -> Unit) : RawDisk by inner {
        private var done = 0L
        override fun writeAligned(offset: Long, src: java.nio.ByteBuffer) {
            val n = src.remaining()
            inner.writeAligned(offset, src)
            done += n
            onProgress(minOf(done, total - 1), total)
        }
    }

    /** About how many bytes formatting writes: the two copies of the FAT (fat32-lib picks the cluster size from the size) plus the boot area. */
    fun estimateBytes(sizeBytes: Long): Long {
        val sectors = (sizeBytes - START) / 512
        val spc = when {
            sectors > 67108864 -> 64
            sectors > 33554432 -> 32
            sectors > 16777216 -> 16
            sectors > 532480 -> 8
            else -> 1
        }
        val fat = ((sectors / spc + 2) * 4 + 511) / 512 * 512
        return 2 * fat + (2L shl 20)
    }

    fun format(raw: RawDisk, label: String = "R36S", onProgress: ((Long, Long) -> Unit)? = null) {
        val bs = raw.blockSize
        val size = raw.sizeBytes
        if (size < 64L shl 20) throw IOException("The card is too small (${size / 1_000_000} MB)")
        val sectors = minOf((size - START) / 512, 0xFFFFFFFFL)
        val total = estimateBytes(size)
        val disk = CachedRawDisk(if (onProgress != null) Counting(raw, total, onProgress) else raw)
        // The old partition's first sectors: the new volume must not find old directory data there
        val zero = ByteBuffer.allocate(maxOf(bs, 512) * 64)
        disk.writeAligned(START, zero)
        // MBR: a free disk signature, one active FAT32 (LBA) partition, the 0x55AA mark
        val mbr = ByteBuffer.allocate(maxOf(bs, 512)).order(ByteOrder.LITTLE_ENDIAN)
        mbr.putInt(440, java.util.Random().nextInt())
        val e = 446
        mbr.put(e, 0x80.toByte())
        mbr.put(e + 1, 0xFE.toByte()); mbr.put(e + 2, 0xFF.toByte()); mbr.put(e + 3, 0xFF.toByte())
        mbr.put(e + 4, 0x0C)
        mbr.put(e + 5, 0xFE.toByte()); mbr.put(e + 6, 0xFF.toByte()); mbr.put(e + 7, 0xFF.toByte())
        mbr.putInt(e + 8, (START / 512).toInt())
        mbr.putInt(e + 12, sectors.toInt())
        mbr.put(510, 0x55); mbr.put(511, 0xAA.toByte())
        mbr.clear()
        disk.writeAligned(0, mbr)
        val part = PartitionDevice(disk, START, sectors * 512)
        SuperFloppyFormatter.get(part).setFatType(FatType.FAT32).setVolumeLabel(label).format().close()
        disk.sync()
        onProgress?.invoke(total, total)
    }
}
