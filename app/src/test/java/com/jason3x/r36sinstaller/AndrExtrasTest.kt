package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.dtb.*
import com.jason3x.r36sinstaller.usb.FileRawDisk
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AndrExtrasTest {
    private val BUILD = "v2026-10-22-release|eng.kenny.20261022.1200"

    private fun card(): BootFs {
        val src = File(System.getenv("TEST_CARDS") ?: "/nonexistent", "clone.img")
        assumeTrue(src.exists())
        val copy = File.createTempFile("andr", ".img"); src.copyTo(copy, true)
        val fs = BootFs.open(FileRawDisk(RandomAccessFile(copy, "rw")))
        fs.writeText("andr36oid-build.txt", "format=1\nro.andr36oid.version=v2026-10-22-release\nro.product.build.version.incremental=eng.kenny.20261022.1200\n")
        fs.writeText("boot.ini", "setenv x 1\nload mmc 1:1 \${fdt_addr_r} rk3326-r36s-android.dtb\nbooti\n")
        return fs
    }

    private fun sha(b: ByteArray) = Net.sha256(b)

    private fun bundleZip(version: String, builds: List<String>, files: Map<String, ByteArray>, tweak: (JSONObject) -> Unit = {}): File {
        val m = JSONObject().put("format", 1).put("version", version).put("compatible_builds", JSONArray(builds))
            .put("files", JSONArray(files.map { (n, d) -> JSONObject().put("name", n).put("size", d.size).put("sha256", sha(d)) }))
        tweak(m)
        val f = File.createTempFile("kern", ".zip")
        ZipOutputStream(f.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("manifest.json")); z.write(m.toString().toByteArray()); z.closeEntry()
            for ((n, d) in files) { z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() }
        }
        return f
    }

    @Test fun semver() {
        assertTrue(SemVer.compare("v1.1.0", "v1.0.0") > 0)
        assertTrue(SemVer.compare("1.10.0", "v1.9.9") > 0)
        assertTrue(SemVer.compare("v1.0.0", "v1.0.0-rc.1") > 0)
        assertTrue(SemVer.compare("4.4.194-btrfs.2", "4.4.194-btrfs.1") > 0)
        assertEquals(0, SemVer.compare("v1.2.3+a", "v1.2.3+b"))
        assertTrue(SemVer.valid("v1.1") && !SemVer.valid("abc"))
    }

    @Test fun buildIdentity() { assertEquals(BUILD, AndrBuild.identity(card())) }

    @Test fun kernelCheckPicksHighestNewerCompatible() {
        val idx = """{"format":1,"base_url":"https://github.com/andr36oid/kernel-releases/releases/download/kernel-updates/","kernels":[
          {"version":"v1.0.0","title":"a","file":"a.zip","size":10,"sha256":"${"a".repeat(64)}","compatible_builds":["$BUILD"]},
          {"version":"v1.2.0","title":"b","file":"b.zip","size":10,"sha256":"${"b".repeat(64)}","compatible_builds":["$BUILD"]},
          {"version":"v2.0.0","title":"c","file":"c.zip","size":10,"sha256":"${"c".repeat(64)}","compatible_builds":["other|x"]}]}"""
        assertEquals("v1.2.0", AndrKernel.check(KernelState(BUILD, "v1.0.0"), idx)?.version)
        assertEquals("v1.2.0", AndrKernel.check(KernelState(BUILD, null), idx)?.version)
        assertNull(AndrKernel.check(KernelState(BUILD, "v1.2.0"), idx))
        assertThrows(Exception::class.java) { AndrKernel.check(KernelState(BUILD, null), idx.replace("github.com/andr36oid", "evil.com/andr36oid")) }
    }

    @Test fun kernelInstallWritesVerifiesAndRecords() {
        val fs = card()
        val image = ByteArray(300_000) { (it * 7).toByte() }
        val dtb = ByteArray(5000) { 3 }
        val z = bundleZip("v1.1.0", listOf(BUILD), mapOf("Image" to image, "rg351mp-kernel.dtb" to dtb))
        val b = AndrKernel.readArchive(z)
        val st = AndrKernel.state(fs)
        assertNull(st.version)
        AndrKernel.install(fs, b, st)
        assertArrayEquals(image, fs.read("Image"))
        assertArrayEquals(dtb, fs.read("rg351mp-kernel.dtb"))
        assertEquals("v1.1.0", AndrKernel.state(fs).version)
        // same or older bundle on the updated card: refused (state changed since the check)
        assertThrows(Exception::class.java) { AndrKernel.install(fs, b, st) }
        val old = AndrKernel.readArchive(bundleZip("v1.0.0", listOf(BUILD), mapOf("Image" to image)))
        assertThrows(Exception::class.java) { AndrKernel.install(fs, old, AndrKernel.state(fs)) }
    }

    @Test fun kernelRefusesBadBundles() {
        val image = ByteArray(5000) { 1 }
        // wrong hash
        val bad = bundleZip("v1.1.0", listOf(BUILD), mapOf("Image" to image)) { m -> m.getJSONArray("files").getJSONObject(0).put("sha256", "0".repeat(64)) }
        assertThrows(Exception::class.java) { AndrKernel.readArchive(bad) }
        // an extra, unlisted file
        val extra = bundleZip("v1.1.0", listOf(BUILD), mapOf("Image" to image, "evil.sh" to ByteArray(10) { 1 }))
        assertThrows(Exception::class.java) { AndrKernel.readArchive(extra) }
        // another build
        val fs = card()
        val other = AndrKernel.readArchive(bundleZip("v1.1.0", listOf("x|y"), mapOf("Image" to image)))
        assertThrows(Exception::class.java) { AndrKernel.install(fs, other, AndrKernel.state(fs)) }
        // boot.ini that changes the DTB selection
        val moved = AndrKernel.readArchive(bundleZip("v1.1.0", listOf(BUILD), mapOf("Image" to image, "boot.ini" to "load mmc 1:1 \${fdt_addr_r} other.dtb\n".toByteArray())))
        assertThrows(Exception::class.java) { AndrKernel.install(fs, moved, AndrKernel.state(fs)) }
        assertNull(AndrKernel.state(fs).version)
    }

    @Test fun hotfixIndexAndPlacement() {
        val fs = card()
        val data = ByteArray(2000) { 9 }
        val json = """{"format":1,"base_url":"https://github.com/andr36oid/hotfixes/releases/download/h/","hotfixes":[
          {"name":"fix","file":"fix.fix.zip","title":"Fix","description":"d","build":"$BUILD","type":"bugfix","size":2000,"sha256":"${sha(data)}"},
          {"name":"x","file":"x.fix.zip","title":"X","description":"","build":"other|b","type":"extra","size":5,"sha256":"${"a".repeat(64)}"}]}"""
        val offer = AndrHotfix.parse(json, BUILD)
        assertEquals(1, offer.hotfixes.size)
        assertTrue(offer.hotfixes[0].bugfix)
        AndrHotfix.place(fs, offer.hotfixes[0], data)
        assertArrayEquals(data, fs.read("hotfix/fix.fix.zip"))
        assertThrows(Exception::class.java) { AndrHotfix.place(fs, offer.hotfixes[0], ByteArray(2000)) }
        assertThrows(Exception::class.java) { AndrHotfix.parse(json.replace("fix.fix.zip", "../fix.zip"), BUILD) }
    }
}
