package com.jason3x.r36sinstaller

import com.jason3x.r36sinstaller.data.OsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperPlaneTest {
    @Test fun keepsRk3326ImagesAndHidesH700Ones() {
        val p = OsTarget.PAPERPLANE
        for (n in listOf("paperplane-r36s-0.1.0.img.xz", "paperplane-a10mini-v4-0.1.0.img.gz", "paperplane-r36s-universal-0.1.0.img", "paperplane-r36h-promax-0.1.0.zip"))
            assertTrue(n, p.matches(n))
        for (n in listOf("paperplane-rg35xx-plus-0.1.0.img.xz", "paperplane-rg-sp-0.1.0.img.xz", "paperplane-rg28xx-0.1.0.img", "paperplane-rg34xx-sp-0.1.0.img.gz",
                "paperplane-rgcubexx-0.1.0.img.xz", "paperplane-h700-0.1.0.img", "paperplane-r36s-0.1.0.img.sha256", "paperplane-r36s-0.1.0.manifest.json", "paperplane-r36s-0.1.0.update"))
            assertFalse(n, p.matches(n))
        assertTrue(p.betaLabel && p.includePrereleases)
        assertEquals("PaperPlaneOS/paperplane", p.repo)
    }
}
