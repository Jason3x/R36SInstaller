package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.BootFs
import com.jason3x.r36sinstaller.mips.Arcadia
import com.jason3x.r36sinstaller.usb.FileRawDisk
import com.jason3x.r36sinstaller.usb.Sector0
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcadiaTest {
    private fun tmp() = kotlin.io.path.createTempDirectory("arc").toFile()

    @Test fun scrambleIsItsOwnInverse() {
        val s = ByteArray(512) { (it * 7).toByte() }
        assertArrayEquals(s, Sector0.xor(Sector0.xor(s)))
        
    }

    @Test fun newCardLayoutAndFlag() {
        val dir = tmp(); val img = File(dir, "c.img")
        RandomAccessFile(img, "rw").use { it.setLength(1536L shl 20) }
        FileRawDisk(RandomAccessFile(img, "rw")).use { Arcadia.formatNewCard(it) }
        // sector 0 on the card: scrambled, flag 69 96 at 444-445, no plain 55AA
        val raw = ByteArray(512); RandomAccessFile(img, "r").use { it.readFully(raw) }
        assertEquals(0x69, raw[444].toInt() and 0xff); assertEquals(0x96, raw[445].toInt() and 0xff)
        assertTrue((raw[510].toInt() and 0xff) != 0x55)
        val plain = Sector0.xor(raw)
        assertEquals(0x0C, plain[450].toInt()); assertEquals(0x55, plain[510].toInt() and 0xff)
        // the console's reader (and ours) finds the CUBEGM folder
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            assertTrue(fs.isDir("CUBEGM"))
            fs.close()
        }
        dir.deleteRecursively()
    }

    private fun hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun installOnNewCardThenOverStock() {
        val dir = tmp(); val img = File(dir, "c.img")
        RandomAccessFile(img, "rw").use { it.setLength(1536L shl 20) }
        val root = ByteArray(40 shl 20) { (it * 13 + 1).toByte() }
        val data = ByteArray(6 shl 20) { (it * 5).toByte() }
        val gz = File(dir, "nzroot.gz"); GZIPOutputStream(gz.outputStream()).use { it.write(root) }
        val dataF = File(dir, "nzdata.img"); dataF.writeBytes(data)
        val board = byteArrayOf(0xD0.toByte(), 0x0D, 0xFE.toByte(), 0xED.toByte()) + ByteArray(100)
        val pack = Arcadia.Pack(ByteArray(112) { 1.toByte() }, ByteArray(2000) { 2.toByte() }, ByteArray(300000) { 3.toByte() }, "2.1.6\n".toByteArray(), board)
        assertNull(Arcadia.boardProblem(board))
        assertNotNull(Arcadia.boardProblem(ByteArray(100)))
        FileRawDisk(RandomAccessFile(img, "rw")).use { Arcadia.formatNewCard(it) }
        val job = Arcadia.Job(pack, gz, dataF, board, true, true, root.size.toLong(), hex(root), hex(data))
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            Arcadia.install(fs, job)
            fs.close()
        }
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            assertArrayEquals(root, fs.read("nzeus/nzroot.img"))
            assertArrayEquals(data, fs.read("nzeus/nzdata.img"))
            assertArrayEquals(board, fs.read("cubegm/Bubbles.scr"))
            assertTrue(fs.isFile("nzeus/new-card")); assertTrue(fs.isFile("nzeus/rescue-card"))
            assertEquals("2.1.6\n", fs.readText("nzeus/VERSION"))
            assertArrayEquals(ByteArray(300000) { 3.toByte() }, fs.read("cubegm/advapi32.dll"))
            assertNull(Arcadia.stockProblem(fs))
            // over a stock card: the console's own files go to nzeus/backup, the games stay
            fs.write("cubegm/advapi32.dll", ByteArray(500) { 9.toByte() }); fs.write("cubegm/ApplicationFrame.dll", ByteArray(50) { 8.toByte() })
            fs.write("GBA/game.gba", ByteArray(1000) { 4.toByte() })
            for (n in listOf("backup", "new-card", "rescue-card", "VERSION", "nzroot.img", "nzdata.img", "install-log.txt")) if (fs.isFile("nzeus/$n") || fs.isDir("nzeus/$n")) fs.delete("nzeus/$n")
            fs.close()
        }
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            Arcadia.install(fs, Arcadia.Job(pack, gz, null, null, false, false, root.size.toLong(), hex(root), hex(data)))
            assertArrayEquals(ByteArray(500) { 9.toByte() }, fs.read("nzeus/backup/advapi32.dll"))
            assertTrue(fs.readText("nzeus/backup/SHA256SUMS").contains(hex(ByteArray(500) { 9.toByte() })))
            assertEquals(1000, fs.read("GBA/game.gba").size)
            assertEquals(root.size.toLong(), fs.fileSize("nzeus/nzroot.img"))
            fs.close()
        }
        // a wrong SHA-256 is refused
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            val bad = Arcadia.Job(pack, gz, null, null, false, false, root.size.toLong(), "00".repeat(32), hex(data))
            assertNotNull(runCatching { Arcadia.install(fs, bad) }.exceptionOrNull())
            fs.close()
        }
        dir.deleteRecursively()
    }

    @Test fun aFileOverTwoGigabytesGoesThrough() {
        val dir = tmp(); val img = File(dir, "c.img")
        val size = 2_300_000_000L
        RandomAccessFile(img, "rw").use { it.setLength(3_200_000_000L) }
        val block = ByteArray(1 shl 20) { (it * 31 + 7).toByte() }
        val md = MessageDigest.getInstance("SHA-256")
        val gz = File(dir, "big.gz")
        GZIPOutputStream(gz.outputStream().buffered(1 shl 20)).use { o ->
            var left = size
            var i = 0
            while (left > 0) { val n = minOf(left, block.size.toLong()).toInt(); block[0] = i++.toByte(); md.update(block, 0, n); o.write(block, 0, n); left -= n }
        }
        val sha = md.digest().joinToString("") { "%02x".format(it) }
        val board = byteArrayOf(0xD0.toByte(), 0x0D, 0xFE.toByte(), 0xED.toByte()) + ByteArray(100)
        val pack = Arcadia.Pack(ByteArray(112) { 1.toByte() }, ByteArray(2000) { 2.toByte() }, ByteArray(3000) { 3.toByte() }, "v\n".toByteArray(), board)
        FileRawDisk(RandomAccessFile(img, "rw")).use { Arcadia.formatNewCard(it) }
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            Arcadia.install(fs, Arcadia.Job(pack, gz, null, board, true, false, size, sha, ""))
            fs.close()
        }
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            val f = fs.read("nzeus/VERSION")
            assertEquals("v\n", String(f))
            fs.close()
        }
        // the card holds the file at its true length and content
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            assertEquals(size, fs.fileSize("nzeus/nzroot.img"))
            val md2 = MessageDigest.getInstance("SHA-256")
            fs.openRead("nzeus/nzroot.img").use { i -> val buf = ByteArray(1 shl 20); while (true) { val n = i.read(buf); if (n < 0) break; md2.update(buf, 0, n) } }
            assertEquals(sha, md2.digest().joinToString("") { "%02x".format(it) })
            fs.close()
        }
        dir.deleteRecursively()
    }

    @Test fun stockCardIsRecognisedAndKept() {
        val dir = tmp(); val img = File(dir, "c.img")
        RandomAccessFile(img, "rw").use { it.setLength(1536L shl 20) }
        FileRawDisk(RandomAccessFile(img, "rw")).use { Arcadia.formatNewCard(it) }
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            assertNotNull(Arcadia.stockProblem(fs))
            fs.write("cubegm/advapi32.dll", ByteArray(500) { 9.toByte() }); fs.write("cubegm/ApplicationFrame.dll", ByteArray(50) { 8.toByte() })
            fs.write("cubegm/Bubbles.scr", byteArrayOf(0xD0.toByte(), 0x0D, 0xFE.toByte(), 0xED.toByte()) + ByteArray(100))
            fs.write("GBA/game.gba", ByteArray(1000) { 4.toByte() })
            fs.close()
        }
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            assertNull(Arcadia.stockProblem(fs))
            assertEquals(1000, fs.read("GBA/game.gba").size)
            fs.close()
        }
        dir.deleteRecursively()
    }

    @Test fun layoutFollowsTheAuthorsRules() {
        val l = Arcadia.layout(64L * 1000 * 1000 * 1000)
        assertEquals(2048L, l.start); assertEquals(0L, l.count % 2048); assertEquals(32, l.spc); assertEquals(2, l.fats)
        assertEquals(0L, (l.start + l.reserved + l.fats * l.fatSize) % l.spc)
    }

    @Test fun bootPackIsReadByTheNamesOfTheFrozenTag() {
        val dir = tmp(); val z = File(dir, "p.zip")
        java.util.zip.ZipOutputStream(z.outputStream()).use { o ->
            for ((n, d) in listOf("cubegm/advapi32.dll" to 3, "cubegm/ApplicationFrame.dll" to 1, "cubegm/xgame-logo.bmp" to 2, "nzeus/VERSION" to 4, "rescue-board.scr" to 5)) {
                o.putNextEntry(java.util.zip.ZipEntry(n)); o.write(ByteArray(10) { d.toByte() }); o.closeEntry()
            }
        }
        val p = Arcadia.readPack(z)
        assertEquals(3, p.advapi[0].toInt()); assertEquals(5, p.rescueBoard[0].toInt()); assertEquals(4, p.version[0].toInt())
        assertTrue(Arcadia.PACK.url.contains("boot-v2.1.5"))
        dir.deleteRecursively()
    }

    @Test fun toolsOnACard() {
        val dir = tmp(); val img = File(dir, "c.img")
        RandomAccessFile(img, "rw").use { it.setLength(1536L shl 20) }
        val root = ByteArray(200_000) { (it * 5).toByte() }
        val root2 = ByteArray(210_000) { (it * 9).toByte() }
        fun gzOf(b: ByteArray) = File(dir, "r${b.size}.gz").also { f -> GZIPOutputStream(f.outputStream()).use { it.write(b) } }
        fun hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
        val board = byteArrayOf(0xD0.toByte(), 0x0D, 0xFE.toByte(), 0xED.toByte()) + ByteArray(100)
        val pack = Arcadia.Pack(ByteArray(112) { 1.toByte() }, ByteArray(2000) { 2.toByte() }, ByteArray(3000) { 3.toByte() }, "v1\n".toByteArray(), board)
        val pack2 = Arcadia.Pack(pack.applicationFrame, pack.logo, pack.advapi, "v2\n".toByteArray(), board)
        FileRawDisk(RandomAccessFile(img, "rw")).use { Arcadia.formatNewCard(it) }
        // a console card: stock files, a game
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            fs.write("cubegm/advapi32.dll", ByteArray(500) { 9.toByte() }); fs.write("cubegm/ApplicationFrame.dll", ByteArray(50) { 8.toByte() })
            fs.write("cubegm/xgame-logo.bmp", ByteArray(700) { 7.toByte() }); fs.write("cubegm/Bubbles.scr", board)
            fs.close()
        }
        val data = ByteArray(1000) { 6.toByte() }
        FileRawDisk(RandomAccessFile(img, "rw")).use { d ->
            val fs = BootFs.open(d)
            assertTrue(Arcadia.noStockReason(fs) == null && !Arcadia.isArcadia(fs))
            assertNotNull(runCatching { Arcadia.update(fs, Arcadia.Job(pack2, gzOf(root2), null, null, false, false, root2.size.toLong(), hex(root2))) }.exceptionOrNull())
            Arcadia.install(fs, Arcadia.Job(pack, gzOf(root), File(dir, "d").also { it.writeBytes(data) }, null, false, false, root.size.toLong(), hex(root), hex(data)))
            assertTrue(Arcadia.isArcadia(fs))
            // update: only the system changes
            fs.write("nzeus/games/roms/gba/a.gba", ByteArray(10) { 1.toByte() })
            Arcadia.update(fs, Arcadia.Job(pack2, gzOf(root2), null, null, false, false, root2.size.toLong(), hex(root2)))
            assertArrayEquals(root2, fs.read("nzeus/nzroot.img")); assertEquals("v2\n", fs.readText("nzeus/VERSION"))
            assertArrayEquals(data, fs.read("nzeus/nzdata.img")); assertEquals(10, fs.read("nzeus/games/roms/gba/a.gba").size)
            // a wrong SHA leaves no VERSION: not taken for a finished update
            assertNotNull(runCatching { Arcadia.update(fs, Arcadia.Job(pack2, gzOf(root2), null, null, false, false, root2.size.toLong(), "00".repeat(32))) }.exceptionOrNull())
            assertTrue(!fs.isFile("nzeus/VERSION"))
            Arcadia.update(fs, Arcadia.Job(pack2, gzOf(root2), null, null, false, false, root2.size.toLong(), hex(root2)))
            // games: same name and size is skipped; a bad name is made safe; unknown system refused
            assertTrue(Arcadia.addGame(fs, "snes", "Game: 1?.sfc", 5, ByteArray(5) { 2.toByte() }.inputStream()))
            assertTrue(!Arcadia.addGame(fs, "snes", "Game: 1?.sfc", 5, ByteArray(5).inputStream()))
            assertEquals(5, fs.read("nzeus/games/roms/snes/Game_ 1_.sfc").size)
            assertNotNull(runCatching { Arcadia.addGame(fs, "n64", "x.z64", 1, ByteArray(1).inputStream()) }.exceptionOrNull())
            // logs, check
            fs.write("nzeus/boot-log.txt", "hello".toByteArray())
            assertEquals(listOf("boot-log.txt", "install-log.txt", "VERSION"), Arcadia.collectLogs(fs).map { it.first })
            val report = Arcadia.checkCard(fs, d).joinToString("\n")
            assertTrue(report, report.contains("Writing: works") && report.contains("installed"))
            // restore: the console's files are back; data kept or deleted
            Arcadia.restoreStock(fs, false)
            assertArrayEquals(ByteArray(500) { 9.toByte() }, fs.read("cubegm/advapi32.dll"))
            assertArrayEquals(ByteArray(700) { 7.toByte() }, fs.read("cubegm/xgame-logo.bmp"))
            assertTrue(!fs.isFile("nzeus/nzroot.img") && !fs.isFile("nzeus/VERSION") && fs.isFile("nzeus/nzdata.img"))
            Arcadia.restoreStock(fs, true)
            assertTrue(!fs.isFile("nzeus/nzdata.img"))
            // a damaged saved file stops it
            fs.write("nzeus/backup/advapi32.dll", ByteArray(3))
            assertNotNull(runCatching { Arcadia.restoreStock(fs, false) }.exceptionOrNull())
            // a new card has no stock system to go back to
            fs.write("nzeus/new-card", ByteArray(0))
            assertNotNull(Arcadia.noStockReason(fs))
            fs.close()
        }
        // cover names: the author's order
        val c = Arcadia.coverCandidates("0123 - Pokemon Fire Red")
        assertEquals("0123 - Pokemon Fire Red", c.first()); assertTrue(c.contains("Pokemon Fire Red")); assertTrue(c.contains("Pokemon - FireRed Version (USA)"))
        assertTrue(Arcadia.coverUrl("Sony_-_PlayStation", "A B (USA)").endsWith("/A%20B%20%28USA%29.png") || Arcadia.coverUrl("Sony_-_PlayStation", "A B (USA)").contains("A%20B"))
        dir.deleteRecursively()
    }
}
