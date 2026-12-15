package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.data.ImageReader
import org.junit.Assert.assertArrayEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Each archive format must unpack to the image byte for byte (what EtchDroid then writes). */
class UnpackTest {
    private val dir = File(System.getenv("TEST_CARDS") ?: "/nonexistent")

    private fun unpack(files: List<File>, name: String) {
        val raw = File(dir, "small.img")
        assumeTrue(raw.exists() && files.all { it.exists() })
        val got = ImageReader.open(files, name).use { it.stream.readBytes() }
        assertArrayEquals(raw.readBytes(), got)
    }

    /** What EtchDroid is told the image weighs, before anything is unpacked. */
    private fun size(files: List<File>, name: String) {
        val raw = File(dir, "small.img")
        assumeTrue(raw.exists() && files.all { it.exists() })
        org.junit.Assert.assertEquals(raw.length(), ImageReader.sizeOf(files, name))
    }

    @Test fun sizes() {
        size(listOf(File(dir, "small.img")), "small.img")
        size(listOf(File(dir, "small.img.xz")), "small.img.xz")
        size(listOf(File(dir, "small.img.gz")), "small.img.gz")
        size(listOf(File(dir, "small.img.zip")), "small.img.zip")
        size(listOf(File(dir, "small.img.7z")), "small.img.7z")
        size((1..3).map { File(dir, "small.img.7z.%03d".format(it)) }, "small.img.7z")
    }

    @Test fun raw() = unpack(listOf(File(dir, "small.img")), "small.img")
    @Test fun xz() = unpack(listOf(File(dir, "small.img.xz")), "small.img.xz")
    @Test fun gz() = unpack(listOf(File(dir, "small.img.gz")), "small.img.gz")
    @Test fun zip() = unpack(listOf(File(dir, "small.img.zip")), "small.img.zip")
    @Test fun sevenZip() = unpack(listOf(File(dir, "small.img.7z")), "small.img.7z")
    @Test fun sevenZipSplit() = unpack((1..3).map { File(dir, "small.img.7z.%03d".format(it)) }, "small.img.7z")
}
