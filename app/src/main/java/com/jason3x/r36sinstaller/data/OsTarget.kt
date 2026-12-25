package com.jason3x.r36sinstaller.data

/**
 * The systems the installer offers. Each one says where its releases live on GitHub
 * and which of a release's files are card images for the R36S family.
 */
enum class OsTarget(
    val id: String,
    val displayName: String,
    val repo: String,
    /** Pre-releases are offered too (ZyperOS ships its R36S card as release candidates, Zenith flags its newest build; AndR36oid's two are old test builds). */
    val includePrereleases: Boolean,
    /** Accent colour of the system's card, ARGB. */
    val accent: Long,
    /** The pre-release switch of this system is called "beta versions" (Zenith, PaperPlane, X7 Game) instead of "pre-releases". */
    val betaLabel: Boolean = false,
) {
    ARKOS4CLONE("arkos4clone", "ArkOS4Clone", "lcdyk0517/arkos4clone", false, 0xFF34507AL),
    DARKOS4CLONE("darkos4clone", "dArkOS4Clone", "lcdyk0517/arkos4clone", false, 0xFF5A4775L),
    DARKOSEN("darkosen", "dArkOSen", "djparentx/dArkOSen-R36S", false, 0xFF8A6239L),
    ROCKNIX("rocknix", "ROCKNIX", "ROCKNIX/distribution", false, 0xFF7A2E3AL),
    ZYPEROS("zyperos", "ZyperOS", "tarikbc/ZyperOS", true, 0xFF2E6457L),
    ZENITH("zenith", "Zenith", "zenmode-adri/Zenith", true, 0xFF2D6A8AL, betaLabel = true),
    PAPERPLANE("paperplane", "PaperPlane", "PaperPlaneOS/paperplane", true, 0xFF5B5BA8L, betaLabel = true),
    X7GAME("x7game", "X7 Game", "MarsInsanity/X7Game", true, 0xFF5B4FCFL, betaLabel = true),
    MUOS("muos", "muOS", "laurorual/MustardOS-R36S-port", false, 0xFF9A7B22L),
    ANDR36OID("andr36oid", "AndR36oid", "andr36oid/releases", false, 0xFF3D7A4AL);

    /**
     * Whether a release file is an image of this system. [name] is the asset's file name.
     * ArkOS4Clone and dArkOS4Clone share lcdyk0517's repository: the dArkOS build is the one
     * whose name says "darkos".
     */
    fun matches(name: String): Boolean {
        val n = name.lowercase()
        if (!ImageFormat.isImageLike(n)) return false
        return when (this) {
            ARKOS4CLONE -> !n.contains("darkos")
            DARKOS4CLONE -> n.contains("darkos")
            DARKOSEN -> true
            ROCKNIX -> n.contains("rk3326")
            ZYPEROS -> n.contains("r36s")
            // the RK3326 card image (.img.gz); the .tar next to it is for the console's own updater
            ZENITH -> n.contains("rk3326") && n.endsWith(".img.gz")
            // one image per console; the Allwinner H700 ones (Anbernic RG...) are not for the R36S family
            PAPERPLANE -> !H700.containsMatchIn(n)
            // the two card images (.img.zip: standard and v27protected); vmlinux.xz and the .x7update files are not images to flash
            X7GAME -> n.startsWith("x7game-") && n.endsWith(".img.zip")
            // the card image .img.xz; the .p2.img.gz next to it is the firmware update the console installs by itself
            MUOS -> n.startsWith("mustardos-r36s-port") && n.endsWith(".img.xz")
            // full card images only: the "OTA" zips are for the recovery of an installed system
            ANDR36OID -> !n.contains("ota")
        }
    }

    companion object {
        private val H700 = Regex("""h700|(^|[^a-z])rg[-_]?(sp|cube|\d)""")
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** What a file name says about how to read the image inside it. */
enum class ImageFormat { RAW, XZ, GZIP, ZIP, SEVEN_ZIP;

    companion object {
        private val PART = Regex("""\.(\d{3})$""")

        /** The name without a split archive's .001/.002 suffix. */
        fun baseName(name: String) = name.replace(PART, "")

        fun partIndex(name: String): Int? = PART.find(name)?.groupValues?.get(1)?.toInt()

        fun of(name: String): ImageFormat? {
            val n = baseName(name.lowercase())
            return when {
                n.endsWith(".img") -> RAW
                n.endsWith(".xz") -> XZ
                n.endsWith(".gz") -> GZIP
                n.endsWith(".zip") -> ZIP
                n.endsWith(".7z") -> SEVEN_ZIP
                else -> null
            }
        }

        fun isImageLike(lowerName: String): Boolean {
            val n = baseName(lowerName)
            if (n.endsWith(".sha256") || n.endsWith(".md5") || n.contains("sources") ||
                n.contains("update") || n.contains("installer") || n.endsWith(".deb") || n.endsWith(".exe")
            ) return false
            return of(n) != null
        }
    }
}
