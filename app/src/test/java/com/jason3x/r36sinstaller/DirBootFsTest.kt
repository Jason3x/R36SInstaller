package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.DirBootFs
import java.io.File
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class DirBootFsTest {
    private fun tmp() = kotlin.io.path.createTempDirectory("dirbootfs").toFile()

    @Test fun readsWritesAndMatchesCaseLikeFat() {
        val root = tmp()
        try {
            val fs = DirBootFs(root)
            fs.writeText("Consoles/r36h/boot.ini", "a")
            assertTrue(fs.isFile("consoles/R36H/BOOT.INI"))
            assertEquals("a", fs.readText("CONSOLES/r36h/boot.ini"))
            // Writing with other casing reuses the folders already there
            fs.writeText("consoles/r36h/x.dtb", "b")
            assertEquals(listOf("Consoles"), root.list()!!.toList())
            assertEquals(listOf("boot.ini", "x.dtb"), fs.listFiles("consoles/r36h"))
            assertEquals(listOf("r36h"), fs.listDirs("consoles"))
            fs.copyDirContents("consoles", "backup")
            assertEquals("b", fs.readText("backup/r36h/x.dtb"))
            fs.delete("consoles")
            assertFalse(fs.exists("consoles/r36h"))
            assertTrue(fs.repairDamaged().isEmpty())
        } finally { root.deleteRecursively() }
    }
}
