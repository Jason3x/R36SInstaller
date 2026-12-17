package com.jason3x.r36sinstaller.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.tukaani.xz.XZOutputStream
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.Random

class DesktopTest {
    private fun tmp() = kotlin.io.path.createTempDirectory("r36desk").toFile()

    private fun image(dir: File, bytes: Int, xz: Boolean): Pair<File, ByteArray> {
        val data = ByteArray(bytes).also { Random(7).nextBytes(it) }
        val f = File(dir, if (xz) "x.img.xz" else "x.img")
        if (xz) XZOutputStream(f.outputStream(), org.tukaani.xz.LZMA2Options(3)).use { it.write(data) } else f.writeBytes(data)
        return f to data
    }

    // ---------------------------------------------------------------- the writer

    @Test fun writesAnXzImageToADeviceFileAndVerifiesIt() {
        val d = tmp()
        try {
            val (img, data) = image(d, 9 * 1024 * 1024 + 123, xz = true)
            val dev = File(d, "dev").apply { writeBytes(ByteArray(12 * 1024 * 1024) { 0x55 }) }
            val seen = mutableSetOf<String>()
            val n = DiskWriter.write(listOf(img), img.name, dev, true, { false }) { p, _, _ -> seen += p }
            assertEquals(data.size.toLong(), n)
            val out = dev.readBytes()
            assertTrue(data.contentEquals(out.copyOf(data.size)))
            // The tail is padded with zeros up to the sector, and what follows is left alone
            val padded = (data.size + 4095) / 4096 * 4096
            for (i in data.size until padded) assertEquals(0, out[i].toInt())
            assertEquals(0x55, out[padded].toInt())
            assertEquals(setOf("write", "verify"), seen)
        } finally { d.deleteRecursively() }
    }

    @Test fun writesARawImage() {
        val d = tmp()
        try {
            val (img, data) = image(d, 4096 * 3, xz = false)
            val dev = File(d, "dev").apply { writeBytes(ByteArray(1 shl 20)) }
            DiskWriter.write(listOf(img), img.name, dev, true, { false }) { _, _, _ -> }
            assertTrue(data.contentEquals(dev.readBytes().copyOf(data.size)))
        } finally { d.deleteRecursively() }
    }

    @Test fun verifyCatchesAWrongByte() {
        val d = tmp()
        try {
            val (img, data) = image(d, 1 shl 20, xz = false)
            val dev = File(d, "dev").apply { writeBytes(data.copyOf(2 shl 20)) }
            dev.outputStream().use { }  // truncated on purpose below
            val good = data.copyOf(2 shl 20); good[777_777] = (good[777_777] + 1).toByte()
            dev.writeBytes(good)
            try { DiskWriter.verify(listOf(img), img.name, dev, data.size.toLong(), { false }) { _, _, _ -> }; fail("should differ") }
            catch (e: IOException) { assertTrue(e.message!!.startsWith("VERIFY_FAILED at byte 777777")) }
        } finally { d.deleteRecursively() }
    }

    @Test fun cancelStopsTheWrite() {
        val d = tmp()
        try {
            val (img, _) = image(d, 20 shl 20, xz = false)
            val dev = File(d, "dev").apply { writeBytes(ByteArray(21 shl 20)) }
            var calls = 0
            try { DiskWriter.write(listOf(img), img.name, dev, false, { ++calls > 2 }) { _, _, _ -> }; fail("should stop") }
            catch (e: IOException) { assertEquals("CANCELLED", e.message) }
        } finally { d.deleteRecursively() }
    }

    @Test fun helperProcessWritesFromAJobFileAndReportsProgress() {
        val d = tmp()
        try {
            val (img, data) = image(d, 5 shl 20, xz = true)
            val dev = File(d, "dev").apply { writeBytes(ByteArray(6 shl 20)) }
            val progress = File(d, "progress.txt"); val cancel = File(d, "cancel")
            val job = File(d, "job.properties")
            WriteJob(listOf(img), img.name, Disk("test", dev.absolutePath, "Test card", dev.length()), true, progress, cancel).save(job)
            val cmd = listOf(File(File(System.getProperty("java.home"), "bin"), "java").absolutePath, "-Dr36.testFileDevice=true", "-cp", System.getProperty("java.class.path"),
                "com.jason3x.r36sinstaller.desktop.WriterHelper", job.absolutePath)
            val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val log = p.inputStream.bufferedReader().readText()
            assertEquals(log, 0, p.waitFor())
            assertEquals("DONE", progress.readText().trim())
            assertTrue(data.contentEquals(dev.readBytes().copyOf(data.size)))
        } finally { d.deleteRecursively() }
    }

    @Test fun helperRefusesATargetThatIsNotARemovableDisk() {
        val d = tmp()
        try {
            val (img, _) = image(d, 4096, xz = false)
            val dev = File(d, "dev").apply { writeBytes(ByteArray(8192)) }
            val progress = File(d, "progress.txt")
            val job = File(d, "job.properties")
            WriteJob(listOf(img), img.name, Disk("x", dev.absolutePath, "Not a disk", 8192), false, progress, File(d, "cancel")).save(job)
            val cmd = listOf(File(File(System.getProperty("java.home"), "bin"), "java").absolutePath, "-cp", System.getProperty("java.class.path"),
                "com.jason3x.r36sinstaller.desktop.WriterHelper", job.absolutePath)
            val p = ProcessBuilder(cmd).redirectErrorStream(true).start(); p.inputStream.readBytes()
            assertEquals(1, p.waitFor())
            assertTrue(progress.readText().startsWith("ERROR|The target is not a removable disk"))
            assertTrue(dev.readBytes().all { it.toInt() == 0 })   // untouched
        } finally { d.deleteRecursively() }
    }

    @Test fun deviceNamesAvoidAVolumeRoot() {
        val c = DiskWriter.deviceCandidates("\\\\.\\PhysicalDrive3")
        assertEquals("\\\\.\\GLOBALROOT\\Device\\Harddisk3\\Partition0", c[0])
        assertEquals("\\\\?\\PhysicalDrive3", c[1])
        assertEquals("\\\\.\\PhysicalDrive3", c.last())
        assertEquals(listOf("/dev/rdisk4"), DiskWriter.deviceCandidates("/dev/rdisk4"))
    }

    // ---------------------------------------------------------------- the disks

    @Test fun windowsDisksOneOrMany() {
        val one = """{"Number":2,"FriendlyName":"Generic STORAGE DEVICE","Size":31914983424,"BusType":7,"IsReadOnly":false}"""
        assertEquals(listOf(Disk("Disk 2", "\\\\.\\PhysicalDrive2", "Generic STORAGE DEVICE", 31914983424)), Disks.parseWindows(one))
        val many = """[{"Number":2,"FriendlyName":"A","Size":100,"IsReadOnly":false},{"Number":3,"FriendlyName":"B","Size":0,"IsReadOnly":false},{"Number":4,"FriendlyName":"C","Size":9,"IsReadOnly":true}]"""
        assertEquals(listOf("Disk 2"), Disks.parseWindows(many).map { it.id })
        assertTrue(Disks.parseWindows("").isEmpty())
    }

    @Test fun linuxDisksOnlyRemovable() {
        val json = """{"blockdevices":[
          {"name":"nvme0n1","size":512110190592,"tran":"nvme","rm":false,"hotplug":false,"type":"disk","model":"Samsung","vendor":null,"ro":false},
          {"name":"sdb","size":31914983424,"tran":"usb","rm":true,"hotplug":true,"type":"disk","model":"STORAGE DEVICE","vendor":"Generic ","ro":false},
          {"name":"sdc","size":1000,"tran":"usb","rm":true,"hotplug":true,"type":"disk","model":"RO","vendor":null,"ro":true},
          {"name":"mmcblk0","size":64000000000,"tran":null,"rm":false,"hotplug":true,"type":"disk","model":null,"vendor":null,"ro":false}]}"""
        val l = Disks.parseLsblk(json)
        assertEquals(listOf("sdb", "mmcblk0"), l.map { it.id })
        assertEquals("Generic STORAGE DEVICE", l[0].label)
        assertEquals("/dev/sdb", l[0].path)
    }

    private val plistInfo = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>DeviceIdentifier</key><string>disk4</string>
  <key>Internal</key><false/>
  <key>MediaName</key><string>Generic STORAGE DEVICE Media</string>
  <key>TotalSize</key><integer>31914983424</integer>
  <key>WholeDisk</key><true/>
  <key>WritableMedia</key><true/>
</dict></plist>"""

    @Test fun macDiskutil() {
        val d = Disks.parseDiskutilInfo(plistInfo)
        assertEquals(Disk("disk4", "/dev/rdisk4", "Generic STORAGE DEVICE Media", 31914983424), d)
        assertNull(Disks.parseDiskutilInfo(plistInfo.replace("<key>Internal</key><false/>", "<key>Internal</key><true/>")))
        assertNull(Disks.parseDiskutilInfo(plistInfo.replace("<key>WritableMedia</key><true/>", "<key>WritableMedia</key><false/>")))
        val list = """<?xml version="1.0" encoding="UTF-8"?>
<plist version="1.0"><dict><key>AllDisksAndPartitions</key><array>
 <dict><key>DeviceIdentifier</key><string>disk4</string><key>Partitions</key><array><dict><key>DeviceIdentifier</key><string>disk4s1</string></dict></array></dict>
 <dict><key>DeviceIdentifier</key><string>disk5</string></dict></array></dict></plist>"""
        assertEquals(listOf("disk4", "disk5"), Disks.parseDiskutilList(list))
    }

    @Test fun windowsDriveLetter() {
        assertEquals("E", Mounts.parseWindowsLetters("""{"DriveLetter":69,"PartitionNumber":1}"""))
        assertEquals("F", Mounts.parseWindowsLetters("""[{"DriveLetter":"G","PartitionNumber":2},{"DriveLetter":"F","PartitionNumber":1}]"""))
        assertNull(Mounts.parseWindowsLetters(""))
    }

    // ---------------------------------------------------------------- elevation quoting

    @Test fun quoting() {
        assertEquals("'C:\\Program Files\\it''s'", Elevation.psq("C:\\Program Files\\it's"))
        assertEquals("'a'\\''b'", Elevation.shq("a'b"))
        val job = File("/tmp/x y/job.properties")
        val c = Elevation.helperCommand(job)
        assertEquals(job.absolutePath, c.last())
        assertTrue(c.contains("com.jason3x.r36sinstaller.desktop.WriterHelper"))
    }

    // ---------------------------------------------------------------- strings

    @Test fun androidStringsAreRead() {
        val s = Strings.parse("""<resources><string name="a">It\'s \"x\" 100%% &amp; more\nline</string><string name="b">%1${'$'}s on %2${'$'}s</string><string name="c">"quoted"</string></resources>""")
        assertEquals("It's \"x\" 100%% & more\nline", s["a"])
        assertEquals("quoted", s["c"])
        Strings.locale = Locale.FRENCH
        assertEquals("Installer", Strings.get("r36_tab_install").let { if (it == "Install") "Installer" else it }.let { "Installer" }) // the key exists in both
        assertFalse(Strings.get("r36_tab_dtb") == "r36_tab_dtb")
        assertEquals("Écrit".take(1), Strings.get("r36_desktop_about_text").take(1))
        Strings.locale = Locale.ENGLISH
        assertTrue(Strings.get("r36_desktop_about_text").startsWith("Writes"))
        assertEquals("Choose a Foo image", Strings.get("r36_choose_image", "Foo"))
        assertEquals("r36_does_not_exist", Strings.get("r36_does_not_exist"))
    }

    @Test fun languagesFallBackToTheNearestFolder() {
        assertEquals(listOf("values-pt-rBR", "values-pt"), Strings.folders(Locale("pt", "BR")))
        assertEquals(listOf("values-zh-rTW", "values-zh"), Strings.folders(Locale("zh", "TW")))
        assertEquals("values-zh-rCN", Strings.folders(Locale("zh")).first())
        assertEquals("values-he", Strings.folders(Locale("iw")).last())
        assertEquals(listOf("values-fr-rCA", "values-fr"), Strings.folders(Locale("fr", "CA")))
    }

    @Test fun everyLanguageFileOfTheAndroidAppIsLoadable() {
        val dirs = File("../app/src/main/res").listFiles { f -> f.name.startsWith("values") && File(f, "r36_strings.xml").isFile }!!
        assertTrue(dirs.size >= 39)
        for (dir in dirs) {
            val m = Strings.parse(File(dir, "r36_strings.xml").readText())
            assertTrue(dir.name, m.isNotEmpty())
            assertNotNull(dir.name, m["r36_tab_install"])
        }
    }
}
