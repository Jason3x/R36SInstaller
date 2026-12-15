package com.jason3x.r36sinstaller.data

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Asset(val name: String, val size: Long, val url: String, val sha256: String? = null)

/** One downloadable image: a single file, or every part of a split archive in order. */
data class ImageChoice(
    val release: String,
    val prerelease: Boolean,
    val displayName: String,
    val parts: List<Asset>,
    /** Where the expected SHA-256 can be read, if the release publishes one. */
    val checksumSource: ChecksumSource?,
) {
    val totalSize get() = parts.sumOf { it.size }
}

sealed class ChecksumSource {
    /** A SHA256SUMS file listing several assets */
    data class SumsFile(val url: String, val assetName: String) : ChecksumSource()
    /** An "<asset>.sha256" file for one asset */
    data class SingleFile(val url: String) : ChecksumSource()
    /** The SHA-256 GitHub itself reports for the asset ("digest" field of the release API) */
    data class Known(val hex: String) : ChecksumSource()
}

object GitHub {
    private const val API = "https://api.github.com"

    class RateLimited : IOException("GitHub rate limit")

    fun get(url: String, accept: String = "application/vnd.github+json"): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", accept)
        c.setRequestProperty("User-Agent", "R36S-Installer")
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        try {
            when (c.responseCode) {
                200 -> return c.inputStream.bufferedReader().use { it.readText() }
                403, 429 -> throw RateLimited()
                else -> throw IOException("GitHub HTTP ${c.responseCode}")
            }
        } finally {
            c.disconnect()
        }
    }

    /** A panel overlay ROCKNIX offers for the RK3326: [label] is the end of the file name (r36s-panel4...). */
    data class PanelOverlay(val label: String, val size: Long, val url: String) {
        /** 0 = the R36S panels, 1 = the R36S clone, 2 = other consoles' screens. */
        val kind: Int get() = when { label.startsWith("r36s-panel") || label == "r36xx" -> 0; label.startsWith("r36s_clone") || label.contains("clone") -> 1; else -> 2 }
    }

    /** The overlays of the "panel_overlays" release of ROCKNIX's R36S screens (release JSON in, mipi-panel.dtbo.* assets out). */
    fun parsePanelOverlays(json: String): List<PanelOverlay> {
        val assets = org.json.JSONObject(json).optJSONArray("assets") ?: return emptyList()
        val prefix = "mipi-panel.dtbo."
        return (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.optString("name").startsWith(prefix) && it.optString("browser_download_url").startsWith("https://") }
            .map { PanelOverlay(it.getString("name").removePrefix(prefix), it.optLong("size"), it.getString("browser_download_url")) }
            .sortedWith(compareBy({ !it.label.startsWith("r36s-panel") }, { it.label }))
    }

    /** The R36XX has its own tile; its screen file is the R36S panel 4 one. */
    fun withR36xx(list: List<PanelOverlay>): List<PanelOverlay> {
        val p4 = list.firstOrNull { it.label == "r36s-panel4" } ?: return list
        return list.filter { it.label != "r36xx" } + PanelOverlay("r36xx", p4.size, p4.url)
    }

    fun panelOverlays(): List<PanelOverlay> = withR36xx(parsePanelOverlays(get("$API/repos/stolen/rnix/releases/tags/panel_overlays")))

    /** A small binary download (an overlay), following GitHub's redirect to its file server. */
    fun bytes(url: String, max: Int = 1 shl 20): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "R36S-Installer")
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val data = c.inputStream.use { it.readBytes() }
            if (data.size > max) throw IOException("too large")
            return data
        } finally {
            c.disconnect()
        }
    }

    /** The images of [os] in its latest release that has any (only that one release). */
    fun images(os: OsTarget, maxReleases: Int = 1, withPrereleases: Boolean = false): List<ImageChoice> {
        val json = JSONArray(get("$API/repos/${os.repo}/releases?per_page=30"))
        val out = mutableListOf<ImageChoice>()
        var used = 0
        for (i in 0 until json.length()) {
            val r = json.getJSONObject(i)
            if (r.optBoolean("draft")) continue
            val pre = r.optBoolean("prerelease")
            if (pre && !(withPrereleases && os.includePrereleases)) continue
            val tag = r.optString("tag_name")
            val assets = r.getJSONArray("assets").let { a ->
                (0 until a.length()).map { a.getJSONObject(it) }.map {
                    Asset(
                        it.getString("name"), it.getLong("size"), it.getString("browser_download_url"),
                        it.optString("digest").removePrefix("sha256:").takeIf { d -> d.length == 64 }?.lowercase(),
                    )
                }
            }
            val found = groupImages(os, tag, pre, assets)
            if (found.isNotEmpty()) {
                out += found
                if (++used >= maxReleases) break
            }
        }
        return out
    }

    /** The images among one release's [assets]: split parts joined, checksums attached. */
    fun groupImages(os: OsTarget, tag: String, pre: Boolean, assets: List<Asset>): List<ImageChoice> {
        var candidates = assets.filter { os.matches(it.name) }
        // lcdyk names may not say "darkos": when the dArkOS filter finds nothing, don't hide the release.
        if (candidates.isEmpty() && os == OsTarget.DARKOS4CLONE) return emptyList()
        val sums = assets.firstOrNull { it.name.equals("SHA256SUMS", true) || it.name.lowercase().endsWith("sha256sums.txt") }
        return candidates.groupBy { ImageFormat.baseName(it.name) }.map { (base, parts) ->
            val ordered = parts.sortedBy { ImageFormat.partIndex(it.name) ?: 0 }
            val single = assets.firstOrNull { it.name.equals("${ordered.first().name}.sha256", true) }
            val checksum = when {
                ordered.size > 1 -> null
                single != null -> ChecksumSource.SingleFile(single.url)
                ordered.first().sha256 != null -> ChecksumSource.Known(ordered.first().sha256!!)
                sums != null -> ChecksumSource.SumsFile(sums.url, ordered.first().name)
                else -> null
            }
            ImageChoice(tag, pre, base, ordered, checksum)
        }.sortedBy { it.displayName }
    }

    /** The expected SHA-256 (lowercase hex), or null when the file doesn't give one. */
    fun expectedSha256(src: ChecksumSource): String? {
        if (src is ChecksumSource.Known) return src.hex
        val text = get(
            when (src) { is ChecksumSource.SumsFile -> src.url; is ChecksumSource.SingleFile -> src.url; is ChecksumSource.Known -> "" },
            "application/octet-stream"
        )
        return parseChecksum(text, (src as? ChecksumSource.SumsFile)?.assetName)
    }

    fun parseChecksum(text: String, assetName: String?): String? {
        val hex = Regex("""\b([0-9a-fA-F]{64})\b""")
        for (line in text.lines()) {
            val m = hex.find(line) ?: continue
            if (assetName == null || line.trim().endsWith(assetName) || line.contains(" *$assetName") || line.contains("($assetName)"))
                return m.groupValues[1].lowercase()
        }
        return null
    }
}
