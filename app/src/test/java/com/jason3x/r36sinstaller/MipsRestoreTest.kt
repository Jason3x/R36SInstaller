package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.mips.CardFormat
import com.jason3x.r36sinstaller.mips.Mips
import com.jason3x.r36sinstaller.usb.FileRawDisk
import com.jason3x.r36sinstaller.usb.PartitionTable
import java.io.File
import java.io.RandomAccessFile
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MipsRestoreTest {
    private fun archive(f: File, wrapper: String, big: ByteArray) {
        SevenZOutputFile(f).use { o ->
            fun add(name: String, data: ByteArray) {
                val e = SevenZArchiveEntry(); e.name = name; e.size = data.size.toLong()
                o.putArchiveEntry(e); o.write(data); o.closeArchiveEntry()
            }
            add("${wrapper}cubegm/dtb.bin", ByteArray(2048) { it.toByte() })
            add("${wrapper}cubegm/pagefile.sys", big)
            add("${wrapper}GBA/Mario (USA).gba", "rom".toByteArray())
            add("${wrapper}empty.txt", ByteArray(0))
        }
    }

    @Test fun formatThenRestoreGivesAReadableFat32Card() {
        val dir = kotlin.io.path.createTempDirectory("mr").toFile()
        val img = File(dir, "card.img")
        RandomAccessFile(img, "rw").use { it.setLength(256L shl 20) }
        val big = ByteArray(40 shl 20) { (it * 31).toByte() }
        val z = File(dir, "b.7z"); archive(z, "SF3000_sdcard/", big)
        FileRawDisk(RandomAccessFile(img, "rw")).use { CardFormat.format(it) }
        FileRawDisk(RandomAccessFile(img, "rw")).use { disk ->
            val p = PartitionTable.read(disk)
            assertEquals(1, p.size); assertEquals("0x0c", p[0].type); assertEquals(1L shl 20, p[0].startBytes)
            val fs = BootFs.open(disk)
            Mips.restore(fs, z)
            fs.close()
        }
        FileRawDisk(RandomAccessFile(img, "rw")).use { disk ->
            val fs = BootFs.open(disk)
            assertArrayEquals(ByteArray(2048) { it.toByte() }, fs.read("cubegm/dtb.bin"))
            assertArrayEquals(big, fs.read("cubegm/pagefile.sys"))
            assertEquals("rom", fs.readText("GBA/Mario (USA).gba"))
            assertTrue(fs.isFile("empty.txt"))
            assertTrue(!fs.exists("SF3000_sdcard"))
            fs.close()
        }
        dir.deleteRecursively()
    }

    @Test fun wrapperAndPathRules() {
        assertEquals("A/", Mips.wrapperFolder(listOf("A/x", "A/b/y")))
        assertEquals("", Mips.wrapperFolder(listOf("A/x", "B/y")))
        assertEquals("", Mips.wrapperFolder(listOf("A/x", "root.txt")))
        assertEquals("b/y", Mips.cardPath("A/b/y", "A/"))
        assertNull(Mips.cardPath("A/../../etc/x", "A/"))
    }
}
