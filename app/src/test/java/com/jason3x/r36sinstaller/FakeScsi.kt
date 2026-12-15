package com.jason3x.r36sinstaller.usb

import me.jahnen.libaums.core.driver.BlockDeviceDriver
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Behaves like libaums' ScsiBlockDevice: offsets are block numbers (LBA), lengths must be
 * whole blocks, and an address past the end is an error, as on a real card.
 */
class FakeScsi(file: File, override val blockSize: Int = 512) : BlockDeviceDriver {
    private val raf = RandomAccessFile(file, "rw")
    override val blocks: Long = raf.length() / blockSize
    var maxLba = -1L; private set
    override fun init() {}
    private fun check(lba: Long, n: Int) {
        if (n % blockSize != 0) throw IllegalArgumentException("Not a whole number of blocks")
        if (lba < 0 || lba + n / blockSize > blocks) throw IOException("LBA $lba out of range ($blocks blocks)")
        maxLba = maxOf(maxLba, lba)
    }
    override fun read(deviceOffset: Long, buffer: ByteBuffer) {
        val n = buffer.remaining(); check(deviceOffset, n)
        val tmp = ByteArray(n); raf.seek(deviceOffset * blockSize); raf.readFully(tmp); buffer.put(tmp)
    }
    override fun write(deviceOffset: Long, buffer: ByteBuffer) {
        val n = buffer.remaining(); check(deviceOffset, n)
        val tmp = ByteArray(n); buffer.get(tmp); raf.seek(deviceOffset * blockSize); raf.write(tmp)
    }
    internal fun disk(): RawDisk = DriverRawDisk(this, "fake") { raf.close() }
}
