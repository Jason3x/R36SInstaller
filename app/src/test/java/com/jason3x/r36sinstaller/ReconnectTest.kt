package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.mips.CardFormat
import com.jason3x.r36sinstaller.mips.Mips
import com.jason3x.r36sinstaller.usb.CachedRawDisk
import com.jason3x.r36sinstaller.usb.FakeScsi
import com.jason3x.r36sinstaller.usb.ReaderLost
import com.jason3x.r36sinstaller.usb.ReconnectingDisk
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** The card as the phone's USB driver really writes it, with a reader that drops out. */
class ReconnectTest {
    private fun image(mb: Long) = File.createTempFile("card", ".img").also { f ->
        f.deleteOnExit(); RandomAccessFile(f, "rw").use { it.setLength(mb shl 20) }
    }
    private fun data(n: Int, seed: Int) = ByteArray(n).also { java.util.Random(seed.toLong()).nextBytes(it) }

    @Test fun aSplitWriteKeepsItsBytes() {
        val disk = CachedRawDisk(FakeScsi(image(8)).disk())
        val d = data(1 shl 20, 1)
        disk.writeAligned(0, ByteBuffer.wrap(d)); disk.sync()
        val back = ByteBuffer.allocate(d.size)
        CachedRawDisk(disk).readAligned(0, back)
        assertArrayEquals(d, back.array())
    }

    @Test fun restoreGoesOnAfterTheReaderDropsOut() {
        val img = image(300)
        val z = File.createTempFile("backup", ".7z").also { it.deleteOnExit() }
        val files = (0 until 40).associate { "d${it % 4}/File number $it.bin" to data(if (it == 9) 20 shl 20 else 50_000 + it, it) }
        SevenZOutputFile(z).use { o ->
            for ((n, b) in files) { val e = SevenZArchiveEntry(); e.name = n; e.size = b.size.toLong(); o.putArchiveEntry(e); o.write(b); o.closeArchiveEntry() }
        }
        var opened = 0
        var total = 0
        fun card() = FakeScsi(img).also { c -> opened++; c.fail = { ++total % 37 == 0 } }.disk()
        val disk = ReconnectingDisk(card(), waitMs = 1) { card() }
        CardFormat.format(disk)
        val fs = BootFs.open(disk)
        val seen = mutableListOf<Long>()
        Mips.restore(fs, z, { n, _ -> seen += n })
        fs.close(); disk.close()
        assertTrue("reconnected $opened times", opened > 3)
        assertTrue(seen.zipWithNext().all { (a, b) -> a <= b })
        val check = BootFs.open(FakeScsi(img).disk())
        for ((n, b) in files) assertArrayEquals(n, b, check.read(n))
        check.close()
    }

    @Test fun aDeadReaderIsGivenUpOnOnceOnly() {
        val img = image(8)
        var opened = 0
        fun card() = FakeScsi(img).also { c -> opened++; c.fail = { true } }.disk()
        val disk = ReconnectingDisk(card(), waitMs = 1) { card() }
        repeat(2) {
            try { disk.writeAligned(0, ByteBuffer.allocate(512)); fail() } catch (e: ReaderLost) { assertTrue(e.message!!.contains("MAX_RECOVERY")) }
        }
        assertEquals(6, opened)
    }

    @Test fun anotherCardIsRefused() {
        val a = image(8); val b = image(16)
        val disk = ReconnectingDisk(FakeScsi(a).also { it.fail = { true } }.disk(), waitMs = 1) { FakeScsi(b).disk() }
        try { disk.writeAligned(0, ByteBuffer.allocate(512)); fail() } catch (e: ReaderLost) { assertTrue(e.message!!.contains("not the same")) }
    }
}
