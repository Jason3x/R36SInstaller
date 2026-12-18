package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.data.Asset
import com.jason3x.r36sinstaller.data.ChecksumSource
import com.jason3x.r36sinstaller.data.GitHub
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.dtb.DirBootFs
import com.jason3x.r36sinstaller.dtb.OsDetector
import com.jason3x.r36sinstaller.dtb.ZenithFlow
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ZenithTest {
    private val conf = "DEFAULT ROCKNIX\nLABEL ROCKNIX\n  LINUX /KERNEL\n  FDT /rk3326-gameconsole-r36ultra.dtb\n  APPEND boot=LABEL=ROCKNIX quiet\n"
    private fun catalog() = ZenithFlow.parseCatalog(File("src/main/assets/zenith_catalog.json").readText())
    private fun card(block: (DirBootFs, File) -> Unit) {
        val root = kotlin.io.path.createTempDirectory("zenith").toFile()
        try { DirBootFs(root).use { block(it, root) } } finally { root.deleteRecursively() }
    }

    @Test fun catalogHasEveryFamilyAndModel() {
        val c = catalog()
        assertEquals(86, c.size)
        assertEquals(16, c.map { it.family }.distinct().size)
        assertTrue(c.all { ZenithFlow.validDtbName(it.dtb) && it.name.isNotBlank() && it.familyName.isNotBlank() })
        assertEquals(77, c.map { it.dtb.lowercase() }.distinct().size)
    }

    @Test fun withDtbReplacesInsertsAndCleans() {
        assertEquals(conf.replace("r36ultra", "r36s"), ZenithFlow.withDtb(conf, "rk3326-gameconsole-r36s.dtb").let { it.replace("rk3326-gameconsole-r36s.dtb", "rk3326-gameconsole-r36s.dtb") }.let { conf.replace("rk3326-gameconsole-r36ultra.dtb", "rk3326-gameconsole-r36s.dtb") })
        val crlf = "LABEL ROCKNIX  \r\n  LINUX /KERNEL \r\n  FDT /old.dtb   \r\n  APPEND x\r\n"
        val out = ZenithFlow.withDtb(crlf, "new.dtb")
        assertFalse(out.contains('\r'))
        assertTrue(out.contains("FDT /new.dtb\n"))
        assertFalse(out.lines().any { it != it.trimEnd() })
        assertTrue(out.endsWith("\n") && !out.endsWith("\n\n"))
        val noFdt = ZenithFlow.withDtb("LABEL ROCKNIX\n  LINUX /KERNEL\n  APPEND x\n", "a.dtb")
        assertEquals(listOf("LABEL ROCKNIX", "  LINUX /KERNEL", "  FDT /a.dtb", "  APPEND x"), noFdt.trimEnd().lines())
    }

    @Test fun rejectsBadNames() {
        assertFalse(ZenithFlow.validDtbName("a b.dtb")); assertFalse(ZenithFlow.validDtbName("../a.dtb")); assertFalse(ZenithFlow.validDtbName(".dtb")); assertFalse(ZenithFlow.validDtbName("a.dtbo"))
    }

    @Test fun readsModelsOnCardAndAppliesWithBackup() = card { fs, root ->
        fs.writeText("extlinux/extlinux.conf", conf)
        fs.writeText("rk3326-gameconsole-r36ultra.dtb", "x")
        fs.writeText("rk3326-gameconsole-r36s.dtb", "x")
        fs.writeText("my-own-console.dtb", "x")
        val cat = catalog()
        val models = ZenithFlow.modelsOnCard(fs, cat)
        assertTrue(models.any { it.dtb == "rk3326-gameconsole-r36ultra.dtb" })
        val extra = models.single { it.family == ZenithFlow.FAMILY_CARD }
        assertEquals("my-own-console.dtb", extra.dtb)
        assertEquals("rk3326-gameconsole-r36ultra.dtb", ZenithFlow.currentDtb(fs))

        ZenithFlow.apply(fs, "my-own-console.dtb")
        assertEquals("my-own-console.dtb", ZenithFlow.currentDtb(fs))
        assertEquals(1, root.resolve("extlinux/backups").list()!!.size)
        assertTrue(fs.readText("extlinux/backups/" + fs.listFiles("extlinux/backups").single()).contains("r36ultra"))
        assertTrue(fs.readText("extlinux/extlinux.conf").contains("APPEND boot=LABEL=ROCKNIX quiet"))
    }

    @Test fun refusesADtbThatIsNotOnTheCard() = card { fs, _ ->
        fs.writeText("extlinux/extlinux.conf", conf)
        try { ZenithFlow.apply(fs, "nope.dtb"); fail() } catch (_: IllegalStateException) {}
        assertEquals(conf, fs.readText("extlinux/extlinux.conf"))
        assertFalse(fs.exists("extlinux/backups"))
    }

    @Test fun keepsOnly30Backups() = card { fs, _ ->
        fs.writeText("extlinux/extlinux.conf", conf)
        fs.writeText("a.dtb", "x"); fs.writeText("b.dtb", "x")
        repeat(34) { ZenithFlow.apply(fs, if (it % 2 == 0) "a.dtb" else "b.dtb") }
        assertEquals(30, fs.listFiles("extlinux/backups").size)
    }

    @Test fun detectsZenithCardsOnly() {
        card { fs, _ ->
            fs.writeText("extlinux/extlinux.conf", conf); fs.writeText("KERNEL", "k")
            assertEquals(OsTarget.ROCKNIX, OsDetector.detect(fs))
            fs.writeText("zenith-features.txt", "dtb-probe=1")
            assertEquals(OsTarget.ZENITH, OsDetector.detect(fs))
        }
        card { fs, _ ->
            fs.writeText("extlinux/extlinux.conf", "# Zenith\n$conf"); fs.writeText("KERNEL", "k")
            assertEquals(OsTarget.ZENITH, OsDetector.detect(fs))
        }
    }

    @Test fun imageMatchingAndChecksums() {
        assertTrue(OsTarget.ZENITH.matches("Zenith-v0.3.0-20261118-RK3326.img.gz"))
        assertTrue(OsTarget.ZENITH.matches("AURKNIX-RK3326.aarch64-20261112.img.gz"))
        assertFalse(OsTarget.ZENITH.matches("AURKNIX-RK3326.aarch64-20261118.tar"))
        assertFalse(OsTarget.ZENITH.matches("Zenith-v0.3.0-20261118-RK3326.img.gz.sha256"))
        assertTrue(OsTarget.ZENITH.betaLabel && OsTarget.ZENITH.includePrereleases && !OsTarget.ZYPEROS.betaLabel)
        val img = "Zenith-v0.3.0-20261118-RK3326.img.gz"
        val l = GitHub.groupImages(OsTarget.ZENITH, "20261118", true, listOf(
            Asset("AURKNIX-RK3326.aarch64-20261118.tar", 1, "u1"), Asset("AURKNIX-RK3326.aarch64-20261118.tar.sha256", 1, "u2"),
            Asset(img, 1, "u3"), Asset("$img.sha256", 1, "u4")))
        assertEquals(1, l.size)
        assertTrue(l[0].prerelease)
        assertEquals(ChecksumSource.SingleFile("u4"), l[0].checksumSource)
        assertNull(GitHub.groupImages(OsTarget.ZENITH, "t", false, listOf(Asset("x.tar", 1, "u"))).firstOrNull())
    }
}
