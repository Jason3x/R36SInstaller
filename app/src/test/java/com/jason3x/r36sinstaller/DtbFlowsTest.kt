package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.data.Asset
import com.jason3x.r36sinstaller.data.ChecksumSource
import com.jason3x.r36sinstaller.data.GitHub
import com.jason3x.r36sinstaller.data.ImageFormat
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.dtb.CloneCatalogParser
import com.jason3x.r36sinstaller.dtb.CloneFlow
import com.jason3x.r36sinstaller.dtb.DarkosenFlow
import com.jason3x.r36sinstaller.dtb.OsDetector
import com.jason3x.r36sinstaller.dtb.Overclock
import com.jason3x.r36sinstaller.dtb.RocknixFlow
import com.jason3x.r36sinstaller.dtb.ZyperBoard
import com.jason3x.r36sinstaller.dtb.ZyperFlow
import com.jason3x.r36sinstaller.usb.FileRawDisk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * Runs each system's DTB flow on a real FAT boot partition. The cards are built by
 * tools/make-test-cards.sh from the systems' repositories (TEST_CARDS points at them).
 */
class DtbFlowsTest {
    private val dir = File(System.getenv("TEST_CARDS") ?: "/nonexistent")

    private fun card(name: String): BootFs {
        val src = File(dir, "$name.img")
        assumeTrue("no test card $src", src.exists())
        val copy = File(dir, "out-$name-${System.nanoTime()}.img")
        src.copyTo(copy, overwrite = true)
        return BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw")))
    }

    @Test fun catalogParsesEveryConsole() {
        val go = File(dir, "config.go")
        assumeTrue(go.exists())
        val text = go.readText()
        val cat = CloneCatalogParser.parse(text)
        assertEquals(Regex("RealName:").findAll(text).count(), cat.consoles.size)
        assertTrue(cat.brands.contains("Clone R36s"))
        val pixel = cat.consoles.first { it.realName == "pixel2s" }
        assertEquals(CloneFlow.CHIP_RK3326S, pixel.chip)
        assertEquals(listOf("logo/480P-270/"), pixel.extraSources)
        assertTrue(cat.consoles.first { it.realName == "r40s" }.brands.size == 2)
    }

    @Test fun cloneFlowWith510AndVoltage() {
        card("clone").use { fs ->
            assertEquals(OsTarget.DARKOS4CLONE, OsDetector.detect(fs))
            assertEquals(listOf("4.4"), CloneFlow.kernels(fs)) // 5.10 is not offered: the console does not boot with it
            assertEquals(listOf("original", "arkos4clone_fix"), CloneFlow.batteries(fs))
            val cat = CloneCatalogParser.parse(File(dir, "config.go").readText())
            val consoles = CloneFlow.consolesOnCard(fs, cat)
            val r36h = consoles.first { it.realName == "r36h" }
            CloneFlow.apply(fs, r36h, "5.10", "original", Overclock(1416, 1296, 600, 786, true)) {}
            assertTrue(fs.read("rk3326-r36h-linux.dtb").contentEquals(fs.read("consoles/r36h/5.10/rk3326-r36h-linux.dtb")))
            assertTrue(fs.read("Image").contentEquals(fs.read("consoles/kernel/5.10/Image")))
            assertFalse(fs.exists("5.10"))
            val ini = fs.readText("boot.ini")
            assertTrue(ini, ini.contains("quiet splash plymouth.ignore-serial-consoles consoleblank=0 max_cpufreq=1416 boot_cpufreq=1296 max_gpufreq=600 max_ddrfreq=786\""))
            assertTrue(ini.contains("load mmc 1:1 \${dtbo_loadaddr} consoles/dtbo/5.10/rk3326-oc-voltage.dtbo"))
            assertTrue(ini.contains("fdt apply \${dtbo_loadaddr}"))
            assertTrue(fs.exists("logo.bmp"))
        }
        // 4.4 with the battery fix, no overclock: the console's boot.ini as is
        card("clone").use { fs ->
            val cat = CloneCatalogParser.parse(File(dir, "config.go").readText())
            val c = CloneFlow.consolesOnCard(fs, cat).first { it.realName == "r36h" }
            CloneFlow.apply(fs, c, "4.4", "arkos4clone_fix", null) {}
            assertTrue(fs.read("rk3326-r36h-linux.dtb").contentEquals(fs.read("consoles/r36h/rk3326-r36h-linux.dtb")))
            assertTrue(fs.read("Image").contentEquals(fs.read("consoles/kernel/arkos4clone_fix/Image")))
            assertEquals(fs.readText("consoles/r36h/boot.ini"), fs.readText("boot.ini"))
        }
    }

    @Test fun darkosenFlow() {
        card("darkosen").use { fs ->
            assertEquals(OsTarget.DARKOSEN, OsDetector.detect(fs))
            val models = DarkosenFlow.models(fs)
            assertTrue(models.size >= 50)
            val m = models.first { it.name == "R36S-V21 2024-12-18 2550" }
            assertEquals("r36s", m.variant)
            DarkosenFlow.apply(fs, m) {}
            val src = "dtb/r36s/${m.name}"
            for (f in listOf("boot.ini", "rg351mp-uboot.dtb", "rk3326-r36s-linux.dtb"))
                assertTrue(f, fs.read(f).contentEquals(fs.read("$src/$f")))
            assertTrue(fs.read("logo.bmp").contentEquals(fs.read("dtb/images/640/logo.bmp")))
            assertTrue(fs.exists("DTBs installed - ${m.name}"))
            assertEquals("1024", DarkosenFlow.imagesFor("HL-R45H-V22 2026-03-09"))
        }
    }

    @Test fun zyperPanel() {
        val t = "# a\r\n#zy_panel=4\r\nzy_panel=0\r\nother=1\r\n"
        assertEquals("0", ZyperFlow.panelIn(t))
        assertEquals("# a\r\n#zy_panel=4\r\nzy_panel=4v22\r\nother=1\r\n", ZyperFlow.withPanel(t, "4v22"))
        assertEquals("# a\r\n#zy_panel=4\r\nother=1\r\n", ZyperFlow.withPanel(t, null))
        assertEquals("x\nzy_panel=2\n", ZyperFlow.withPanel("x", "2"))
        card("zyper").use { fs ->
            assertEquals(OsTarget.ZYPEROS, OsDetector.detect(fs))
            ZyperFlow.apply(fs, ZyperFlow.BOARDS.first { it.id == "v22" })
            assertEquals("4v22", ZyperFlow.panelIn(fs.readText("r36s-boot.txt")))
        }
    }

    /** The DTB tab through the libaums path: FAT changes must be readable back, and fsck-clean. */
    @Test fun zyperThroughScsiDriver() {
        val src = File(dir, "zyper.img")
        assumeTrue(src.exists())
        val copy = File(dir, "out-scsi-${System.nanoTime()}.img")
        src.copyTo(copy)
        BootFs.open(com.jason3x.r36sinstaller.usb.FakeScsi(copy).disk()).use { fs ->
            ZyperFlow.apply(fs, ZyperFlow.BOARDS.first { it.id == "v12-panel0" })
        }
        BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw"))).use { fs ->
            assertEquals("0", ZyperFlow.panelIn(fs.readText("r36s-boot.txt")))
        }
    }

    /** Like ZyperFlasher: the partition name tells the console, even without r36s-boot.txt. */
    @Test fun zyperDetectedByPartitionName() {
        val src = File(dir, "darkosen.img") // any FAT card that isn't ZyperOS
        assumeTrue(src.exists())
        fun relabel(label: String): File {
            val copy = File(dir, "out-label-${System.nanoTime()}.img")
            src.copyTo(copy)
            val disk = FileRawDisk(RandomAccessFile(copy, "rw"))
            val p = com.jason3x.r36sinstaller.usb.PartitionTable.read(disk).first()
            val fs = de.waldheinz.fs.fat.FatFileSystem.read(com.jason3x.r36sinstaller.usb.PartitionDevice(disk, p.startBytes, p.lengthBytes), false)
            fs.volumeLabel = label
            fs.close(); disk.close()
            return copy
        }
        BootFs.open(FileRawDisk(RandomAccessFile(relabel("R36SBOOT"), "rw"))).use { fs ->
            assertEquals("R36SBOOT", fs.label)
            assertEquals(OsTarget.ZYPEROS, OsDetector.detect(fs))
            assertEquals("R36S", OsDetector.zyperConsole(fs))
        }
        BootFs.open(FileRawDisk(RandomAccessFile(relabel("BRICKBOOT"), "rw"))).use { fs ->
            assertEquals("TrimUI Brick", OsDetector.zyperConsole(fs))
        }
        card("darkosen").use { fs -> assertEquals(null, OsDetector.zyperConsole(fs)) }
    }

    @Test fun zyperBoardsFromInstallerSource() {
        val rs = File(dir, "r36s.rs")
        assumeTrue(rs.exists())
        val boards = ZyperFlow.parseBoards(rs.readText())!!
        assertEquals(ZyperFlow.BOARDS.filter { it.group != "panel" }.map { it.id to it.panel }, boards.map { it.id to it.panel })
        card("zyper").use { fs ->
            assertEquals(listOf("0", "1", "2", "3", "4", "4v22"), ZyperFlow.panelsOnCard(fs).map { it.panel })
        }
    }

    @Test fun zyperOwnPartsBoard() {
        val rs = """
            pub const BOARDS: &[Board] = &[
                board("v22", "R36S-V22", "common", "4v22"),
                own_parts("rgb20s", "Powkiddy RGB20S", "common", "rgb20s", "rgb20s"),
                clone("v2p1", "R36S-V12 Variant 2 · Panel 1", true),
            ];
        """.trimIndent()
        val boards = ZyperFlow.parseBoards(rs.replace("];", "board(\"z\", \"Z\", \"other\", \"4\"),\n];"))!!
        val x = boards.first { it.id == "rgb20s" }
        assertEquals("rgb20s", x.parts)
        assertEquals("rgb20s", x.panel)
        assertEquals("rgb20s", ZyperFlow.BOARDS.first { it.id == "rgb20s" }.parts)
        assertEquals("rgb20s", ZyperFlow.parseBoards(rs.replace("];", "own_parts(\"rgb20s\", \"Powkiddy RGB20S\", \"common\", \"rgb20s\", \"rgb20s\"),\n];"))!!.first { it.id == "rgb20s" }.panel)
        val t = "# a\n#zy_panel=4\nzy_panel=0\n"
        val w = ZyperFlow.withBoard(t, x)
        assertEquals("rgb20s", ZyperFlow.partsIn(w))
        assertEquals("rgb20s", ZyperFlow.panelIn(w))
        // another board afterwards: the zy_board line goes
        assertEquals(null, ZyperFlow.partsIn(ZyperFlow.withBoard(w, ZyperFlow.BOARDS.first { it.id == "v22" })))
    }

    @Test fun rocknixPanelOverlayList() {
        val json = """{"assets":[
            {"name":"mipi-panel.dtbo.x35s","size":2717,"browser_download_url":"https://github.com/stolen/rnix/releases/download/panel_overlays/mipi-panel.dtbo.x35s"},
            {"name":"mipi-panel.dtbo.r36s-panel4","size":4865,"browser_download_url":"https://github.com/stolen/rnix/releases/download/panel_overlays/mipi-panel.dtbo.r36s-panel4"},
            {"name":"mipi-panel.dtbo.r36s-panel1","size":1565,"browser_download_url":"https://github.com/stolen/rnix/releases/download/panel_overlays/mipi-panel.dtbo.r36s-panel1"},
            {"name":"README.txt","size":1,"browser_download_url":"https://example.com/README.txt"}]}"""
        val l = com.jason3x.r36sinstaller.data.GitHub.parsePanelOverlays(json)
        assertEquals(listOf("r36s-panel1", "r36s-panel4", "x35s"), l.map { it.label })
        assertEquals(4865L, l[1].size)
        val w = com.jason3x.r36sinstaller.data.GitHub.withR36xx(l)
        assertEquals(listOf("r36s-panel1", "r36s-panel4", "x35s", "r36xx"), w.map { it.label })
        assertEquals(0, w.first { it.label == "r36xx" }.kind)
        assertEquals(w.first { it.label == "r36s-panel4" }.url, w.first { it.label == "r36xx" }.url)
    }

    @Test fun zyperSections() {
        fun sec(id: String) = ZyperFlow.sectionOf(ZyperFlow.BOARDS.first { it.id == id })
        assertEquals(ZyperFlow.Section.ORIGINAL, sec("y02"))
        assertEquals(ZyperFlow.Section.ORIGINAL, sec("r36xx-v21"))
        assertEquals(ZyperFlow.Section.ORIGINAL, sec("v22"))
        assertEquals(ZyperFlow.Section.PLUS, sec("plus-v20"))
        assertEquals(ZyperFlow.Section.PLUS, sec("hl-r36h-v21"))
        assertEquals(ZyperFlow.Section.BRANDS, sec("rgb20s"))
        assertEquals(ZyperFlow.Section.CLONE, sec("v2p1"))
        assertEquals(ZyperFlow.Section.CLONE_OTHER, sec("g80p8"))
        assertEquals(ZyperFlow.Section.CLONE_OTHER, sec("ultrav2"))
        // a board or clone this app does not know yet still lands somewhere
        assertEquals(ZyperFlow.Section.BRANDS, ZyperFlow.sectionOf(ZyperBoard("new", "New", "common", "4")))
        assertEquals(ZyperFlow.Section.CLONE, ZyperFlow.sectionOf(ZyperBoard("clone-x1", "Clone x1", "clone", null, clone = "x1")))
        assertEquals(ZyperFlow.Section.CLONE_OTHER, ZyperFlow.sectionOf(ZyperBoard("clone-k36p9", "Clone k36p9", "clone", null, clone = "k36p9")))
        // every board of the list is in a section, none twice
        val all = ZyperFlow.BOARDS.filter { it.group != "panel" }
        assertEquals(all.size, all.groupBy(ZyperFlow::sectionOf).values.sumOf { it.size })
    }

    @Test fun zyperCloneAndHandheldLines() {
        val t = "# help\n#zy_panel=4\n#zy_clone=v2p1\nzy_panel=0\nzy_audio=SPK\n"
        val clone = ZyperFlow.BOARDS.first { it.id == "v2p1" }
        assertEquals("v2p1", clone.clone)
        val c = ZyperFlow.withBoard(t, clone)
        assertEquals("# help\n#zy_panel=4\n#zy_clone=v2p1\nzy_clone=v2p1\nzy_audio=SPK\n", c)
        assertEquals("clone v2p1", ZyperFlow.currentIn(c))
        // back to a genuine board: the clone line goes, the panel comes
        val g = ZyperFlow.withBoard(c, ZyperFlow.BOARDS.first { it.id == "hl-r36h-v21" })
        assertEquals("4v22", ZyperFlow.panelIn(g)); assertEquals(null, ZyperFlow.cloneIn(g)); assertEquals("r36h", ZyperFlow.handheldIn(g))
        // and a board with no handheld takes the line out again
        assertEquals(null, ZyperFlow.handheldIn(ZyperFlow.withBoard(g, ZyperFlow.BOARDS.first { it.id == "v22" })))
        val known = ZyperFlow.BOARDS
        val names = ZyperFlow.cloneBoards(listOf("zzz", "v3pa", "v1p3a"), known)
        assertEquals(listOf("v1p3a", "v3pa", "zzz"), names.map { it.clone })
        assertEquals("Clone zzz", names.last().name)
    }

    @Test fun cloneConsoleAddedByItsCreator() {
        card("clone").use { fs ->
            val cat = CloneCatalogParser.parse(File(dir, "config.go").readText())
            fs.write("consoles/brandnew/rk3326-brandnew-linux.dtb", byteArrayOf(1, 2, 3))
            fs.write("consoles/brandnew/boot.ini", fs.read("consoles/r36h/boot.ini"))
            fs.write("consoles/just-a-test/readme.txt", byteArrayOf(9))
            val all = CloneFlow.consolesOnCard(fs, cat)
            val added = all.first { it.realName == "brandnew" }
            assertFalse(added.known)
            assertTrue(all.first { it.realName == "r36h" }.known)
            assertTrue(all.none { it.realName == "just-a-test" })
            CloneFlow.apply(fs, added, "4.4", "original", null) {}
            assertTrue(fs.read("rk3326-brandnew-linux.dtb").contentEquals(byteArrayOf(1, 2, 3)))
        }
    }

    @Test fun rocknixExtlinux() {
        card("rocknix").use { fs ->
            assertEquals(OsTarget.ROCKNIX, OsDetector.detect(fs))
            assertEquals(listOf("r36s"), RocknixFlow.devices(fs))
            assertEquals(null, RocknixFlow.current(fs))
            RocknixFlow.apply(fs, "r36s")
            assertEquals("rk3326-gameconsole-r36s", RocknixFlow.current(fs))
            RocknixFlow.apply(fs, null)
            assertEquals(null, RocknixFlow.current(fs))
            RocknixFlow.installPanelOverlay(fs, "new".toByteArray())
            assertEquals("new", fs.readText("overlays/mipi-panel.dtbo"))
            assertEquals("o\n", fs.readText("overlays/mipi-panel.dtbo.orig"))
        }
    }

    @Test fun releaseAssets() {
        val a = listOf(
            Asset("ROCKNIX-RK3326.aarch64-20261201-b.img.gz", 1, "u1"),
            Asset("ROCKNIX-RK3326.aarch64-20261201-b.img.gz.sha256", 1, "u2"),
            Asset("ROCKNIX-RK3588.aarch64-20261201.img.gz", 1, "u3"),
        )
        val r = GitHub.groupImages(OsTarget.ROCKNIX, "t", false, a)
        assertEquals(1, r.size)
        assertEquals(ChecksumSource.SingleFile("u2"), r[0].checksumSource)
        val split = GitHub.groupImages(OsTarget.ARKOS4CLONE, "t", false, listOf(
            Asset("ArkOS4Clone-x.img.7z.002", 1, "b"), Asset("ArkOS4Clone-x.img.7z.001", 1, "a"),
            Asset("dArkOS4Clone-x.img.xz", 1, "c")))
        assertEquals(listOf("a", "b"), split.single().parts.map { it.url })
        assertEquals(ImageFormat.SEVEN_ZIP, ImageFormat.of(split.single().displayName))
        assertEquals("c", GitHub.groupImages(OsTarget.DARKOS4CLONE, "t", false, listOf(Asset("dArkOS4Clone-x.img.xz", 1, "c"))).single().parts[0].url)
        assertNotNull(GitHub.parseChecksum("${"a".repeat(64)}  ZyperOS-v1-r36s.img.xz\n", "ZyperOS-v1-r36s.img.xz"))
        assertEquals(1, GitHub.groupImages(OsTarget.ZYPEROS, "t", true, listOf(
            Asset("ZyperOS-v1.1.1-r36s.img.xz", 1, "z"), Asset("ZyperOS-v1.1.1-brick.img.xz", 1, "y"))).size)
    }
}
