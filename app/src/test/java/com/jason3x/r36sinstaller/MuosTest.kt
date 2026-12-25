package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.dtb.DirBootFs
import com.jason3x.r36sinstaller.dtb.MuosFlow
import com.jason3x.r36sinstaller.dtb.OsDetector
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MuosTest {
    private val models = "r36s-v12-panel-3a-clone\tR36S-V12 Variant 1 Panel 3 A (clone)\tuboot-0123456789ab.dtb\r\n# comment\r\nr36s-v21-2547\tR36S-V21 2547\t\r\nbad id\tx\t\r\n"
    private fun card(block: (DirBootFs, File) -> Unit) {
        val root = kotlin.io.path.createTempDirectory("muos").toFile()
        try {
            File(root, "models.txt").writeText(models); File(root, "select-model.sh").writeText("#!/bin/sh\n")
            DirBootFs(root).use { block(it, root) }
        } finally { root.deleteRecursively() }
    }

    @Test fun onlyTheCardImageIsOffered() {
        val p = OsTarget.MUOS
        assertTrue(p.matches("MustardOS-R36S-port-1.3.3.img.xz"))
        for (n in listOf("MustardOS-R36S-port-1.3.3.p2.img.gz", "MustardOS-R36S-port-1.3.3.img.xz.sha256", "MustardOS-R36S-port-1.3.3.p2.img.sha256", "source.tar.gz"))
            assertFalse(n, p.matches(n))
    }

    @Test fun readsTheModelListAndDetectsTheCard() = card { fs, _ ->
        val m = MuosFlow.modelsOnCard(fs)
        assertEquals(2, m.size)
        assertEquals("uboot-0123456789ab.dtb", m[0].uboot); assertEquals("", m[1].uboot)
        assertEquals(OsTarget.MUOS, OsDetector.detect(fs))
        assertNull(MuosFlow.current(fs))
    }

    @Test fun appliesAModelWithItsUbootFile() = card { fs, root ->
        File(root, "uboot-0123456789ab.dtb").writeBytes(byteArrayOf(1, 2, 3))
        File(root, "model.txt.failed").writeText("old")
        MuosFlow.apply(fs, MuosFlow.modelsOnCard(fs)[0])
        assertEquals("r36s-v12-panel-3a-clone\n", File(root, "model.txt").readText())
        assertTrue(File(root, MuosFlow.UBOOT).readBytes().contentEquals(byteArrayOf(1, 2, 3)))
        assertFalse(File(root, "model.txt.failed").exists())
        assertEquals("r36s-v12-panel-3a-clone", MuosFlow.current(fs))
        MuosFlow.apply(fs, MuosFlow.modelsOnCard(fs)[1])
        assertEquals("r36s-v21-2547", MuosFlow.current(fs))
    }

    @Test fun refusesWhenTheUbootFileIsMissing() = card { fs, root ->
        try { MuosFlow.apply(fs, MuosFlow.modelsOnCard(fs)[0]); fail() } catch (e: IllegalStateException) { }
        assertFalse(File(root, "model.txt").exists())
    }
}
