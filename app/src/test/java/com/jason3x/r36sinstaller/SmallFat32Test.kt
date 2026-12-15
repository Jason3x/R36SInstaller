package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.usb.FileRawDisk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * A boot partition that is a FAT32 volume with fewer than 65525 clusters (mkfs.vfat -F 32 -s 8 on
 * 100 MB) was read as FAT16 ("boot sector says there are 0 sectors per FAT") and the card was not found.
 */
class SmallFat32Test {
    @Test fun smallFat32IsOpenedAndRecognised() {
        val src = File(System.getenv("TEST_CARDS") ?: "/nonexistent", "f32small.img")
        assumeTrue(src.exists())
        val copy = File.createTempFile("f32small", ".img"); src.copyTo(copy, true)
        val fs = BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw")))
        assertEquals("SMALLBOOT", fs.label)
        assertTrue(fs.isFile("KERNEL"))
        // and it can be written to and read back
        fs.write("overlays/mipi-panel.dtbo", ByteArray(300) { it.toByte() })
        fs.flush()
        assertEquals(300, fs.read("overlays/mipi-panel.dtbo").size)
        fs.close()
        val again = BootFs.open(FileRawDisk(RandomAccessFile(copy, "r")))
        assertEquals(300, again.read("overlays/mipi-panel.dtbo").size)
        copy.delete()
    }

    /** "cluster 267 is free": a file entry left pointing at clusters the FAT says are free must not block a new write. */
    @Test fun danglingEntryIsReplaced() {
        val src = File(System.getenv("TEST_CARDS") ?: "/nonexistent", "dangling.img")
        assumeTrue(src.exists())
        val copy = File.createTempFile("dangling", ".img"); src.copyTo(copy, true)
        BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw"))).use { fs ->
            com.jason3x.r36sinstaller.dtb.RocknixFlow.installPanelOverlay(fs, ByteArray(4865) { (it % 251).toByte() })
            fs.flush()
            assertEquals(4865, fs.read("overlays/mipi-panel.dtbo").size)
            // nothing was "backed up" from the damaged file, and no two files share clusters
            assertTrue(!fs.isFile("overlays/mipi-panel.dtbo.orig"))
            assertTrue(fs.read("overlays/mipi-panel.dtbo").contentEquals(ByteArray(4865) { (it % 251).toByte() }))
            // and the same again, now with a good file already there
            com.jason3x.r36sinstaller.dtb.RocknixFlow.installPanelOverlay(fs, ByteArray(100))
            assertEquals(100, fs.read("overlays/mipi-panel.dtbo").size)
        }
        copy.delete()
    }

    /** "cluster 6 is free": a folder whose clusters the FAT says are free must read as missing and be replaced on write. */
    @Test fun danglingFolderIsReplaced() {
        val src = File(System.getenv("TEST_CARDS") ?: "/nonexistent", "danglingdir.img")
        assumeTrue(src.exists())
        val copy = File.createTempFile("danglingdir", ".img"); src.copyTo(copy, true)
        BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw"))).use { fs ->
            assertTrue(!fs.isFile("overlays/mipi-panel.dtbo"))
            com.jason3x.r36sinstaller.dtb.RocknixFlow.installPanelOverlay(fs, ByteArray(4865) { (it % 251).toByte() })
            fs.flush()
            assertTrue(fs.isDir("overlays"))
            assertTrue(fs.read("overlays/mipi-panel.dtbo").contentEquals(ByteArray(4865) { (it % 251).toByte() }))
        }
        copy.delete()
    }

    @Test fun repairRemovesDamagedEntries() {
        val src = File(System.getenv("TEST_CARDS") ?: "/nonexistent", "dangling.img")
        assumeTrue(src.exists())
        val copy = File.createTempFile("repair", ".img"); src.copyTo(copy, true)
        BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw"))).use { fs ->
            assertEquals(listOf("overlays/mipi-panel.dtbo"), fs.repairDamaged().map { it.lowercase() })
            fs.flush()
            assertEquals(emptyList<String>(), fs.listFiles("overlays"))
            assertEquals(emptyList<String>(), fs.repairDamaged())
        }
        copy.delete()
    }
}
