package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.data.Asset
import com.jason3x.r36sinstaller.data.ChecksumSource
import com.jason3x.r36sinstaller.data.GitHub
import com.jason3x.r36sinstaller.data.OsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class X7GameTest {
    @Test fun onlyTheTwoCardImagesAreOffered() {
        val p = OsTarget.X7GAME
        assertTrue(p.matches("x7game-r36sx-0.5.0-rc2.img.zip"))
        assertTrue(p.matches("x7game-r36sx-v27protected-0.5.0-rc2.img.zip"))
        for (n in listOf("vmlinux.xz", "SHA256SUMS", "x7game-r36sx-0.5.0-rc2.x7update", "x7game-r36sx-v27protected-0.5.0-rc2.x7update", "x7game-r36sx-0.5.0-rc2.img.zip.sha256"))
            assertFalse(n, p.matches(n))
        assertTrue(p.betaLabel && p.includePrereleases)
    }

    @Test fun checksumComesFromTheSumsFile() {
        val a = "x7game-r36sx-0.5.0-rc2.img.zip"; val b = "x7game-r36sx-v27protected-0.5.0-rc2.img.zip"
        val l = GitHub.groupImages(OsTarget.X7GAME, "v0.5.0-rc2", true, listOf(
            Asset(a, 1, "ua"), Asset(b, 1, "ub"), Asset("SHA256SUMS", 1, "us"), Asset("vmlinux.xz", 1, "uv"), Asset("x7game-r36sx-0.5.0-rc2.x7update", 1, "ux")))
        assertEquals(2, l.size)
        assertTrue(l.all { it.prerelease && it.checksumSource is ChecksumSource.SumsFile })
        val text = "${"a".repeat(64)}  $a\n${"b".repeat(64)}  $b\n${"c".repeat(64)}  vmlinux.xz\n"
        assertEquals("a".repeat(64), GitHub.parseChecksum(text, a))
        assertEquals("b".repeat(64), GitHub.parseChecksum(text, b))
    }
}
