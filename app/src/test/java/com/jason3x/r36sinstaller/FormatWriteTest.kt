package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.mips.CardFormat
import com.jason3x.r36sinstaller.usb.CachedRawDisk
import com.jason3x.r36sinstaller.usb.FileRawDisk
import com.jason3x.r36sinstaller.usb.RawDisk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** A card that hangs on a big single transfer: formatting must write it in small pieces, and report its progress. */
class FormatWriteTest {
    private class Spy(private val inner: RawDisk) : RawDisk by inner {
        var biggest = 0
        override fun writeAligned(offset: Long, src: ByteBuffer) {
            biggest = maxOf(biggest, src.remaining())
            inner.writeAligned(offset, src)
        }
    }

    private fun card(mb: Long): FileRawDisk {
        val f = File.createTempFile("card", ".img").also { it.deleteOnExit() }
        RandomAccessFile(f, "rw").use { it.setLength(mb shl 20) }
        return FileRawDisk(RandomAccessFile(f, "rw"))
    }

    @Test fun bigWriteIsSplit() {
        val spy = Spy(card(16))
        val disk = CachedRawDisk(spy)
        disk.writeAligned(1 shl 20, ByteBuffer.wrap(ByteArray(3 shl 20) { 7 }))
        disk.sync()
        assertTrue("biggest write ${spy.biggest}", spy.biggest <= CachedRawDisk.MAX_WRITE)
        val b = ByteBuffer.allocate(512)
        disk.readAligned((3L shl 20) + 512, b)
        assertEquals(7, b.get(0).toInt())
    }

    @Test fun formatWritesSmallAndReportsProgress() {
        val spy = Spy(card(300))
        val seen = mutableListOf<Pair<Long, Long>>()
        CardFormat.format(spy, "TEST") { n, t -> seen += n to t }
        assertTrue("biggest write ${spy.biggest}", spy.biggest <= CachedRawDisk.MAX_WRITE)
        assertTrue(seen.isNotEmpty())
        assertEquals(seen.last().first, seen.last().second)
        assertTrue(seen.all { it.first <= it.second })
        assertTrue(seen.map { it.first }.zipWithNext().all { (a, b) -> a <= b })
    }
}
