package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.usb.FileRawDisk
import org.junit.Assert.assertArrayEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A card that Android checked after the write: its fsck changed FAT 0 only (the "clean" flag). */
class FatCopiesTest {
    @Test fun differingCopies() {
        val src = File(System.getenv("TEST_CARDS") ?: "/nonexistent", "clone.img")
        assumeTrue(src.isFile)
        val copy = File.createTempFile("fatcopies", ".img").also { src.copyTo(it, true); it.deleteOnExit() }
        RandomAccessFile(copy, "rw").use { raf ->
            val mbr = ByteArray(512).also { raf.seek(0); raf.readFully(it) }
            val start = ByteBuffer.wrap(mbr).order(ByteOrder.LITTLE_ENDIAN).getInt(446 + 8).toLong() * 512
            val bs = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN).also { raf.seek(start); raf.readFully(it.array()) }
            val fat0 = start + (bs.getShort(14).toLong() and 0xffff) * 512
            val fatLen = bs.getInt(36).toLong() * 512
            // Entry 1 of FAT 0 loses its "clean shutdown" bit; FAT 1 keeps it
            raf.seek(fat0 + 7); val b = raf.read(); raf.seek(fat0 + 7); raf.write(b xor 0x08)
            BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw"))).use { fs ->
                check(fs.isDir("consoles")) { "boot partition not read" }
                fs.writeText("r36-fat-test.txt", "ok")
                fs.flush()
            }
            val a = ByteArray(fatLen.toInt()).also { raf.seek(fat0); raf.readFully(it) }
            val c = ByteArray(fatLen.toInt()).also { raf.seek(fat0 + fatLen); raf.readFully(it) }
            assertArrayEquals("FAT copies back in step after a change", a, c)
        }
    }
}
