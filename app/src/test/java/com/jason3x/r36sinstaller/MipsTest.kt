package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.DirBootFs
import com.jason3x.r36sinstaller.mips.Mips
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MipsTest {
    private val manifest = """
        {"schema":1,"devices":[
          {"id":"sf3000","name":"SF3000","installFirst":"sf3000","note":"",
           "backup":{"url":"https://example.com/sf3000.7z","file":"sf3000.7z","format":"7z","size":1234,
                     "sha256":"${"a".repeat(64)}"}},
          {"id":"gb350","name":"GB350","installFirst":"gb350","note":"x",
           "backup":{"url":null,"file":null,"format":null,"size":null,"sha256":null}}
        ]}"""

    @Test fun manifestListsDevicesWithAndWithoutBackup() {
        val d = Mips.parseManifest(manifest)
        assertEquals(listOf("sf3000", "gb350"), d.map { it.id })
        assertTrue(d[0].hasBackup)
        assertEquals("sf3000.7z", d[0].choice()!!.parts.single().name)
        assertEquals("a".repeat(64), d[0].choice()!!.parts.single().sha256)
        assertFalse(d[1].hasBackup)
        assertNull(d[1].choice())
    }

    @Test fun onlyTheFullPackageIsTakenNotTheUpdate() {
        assertTrue(Mips.isPackage("TreeFrogUI_1.8.0.zip"))
        assertFalse(Mips.isPackage("update.zip"))
        assertFalse(Mips.isPackage("TreeFrogUI_update_1.8.0.zip"))
        assertFalse(Mips.isPackage("notes.txt"))
    }

    private fun zip(f: File, vararg entries: Pair<String, String>) {
        ZipOutputStream(f.outputStream()).use { z ->
            for ((n, c) in entries) { z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() }
        }
    }

    @Test fun copiesTheFoldersThenTheBootFilesOfTheDeviceOnly() {
        val dir = kotlin.io.path.createTempDirectory("mips").toFile()
        try {
            val z = File(dir, "p.zip")
            zip(
                z,
                "TreeFrogUI_1.8/cubegm/menu.bin" to "menu",
                "TreeFrogUI_1.8/frogui/ui.cfg" to "cfg",
                "TreeFrogUI_1.8/roms/GBA/readme.txt" to "gba",
                "TreeFrogUI_1.8/MD/x.bin" to "md",
                "TreeFrogUI_1.8/docs/guide.pdf" to "doc",
                "TreeFrogUI_1.8/install_first/sf3000/cores/libemu_md.so" to "launcher",
                "TreeFrogUI_1.8/install_first/sf3000/autorun.txt" to "run",
                "TreeFrogUI_1.8/install_first/r36sx/cores/libemu_md.so" to "other",
            )
            val card = File(dir, "card").apply { mkdirs() }
            val order = ArrayList<String>()
            DirBootFs(card).use { fs ->
                Mips.install(fs, z, "sf3000", { _, _ -> }, { order += it })
                assertEquals("menu", fs.readText("cubegm/menu.bin"))
                assertEquals("cfg", fs.readText("frogui/ui.cfg"))
                assertEquals("gba", fs.readText("roms/GBA/readme.txt"))
                assertEquals("md", fs.readText("MD/x.bin"))
                assertEquals("launcher", fs.readText("cores/libemu_md.so"))
                assertEquals("run", fs.readText("autorun.txt"))
                assertFalse(fs.exists("docs"))
                assertFalse(fs.exists("install_first"))
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun bootFilesComeLastAndAPackageAtTheRootWorks() {
        val plan = Mips.plan(listOf("install_first/gb350/a", "cubegm/x", "frogui/y", "roms/z"), "gb350")!!
        assertEquals("a", plan.last().second)
        assertEquals(setOf("cubegm/x", "frogui/y", "roms/z"), plan.dropLast(1).map { it.second }.toSet())
    }

    @Test fun aPackageWithoutTheDeviceIsRefused() {
        assertNull(Mips.plan(listOf("install_first/sf3000/a", "cubegm/x"), "gb350"))
        assertNull(Mips.plan(listOf("cubegm/x"), "sf3000"))
        assertNotNull(Mips.plan(listOf("install_first/SF3000/a"), "sf3000"))
    }

    @Test fun everyTabStringExistsInEveryLanguage() {
        val res = File("src/main/res")
        val kt = File("src/main/java/com/jason3x/r36sinstaller/ui/MipsScreen.kt").readText()
        val names = Regex("""R\.string\.(r36_mips_[a-z0-9_]+)""").findAll(kt).map { it.groupValues[1] }.toSet()
        val folders = res.listFiles { f -> f.isDirectory && File(f, "r36_strings.xml").exists() }!!
        for (dir in folders) {
            val xml = File(dir, "r36_strings.xml").readText()
            for (n in names) assert(xml.contains("name=\"$n\"")) { "${dir.name} misses $n" }
        }
    }
}
