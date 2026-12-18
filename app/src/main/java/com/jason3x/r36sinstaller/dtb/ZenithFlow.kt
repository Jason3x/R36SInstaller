package com.jason3x.r36sinstaller.dtb

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One console of Zenith's list: the device tree (.dtb) it boots with. */
data class ZenithModel(val id: String, val family: String, val familyName: String, val name: String, val dtb: String)

/**
 * Zenith (zenmode-adri/Zenith, a fork of AURKNIX / ROCKNIX for RK3326 handhelds). The card's FAT partition
 * holds the kernel, one .dtb per console at its root, and extlinux/extlinux.conf whose `FDT /name.dtb`
 * line says which one boots (the image ships the R36 Ultra's). Choosing a console means changing that
 * one line, as Zenith's own DTB Selector does: the rest of the file is left as it is, line endings
 * are LF and nothing may follow ".dtb" (u-boot's parser refuses to boot otherwise).
 */
object ZenithFlow {
    const val CONF = "extlinux/extlinux.conf"
    const val BACKUPS = "extlinux/backups"
    const val KEEP_BACKUPS = 30
    /** The console the image boots with before anything is chosen. */
    const val DEFAULT_DTB = "rk3326-gameconsole-r36ultra.dtb"
    /** Family id of the .dtb files on the card that Zenith's list does not name (added since). */
    const val FAMILY_CARD = "card"

    private val FDT = Regex("""^(\s*)FDT\s+(\S+)\s*$""", RegexOption.IGNORE_CASE)

    /** The list shipped with the app (assets/zenith_catalog.json), same as Zenith DTB Selector's. */
    fun parseCatalog(json: String): List<ZenithModel> {
        val root = JSONObject(json)
        val families = root.getJSONArray("families").let { a -> (0 until a.length()).associate { a.getJSONObject(it).getString("id") to a.getJSONObject(it).getString("name") } }
        val devices = root.getJSONArray("devices")
        return (0 until devices.length()).map { devices.getJSONObject(it) }.mapNotNull { d ->
            val dtb = d.getString("dtb")
            if (!validDtbName(dtb)) return@mapNotNull null
            val fam = d.getString("family")
            ZenithModel(d.getString("id"), fam, families[fam] ?: fam, d.getString("name"), dtb)
        }
    }

    /** A bare file name ending in .dtb: no folder, no space, so it can sit in one extlinux.conf word. */
    fun validDtbName(name: String) = name.endsWith(".dtb", true) && name.length > 4 && name.none { it == '/' || it == '\\' || it.isWhitespace() }

    /**
     * Whether the card is a Zenith one. ROCKNIX cards look alike (extlinux, KERNEL), so this needs a trace of
     * Zenith itself: its DTB Selector or capability file at the root, or its name in extlinux.conf.
     */
    fun looksLikeZenith(fs: BootFs): Boolean {
        if (fs.isFile("!Zenith DTB Selector.exe") || fs.isFile("zenith-features.txt")) return true
        if (!fs.isFile(CONF)) return false
        val text = runCatching { fs.readText(CONF) }.getOrNull() ?: return false
        return text.contains("zenith", true) || text.contains("aurknix", true)
    }

    fun currentIn(text: String): String? =
        normalize(text).firstNotNullOfOrNull { FDT.find(it)?.groupValues?.get(2) }?.removePrefix("/")

    fun currentDtb(fs: BootFs): String? = if (fs.isFile(CONF)) currentIn(fs.readText(CONF)) else null

    /** The .dtb files at the root of the card. */
    fun dtbsOnCard(fs: BootFs): List<String> = fs.listFiles("").filter { it.endsWith(".dtb", true) && validDtbName(it) }.sorted()

    /**
     * The consoles to offer: those of the list whose device tree the card holds (a card never gets a file it
     * lacks), then one entry for each other .dtb found on the card, so consoles added later show up by themselves.
     */
    fun modelsOnCard(fs: BootFs, catalog: List<ZenithModel>): List<ZenithModel> {
        val onCard = dtbsOnCard(fs)
        val lower = onCard.associateBy { it.lowercase() }
        val known = catalog.filter { it.dtb.lowercase() in lower }.map { it.copy(dtb = lower.getValue(it.dtb.lowercase())) }
        val named = known.map { it.dtb.lowercase() }.toSet() + catalog.map { it.dtb.lowercase() }
        val extra = onCard.filter { it.lowercase() !in named }.map { ZenithModel("card:$it", FAMILY_CARD, "", it.removeSuffix(".dtb").removeSuffix(".DTB"), it) }
        return known + extra
    }

    /** extlinux.conf with its FDT line pointing at [dtb] (added after the LINUX line if there is none). */
    fun withDtb(text: String, dtb: String): String {
        require(validDtbName(dtb)) { "Not a device tree name: $dtb" }
        val lines = normalize(text).toMutableList()
        if (lines.isEmpty()) throw IllegalStateException("extlinux.conf is empty")
        val at = lines.indexOfFirst { FDT.containsMatchIn(it) }
        if (at >= 0) {
            lines[at] = FDT.find(lines[at])!!.groupValues[1] + "FDT /" + dtb
        } else {
            val linux = lines.indexOfFirst { it.trim().startsWith("LINUX") }
            if (linux < 0) throw IllegalStateException("No LINUX line in extlinux.conf")
            lines.add(linux + 1, "  FDT /$dtb")
        }
        return lines.joinToString("\n") + "\n"
    }

    /** LF endings, no spaces or CR at the end of a line, no empty lines at the end. */
    fun normalize(text: String): List<String> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n').map { it.trimEnd(' ', '\t') }.toMutableList()
        while (lines.isNotEmpty() && lines.last().isEmpty()) lines.removeAt(lines.size - 1)
        return lines
    }

    /** Sets [dtb] as the card's device tree, keeping a copy of the previous extlinux.conf in extlinux/backups. */
    fun apply(fs: BootFs, dtb: String, log: (String) -> Unit = {}) {
        if (!validDtbName(dtb)) throw IllegalArgumentException("Not a device tree name: $dtb")
        if (!fs.isFile(CONF)) throw IllegalStateException("extlinux/extlinux.conf is missing: this is not a Zenith card")
        val onCard = dtbsOnCard(fs).firstOrNull { it.equals(dtb, true) } ?: throw IllegalStateException("$dtb is not on the card")
        val old = fs.readText(CONF)
        val new = withDtb(old, onCard)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        var name = "extlinux.conf.$stamp"
        var n = 2
        while (fs.isFile("$BACKUPS/$name")) name = "extlinux.conf.$stamp-${n++}"
        fs.writeText("$BACKUPS/$name", old)
        log("extlinux.conf saved as $BACKUPS/$name")
        fs.writeText(CONF, new)
        log("FDT /$onCard")
        // the newest copies are kept
        fs.listFiles(BACKUPS).filter { it.startsWith("extlinux.conf.") }.sortedDescending().drop(KEEP_BACKUPS).forEach { runCatching { fs.delete("$BACKUPS/$it") } }
        fs.flush()
    }
}
