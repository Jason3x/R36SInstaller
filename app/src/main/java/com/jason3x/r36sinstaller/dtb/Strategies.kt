package com.jason3x.r36sinstaller.dtb

import com.jason3x.r36sinstaller.data.OsTarget

/** Which system is on a card, from the files its boot partition holds. */
object OsDetector {
    /** ZyperOS boot partition names, per console (same list as ZyperFlasher's Handheld). */
    val ZYPER_LABELS = mapOf("R36SBOOT" to "R36S", "PX2BOOT" to "GKD Pixel 2", "BRICKBOOT" to "TrimUI Brick", "SMARTBOOT" to "TrimUI Smart Pro")

    /** The console a ZyperOS card was made for, read from the partition name; null if not a ZyperOS name. */
    fun zyperConsole(fs: BootFs): String? {
        val l = fs.label ?: return null
        return ZYPER_LABELS.entries.firstOrNull { l.equals(it.key, true) || l.contains(it.key, true) }?.value
    }

    fun detect(fs: BootFs): OsTarget? = when {
        fs.isFile("andr36oid-profiles.txt") || fs.isFile("andr36oid-build.txt") -> OsTarget.ANDR36OID
        zyperConsole(fs) != null -> OsTarget.ZYPEROS
        fs.isFile("r36s-boot.txt") -> OsTarget.ZYPEROS
        MuosFlow.looksLikeMuos(fs) -> OsTarget.MUOS
        ZenithFlow.looksLikeZenith(fs) -> OsTarget.ZENITH
        fs.isDir("extlinux") && (fs.isFile("KERNEL") || fs.isDir("overlays")) -> OsTarget.ROCKNIX
        fs.isFile("dtb/r36_devices.ini") || fs.isDir("dtb/r36s") -> OsTarget.DARKOSEN
        fs.isDir("consoles") && fs.isDir("consoles/kernel") ->
            // dArkOS builds of lcdyk ship clone.sh/expandtoexfat.sh; both share the same DTB flow
            if (fs.isFile("clone.sh") || fs.list().any { it.contains("darkos", true) }) OsTarget.DARKOS4CLONE else OsTarget.ARKOS4CLONE
        fs.isDir("consoles") -> OsTarget.ARKOS4CLONE
        else -> null
    }
}

// ---------------------------------------------------------------------------------------------
// ArkOS4Clone / dArkOS4Clone (lcdyk0517/arkos4clone, dtbTools since its 2026 rework)
// ---------------------------------------------------------------------------------------------

data class CloneConsole(
    val realName: String,
    val chip: String,
    val brands: List<Pair<String, String>>,
    val extraSources: List<String>,
    /** False for a console folder the catalog doesn't list (added by the creator since): no chip data, so no overclock. */
    val known: Boolean = true,
)

data class CloneCatalog(val consoles: List<CloneConsole>, val brands: List<String>)

object CloneCatalogParser {
    /** Reads dtbTools/internal/console/config.go: its Consoles and Brands lists. */
    fun parse(go: String): CloneCatalog {
        val start = go.indexOf("var Consoles")
        val brandsStart = go.indexOf("var Brands")
        val body = if (start >= 0) go.substring(start, if (brandsStart > start) brandsStart else go.length) else ""
        val consoles = mutableListOf<CloneConsole>()
        // Each console is a { ... } block at depth 1 of the slice
        var depth = 0
        var blockStart = -1
        for ((i, c) in body.withIndex()) {
            if (c == '{') {
                depth++
                if (depth == 2) blockStart = i
            } else if (c == '}') {
                if (depth == 2 && blockStart >= 0) {
                    parseBlock(body.substring(blockStart, i + 1))?.let { consoles += it }
                    blockStart = -1
                }
                depth--
            }
        }
        val brands = if (brandsStart >= 0) {
            val b = go.substring(brandsStart)
            val inner = b.substring(b.indexOf('{') + 1, b.indexOf('}'))
            Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(inner).map { it.groupValues[1] }.toList()
        } else emptyList()
        return CloneCatalog(consoles, brands)
    }

    private val realName = Regex("""RealName:\s*"([^"]+)"""")
    private val chip = Regex("""Chip:\s*(\w+)""")
    private val brandEntry = Regex("""\{\s*Brand:\s*"([^"]*)",\s*DisplayName:\s*"([^"]*)"\s*}""")
    private val extras = Regex("""ExtraSources:\s*\[]string\{([^}]*)}""")

    private fun parseBlock(block: String): CloneConsole? {
        val name = realName.find(block)?.groupValues?.get(1) ?: return null
        val chipId = when (chip.find(block)?.groupValues?.get(1)) {
            "ChipRK3326S" -> CloneFlow.CHIP_RK3326S
            else -> CloneFlow.CHIP_RK3326
        }
        val brands = brandEntry.findAll(block).map { it.groupValues[1] to it.groupValues[2] }.toList()
        val ex = extras.find(block)?.groupValues?.get(1)?.let { s ->
            Regex("\"([^\"]*)\"").findAll(s).map { it.groupValues[1] }.toList()
        } ?: emptyList()
        return CloneConsole(name, chipId, brands, ex)
    }
}

data class Overclock(val cpuMax: Int, val cpuBoot: Int, val gpu: Int, val ddr: Int, val voltage: Boolean)

object CloneFlow {
    const val CHIP_RK3326 = "rk3326"
    const val CHIP_RK3326S = "rk3326s"
    const val K44 = "4.4"
    const val K510 = "5.10"
    const val BATTERY_ORIGINAL = "original"
    const val BATTERY_FIX = "arkos4clone_fix"

    fun cpuOptions(chip: String) = if (chip == CHIP_RK3326S)
        listOf(408, 600, 816, 1008, 1200, 1248, 1296, 1416, 1512)
    else listOf(408, 600, 816, 1008, 1200, 1248, 1296, 1368, 1416, 1440, 1464, 1488, 1512, 1608)

    fun gpuOptions(chip: String, kernel: String) = when {
        chip == CHIP_RK3326S || kernel == K510 -> listOf(200, 300, 400, 480, 520, 600)
        else -> listOf(200, 300, 400, 480, 520, 600, 650)
    }

    fun ddrOptions(chip: String, kernel: String) = when {
        chip == CHIP_RK3326S -> listOf(192, 786, 1056, 1440)
        kernel == K510 -> listOf(194, 328, 450, 666, 786, 924, 1032)
        else -> listOf(194, 328, 450, 528, 666, 786, 924, 1040)
    }

    fun defaultOc(chip: String) = Overclock(1296, 1296, 520, if (chip == CHIP_RK3326S) 1056 else 666, false)

    /**
     * Kernels the app offers: 4.4 only. The 5.10 kernel is left out on purpose, the console doesn't boot
     * with it (blinking cursor at the top left). [apply] still knows how to copy it.
     */
    @Suppress("UNUSED_PARAMETER")
    fun kernels(fs: BootFs): List<String> = listOf(K44)

    /** Battery drivers of the 4.4 kernel present on the card. */
    fun batteries(fs: BootFs): List<String> =
        listOf(BATTERY_ORIGINAL, BATTERY_FIX).filter { fs.isFile("consoles/kernel/$it/Image") }

    /**
     * Console folders on the card: the catalog's consoles the card holds, then the folders the catalog doesn't
     * list (a console its creator added to the image since), as long as they hold a .dtb: they copy the same
     * way. Empty or test folders stay out. A folder of the unlisted kind has no chip data, so no overclock.
     */
    fun consolesOnCard(fs: BootFs, catalog: CloneCatalog): List<CloneConsole> {
        val folders = fs.listDirs("consoles").filter { it !in setOf("kernel", "dtbo", "logo") }
        val listed = catalog.consoles.filter { c -> folders.any { it.equals(c.realName, true) } }
        val others = folders.filter { f -> listed.none { it.realName.equals(f, true) } && fs.listFiles("consoles/$f").any { it.endsWith(".dtb", true) } }
            .sortedBy { it.lowercase() }
            .map { CloneConsole(it, CHIP_RK3326, emptyList(), emptyList(), known = false) }
        return listed + others
    }

    /** dtbTools' CleanTargetDirectory: old DTBs, ini files and boot pictures out of the root. */
    fun clean(fs: BootFs) {
        val exts = listOf(".dtb", ".ini", ".orig", ".tony")
        for (f in fs.listFiles("")) {
            if (exts.any { f.lowercase().endsWith(it) } || f == ".cn") fs.delete(f)
        }
        if (fs.isDir("BMPs")) fs.delete("BMPs")
    }

    fun apply(fs: BootFs, console: CloneConsole, kernel: String, battery: String, oc: Overclock?, log: (String) -> Unit) {
        val src = "consoles/${fs.listDirs("consoles").first { it.equals(console.realName, true) }}"
        log("clean")
        clean(fs)
        // copyConsoleFiles: the 4.4 DTB sits in the folder, the 5.10 one of the same name in 5.10/
        for (name in fs.list(src)) {
            val path = "$src/$name"
            when {
                fs.isDir(path) && name == K510 -> Unit
                fs.isDir(path) -> fs.copyDirContents(path, name)
                kernel == K510 && name.lowercase().endsWith(".dtb") -> {
                    val alt = "$src/$K510/$name"
                    if (!fs.isFile(alt)) throw IllegalStateException("5.10 DTB not found: $alt")
                    fs.copyFile(alt, name)
                }
                else -> fs.copyFile(path, name)
            }
            log(name)
        }
        val imageDir = if (kernel == K510) K510 else battery
        val image = "consoles/kernel/$imageDir/Image"
        if (!fs.isFile(image)) throw IllegalStateException("Kernel Image not found: $image")
        log("kernel/$imageDir/Image")
        fs.copyFile(image, "Image")
        if (oc != null) {
            fs.writeText("boot.ini", applyOverclock(fs.readText("boot.ini"), oc, kernel))
            log("boot.ini (overclock)")
        }
        for (extra in console.extraSources) {
            val p = "consoles/${extra.trimEnd('/')}"
            if (fs.isDir(p)) { fs.copyDirContents(p, ""); log(extra) }
        }
        fs.flush()
    }

    /** dtbTools' ApplyOverclockingToBootIni. */
    fun applyOverclock(bootIni: String, oc: Overclock, kernel: String): String {
        var content = bootIni
        val args = "max_cpufreq=${oc.cpuMax} boot_cpufreq=${oc.cpuBoot} max_gpufreq=${oc.gpu} max_ddrfreq=${oc.ddr}"
        val re = Regex("""(setenv\s+bootargs\s+"[^"]*?)((?:\s+(?:max_cpufreq|boot_cpufreq|max_gpufreq|boot_gpufreq|max_ddrfreq|boot_ddrfreq)=\d+)*)\s*"""")
        content = re.replace(content) { m -> m.groupValues[1] + " " + args + "\"" }
        if (oc.voltage) {
            val overlay = if (kernel == K510) "consoles/dtbo/5.10/rk3326-oc-voltage.dtbo" else "consoles/dtbo/rk3326-oc-voltage.dtbo"
            content = content.replaceFirst(
                "setenv dtb_loadaddr \"0x01f00000\"",
                "setenv dtb_loadaddr \"0x01f00000\"\nsetenv dtbo_loadaddr \"0x01f30000\""
            )
            val out = StringBuilder()
            val lines = content.split("\n")
            for ((i, line) in lines.withIndex()) {
                out.append(line)
                if (line.contains("load mmc 1:1 \${dtb_loadaddr}")) {
                    out.append("\nload mmc 1:1 \${dtbo_loadaddr} ").append(overlay)
                        .append("\n\nfdt addr \${dtb_loadaddr}\nfdt resize 8192\nfdt apply \${dtbo_loadaddr}")
                }
                if (i < lines.size - 1) out.append("\n")
            }
            content = out.toString()
        }
        return content
    }
}

// ---------------------------------------------------------------------------------------------
// dArkOSen (djparentx/dArkOSen-R36S, boot/dtb/ and its select_device scripts)
// ---------------------------------------------------------------------------------------------

data class DarkosenModel(val name: String, val variant: String)

object DarkosenFlow {
    val VARIANTS = listOf("r36s", "clone", "soysauce")
    const val BACKUP = "select_device backup"

    /**
     * The models, as the SELECT MODEL scripts list them: the sections of r36_devices.ini, each with
     * its variant, kept when dtb/<variant>/<model> is on the card. Folders the ini doesn't name
     * are added under their own variant, unless they only differ by case from one it names.
     */
    fun models(fs: BootFs): List<DarkosenModel> {
        val ini = if (fs.isFile("dtb/r36_devices.ini")) parseIni(fs.readText("dtb/r36_devices.ini")) else emptyMap()
        val variants = (VARIANTS + ini.values).distinct()
        val folders = variants.associateWith { v -> if (fs.isDir("dtb/$v")) fs.listDirs("dtb/$v") else emptyList() }
        val out = mutableListOf<DarkosenModel>()
        for ((name, v) in ini) if (folders[v].orEmpty().any { it == name }) out += DarkosenModel(name, v)
        for ((name, v) in ini) if (out.none { it.name == name } && folders[v].orEmpty().any { it.equals(name, true) }) out += DarkosenModel(name, v)
        for ((v, list) in folders) for (f in list.sorted()) {
            if (out.none { it.name.equals(f, true) }) out += DarkosenModel(f, v)
        }
        return out
    }

    /** Variants in the scripts' order, then any other the ini uses. */
    fun variants(models: List<DarkosenModel>) =
        (VARIANTS + models.map { it.variant }).distinct().filter { v -> models.any { it.variant == v } }

    fun parseIni(text: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        var section: String? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.startsWith(";") || line.startsWith("#") || line.isEmpty()) continue
            if (line.startsWith("[") && line.endsWith("]")) { section = line.substring(1, line.length - 1); map[section] = "unknown"; continue }
            val kv = line.split("=", limit = 2)
            if (section != null && kv.size == 2 && kv[0].trim() == "variant") map[section] = kv[1].trim()
        }
        return map
    }

    /** The boot pictures folder the script picks for a model. */
    fun imagesFor(model: String) = when {
        model.contains("ProMax") || model.contains("R45H") || model.contains("R46H") -> "1024"
        model.contains("R36S-Plus") -> "720"
        model.contains("R50H") -> "1280"
        else -> "640"
    }

    fun apply(fs: BootFs, model: DarkosenModel, log: (String) -> Unit) {
        val folder = fs.listDirs("dtb/${model.variant}").let { l -> l.firstOrNull { it == model.name } ?: l.firstOrNull { it.equals(model.name, true) } }
            ?: throw IllegalStateException("Folder not found: dtb/${model.variant}/${model.name}")
        val src = "dtb/${model.variant}/$folder"
        // As the scripts do: the current DTBs, boot pictures and marker saved to "select_device backup"
        val current = fs.listFiles("").filter { f -> f.lowercase().let { it.endsWith(".dtb") || it.endsWith(".bmp") } || f.startsWith("DTBs installed - ") }
        if (current.isNotEmpty()) {
            if (fs.isDir(BACKUP)) for (f in fs.listFiles(BACKUP)) fs.delete("$BACKUP/$f")
            for (f in current) fs.copyFile(f, "$BACKUP/$f")
            log("$BACKUP (${current.size})")
        }
        for (f in fs.listFiles("")) if (f.lowercase().endsWith(".dtb")) { fs.delete(f); log("- $f") }
        val images = "dtb/images/${imagesFor(model.name)}"
        if (fs.isDir(images)) for (f in fs.listFiles(images)) { fs.copyFile("$images/$f", f); log(f) }
        for (f in fs.listFiles(src)) { fs.copyFile("$src/$f", f); log(f) }
        for (f in fs.listFiles("")) if (f.startsWith("DTBs installed - ")) fs.delete(f)
        fs.writeText("DTBs installed - ${model.name}", "Selected : ${model.name}\nVariant  : ${model.variant}\nBy R36S Installer (Android)\n")
        fs.flush()
    }
}

// ---------------------------------------------------------------------------------------------
// ZyperOS (tarikbc/ZyperOS, installer/src-tauri/src/r36s.rs): zy_panel= in r36s-boot.txt
// ---------------------------------------------------------------------------------------------

data class ZyperBoard(
    val id: String,
    val name: String,
    val group: String,
    /** The zy_panel= value (overlays/panel-NAME.dtbo), or null: the card's own default, or a clone board. */
    val panel: String?,
    /** A clone board's zy_clone= value (overlays/clone-ID.dtbo). */
    val clone: String? = null,
    /** The handheld named by zy_handheld= (the R36H's boards), or null. */
    val handheld: String? = null,
    /** The board-parts ID named by zy_board= (overlays/board-ID.dtbo), or null. */
    val parts: String? = null,
    val tested: Boolean = false,
)

object ZyperFlow {
    const val BOOT_TXT = "r36s-boot.txt"
    val PANELS = listOf("0", "1", "2", "3", "4", "4v22", "plus")

    private fun board(id: String, name: String, group: String, panel: String) = ZyperBoard(id, name, group, panel)
    private fun carried(id: String, name: String, panel: String, handheld: String) = ZyperBoard(id, name, "common", panel, handheld = handheld)
    private fun ownParts(id: String, name: String, group: String, panel: String, parts: String) = ZyperBoard(id, name, group, panel, parts = parts)
    private fun clone(id: String, name: String, tested: Boolean) = ZyperBoard(id, name, "clone", null, clone = id, tested = tested)

    /** The boards the ZyperOS installer offers (installer/src-tauri/src/r36s.rs BOARDS): genuine boards, clone boards, then each panel. */
    val BOARDS = listOf(
        ZyperBoard("not-sure", "Not sure (panel 4)", "common", null),
        board("v12-panel4", "R36S-V12 · panel 4", "common", "4"),
        board("v12-panel0", "R36S-V12 · panel 0", "common", "0"),
        board("v21", "R36S-V21", "common", "4v22"),
        board("v21-2537", "R36S-V21 2537 or 2547", "common", "4"),
        board("v22", "R36S-V22", "common", "4v22"),
        board("v30", "R36S-V30", "common", "4v22"),
        board("plus-v20", "R36S Plus-V20", "common", "plus"),
        ownParts("rgb20s", "Powkiddy RGB20S", "common", "rgb20s", "rgb20s"),
        carried("hl-r36h-v20", "HL-R36H-V20", "4", "r36h"),
        carried("hl-r36h-v21", "HL-R36H-V21", "4v22", "r36h"),
        board("y02", "R36S-Y02", "other", "0"),
        ownParts("r36xx-v21", "R36XX-V21", "other", "4v22", "r36xx"),
        board("rk3326-d3", "RK3326-D3", "other", "4"),
        clone("v1p3a", "R36S-V12 Variant 1 · Panel 3 A", false),
        clone("v1p8a", "R36S-V12 Variant 1 · Panel 8 A", false),
        clone("v2p1", "R36S-V12 Variant 2 · Panel 1", true),
        clone("v2p1a", "R36S-V12 Variant 2 · Panel 1 A", false),
        clone("v3p3", "R36S-V12 Variant 3 · Panel 3", true),
        clone("v3pa", "R36S-V12 Variant 3 · Panel A", true),
        clone("g80p8", "G80C-MB or G80CA-MB · Panel 8", true),
        clone("g80p9", "G80C-MB or G80CA-MB · Panel 9", false),
        clone("k36p1", "K36 · Panel 1", false),
        clone("k36p4", "K36 · Panel 4", false),
        clone("ultrav1", "R36 Ultra · V1", false),
        clone("ultrav2", "R36 Ultra · V2", false),
        board("panel-0", "Panel 0", "panel", "0"),
        board("panel-1", "Panel 1", "panel", "1"),
        board("panel-2", "Panel 2", "panel", "2"),
        board("panel-3", "Panel 3", "panel", "3"),
        board("panel-4", "Panel 4", "panel", "4"),
        board("panel-4v22", "Panel 4v22", "panel", "4v22"),
        board("panel-plus", "Panel Plus (720x720)", "panel", "plus"),
    )

    /** Boards read from ZyperOS Installer's own list (installer/src-tauri/src/r36s.rs), null if unreadable. Panels are left out: they come from the card. */
    fun parseBoards(rs: String): List<ZyperBoard>? {
        val start = rs.indexOf("pub const BOARDS")
        if (start < 0) return null
        val end = rs.indexOf("];", start).takeIf { it > 0 } ?: return null
        val body = rs.substring(start, end)
        val found = mutableListOf<Pair<Int, ZyperBoard>>()
        Regex("""Board\s*\{\s*id:\s*NOT_SURE,\s*name:\s*"([^"]+)"""").find(body)?.let {
            found += it.range.first to ZyperBoard("not-sure", it.groupValues[1] + " (panel 4)", "common", null)
        }
        val four = """\(\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)"\s*\)"""
        Regex("""(?<![\w])board$four""").findAll(body).forEach { m ->
            val (id, name, group, panel) = m.destructured
            if (group != "panel") found += m.range.first to ZyperBoard(id, name, group, panel)
        }
        val five = """\(\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)"\s*\)"""
        Regex("""(?<![\w])own_parts$five""").findAll(body).forEach { m ->
            val (id, name, group, panel, parts) = m.destructured
            found += m.range.first to ZyperBoard(id, name, group, panel, parts = parts)
        }
        Regex("""(?<![\w])carried$four""").findAll(body).forEach { m ->
            val (id, name, panel, handheld) = m.destructured
            found += m.range.first to ZyperBoard(id, name, "common", panel, handheld = handheld)
        }
        Regex("""(?<![\w])clone\(\s*"([^"]+)",\s*"([^"]+)",\s*(true|false)\s*\)""").findAll(body).forEach { m ->
            val (id, name, tested) = m.destructured
            found += m.range.first to ZyperBoard(id, name, "clone", null, clone = id, tested = tested == "true")
        }
        return found.sortedBy { it.first }.map { it.second }.takeIf { it.size >= 3 }
    }

    private fun overlayNames(fs: BootFs, prefix: String): List<String> =
        fs.listFiles("overlays").mapNotNull { Regex("""^$prefix-(.+)\.dtbo$""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }

    /** The sections the DTB tab sorts the boards into (this app's own, not ZyperOS's group names). */
    enum class Section { ORIGINAL, PLUS, BRANDS, CLONE, CLONE_OTHER }

    private val ORIGINALS = setOf("not-sure", "v12-panel4", "v12-panel0", "v21", "v21-2537", "v22", "v30", "y02", "r36xx-v21")
    private val PLUS = setOf("plus-v20", "hl-r36h-v20", "hl-r36h-v21")
    private val CLONES_OTHER = listOf("g80", "k36", "ultra")

    /** Where a board goes: a clone by its ID, a known genuine board by its ID, any board unknown to this app in "other brands". */
    fun sectionOf(b: ZyperBoard): Section {
        val id = (b.clone ?: b.id).lowercase().removePrefix("clone-")
        return when {
            b.clone != null -> if (CLONES_OTHER.any { id.startsWith(it) }) Section.CLONE_OTHER else Section.CLONE
            b.id in ORIGINALS -> Section.ORIGINAL
            b.id in PLUS -> Section.PLUS
            else -> Section.BRANDS
        }
    }

    /** "By panel" choices: one per overlays/panel-NAME.dtbo the card holds. */
    fun panelsOnCard(fs: BootFs): List<ZyperBoard> =
        overlayNames(fs, "panel")
            .sortedWith(compareBy({ it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 99 }, { it }))
            .map { ZyperBoard("panel-$it", if (it == "plus") "Panel Plus (720x720)" else "Panel $it", "panel", it) }

    /** The clone boards the card holds an overlay for: overlays/clone-ID.dtbo. */
    fun cloneIdsOnCard(fs: BootFs): List<String> = overlayNames(fs, "clone").sorted()

    /** Those clone boards by name: the installer's own where it knows the ID, "Clone ID" for the others. */
    fun cloneBoards(ids: List<String>, known: List<ZyperBoard>): List<ZyperBoard> {
        val order = known.filter { it.clone != null }.map { it.clone!!.lowercase() }
        return ids.sortedWith(compareBy({ order.indexOf(it.lowercase()).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it })).map { id ->
            known.firstOrNull { it.clone.equals(id, ignoreCase = true) }?.copy(clone = id, id = "clone-$id")
                ?: ZyperBoard("clone-$id", "Clone $id", "clone", null, clone = id)
        }
    }

    private fun sets(line: String, key: String) = line.trimStart().startsWith("$key=")

    private fun valueIn(text: String, key: String): String? =
        text.lines().lastOrNull { sets(it, key) }?.trimStart()?.removePrefix("$key=")?.trim()

    fun panelIn(text: String): String? = valueIn(text, "zy_panel")
    fun cloneIn(text: String): String? = valueIn(text, "zy_clone")
    fun handheldIn(text: String): String? = valueIn(text, "zy_handheld")
    fun partsIn(text: String): String? = valueIn(text, "zy_board")

    /** What r36s-boot.txt picks, for display: the clone board (it wins over a panel), or the panel. */
    fun currentIn(text: String): String? = cloneIn(text)?.let { "clone $it" } ?: panelIn(text)

    /**
     * [text] without the lines setting any of [outKeys] and, with a [value], "key=value" put after the
     * commented-out example (#key=), or at the end. The rest as it was, the file's line ends kept.
     * Same placement as r36s.rs's with_line.
     */
    private fun withLine(text: String, outKeys: List<String>, key: String, value: String?): String {
        val nl = if (text.contains("\r\n")) "\r\n" else "\n"
        val out = StringBuilder()
        var placed = value == null
        for (line in text.split(Regex("(?<=\n)"))) {
            if (line.isEmpty()) continue
            val bare = line.trimEnd('\n', '\r')
            if (outKeys.any { sets(bare, it) }) continue
            out.append(line)
            if (!placed && bare.trimStart().startsWith("#$key=")) {
                if (!line.endsWith("\n")) out.append(nl)
                out.append(key).append('=').append(value).append(nl)
                placed = true
            }
        }
        if (!placed) {
            if (out.isNotEmpty() && !out.endsWith("\n")) out.append(nl)
            out.append(key).append('=').append(value).append(nl)
        }
        return out.toString()
    }

    /** r36s-boot.txt with [panel] (null: no line, the card's own default). A board is a panel or a clone, never both. */
    fun withPanel(text: String, panel: String?): String = withLine(text, listOf("zy_panel", "zy_clone"), "zy_panel", panel)

    /** r36s-boot.txt picking [board]: its panel or its clone board, and the handheld it names (or none). */
    fun withBoard(text: String, board: ZyperBoard): String {
        val withValue = if (board.clone != null) withLine(text, listOf("zy_panel", "zy_clone"), "zy_clone", board.clone)
        else withPanel(text, board.panel)
        val withHandheld = withLine(withValue, listOf("zy_handheld"), "zy_handheld", board.handheld)
        return withLine(withHandheld, listOf("zy_board"), "zy_board", board.parts)
    }

    fun apply(fs: BootFs, board: ZyperBoard) {
        // Any overlay the card holds is valid, even for a panel or a board this app didn't know
        board.clone?.let { c -> if (!fs.isFile("overlays/clone-$c.dtbo")) throw IllegalStateException("This card has no overlays/clone-$c.dtbo") }
        board.panel?.let { p -> if (!fs.isFile("overlays/panel-$p.dtbo")) throw IllegalStateException("This card has no overlays/panel-$p.dtbo") }
        board.parts?.let { q -> if (!fs.isFile("overlays/board-$q.dtbo")) throw IllegalStateException("This card has no overlays/board-$q.dtbo") }
        fs.writeText(BOOT_TXT, withBoard(fs.readText(BOOT_TXT), board))
        fs.flush()
    }
}

// ---------------------------------------------------------------------------------------------
// ROCKNIX (RK3326): automatic detection by ADC, or a fixed extlinux.conf.<device>
// ---------------------------------------------------------------------------------------------

object RocknixFlow {
    const val CONF = "extlinux/extlinux.conf"
    const val AUTO_BACKUP = "extlinux/extlinux.conf.auto"

    /** The extlinux.conf.<device> files the image ships, one per device left out of auto-detection. */
    fun devices(fs: BootFs): List<String> =
        fs.listFiles("extlinux").filter { it.startsWith("extlinux.conf.") && it != "extlinux.conf.auto" }
            .map { it.removePrefix("extlinux.conf.") }.sorted()

    fun current(fs: BootFs): String? {
        if (!fs.isFile(CONF)) return null
        val fdt = fs.readText(CONF).lines().map { it.trim() }.firstOrNull { it.startsWith("FDT ") } ?: return null
        return fdt.removePrefix("FDT").trim().removePrefix("/").removeSuffix(".dtb")
    }

    /** null puts the automatic extlinux.conf back. */
    fun apply(fs: BootFs, device: String?) {
        if (!fs.isFile(AUTO_BACKUP) && fs.isFile(CONF) && current(fs) == null) fs.copyFile(CONF, AUTO_BACKUP)
        if (device == null) {
            if (fs.isFile(AUTO_BACKUP)) fs.copyFile(AUTO_BACKUP, CONF)
        } else {
            fs.copyFile("extlinux/extlinux.conf.$device", CONF)
        }
        fs.flush()
    }

    /** A panel overlay the user picked, as overlays/mipi-panel.dtbo (ROCKNIX's R36S 2024 screens). */
    fun installPanelOverlay(fs: BootFs, data: ByteArray) {
        // an old overlay left damaged by a cut-short write has nothing to back up
        fs.dropIfDamaged("overlays/mipi-panel.dtbo")
        if (fs.isFile("overlays/mipi-panel.dtbo") && !fs.isFile("overlays/mipi-panel.dtbo.orig"))
            fs.copyFile("overlays/mipi-panel.dtbo", "overlays/mipi-panel.dtbo.orig")
        fs.write("overlays/mipi-panel.dtbo", data)
        fs.flush()
    }
}

// ---------------------------------------------------------------------------------------------
// AndR36oid (andr36oid/releases): the card carries its own list of console profiles
// (BOOT/andr36oid-profiles.txt, "folder|console|name|flags") and a folder per profile. As in
// andr36oid_sdflasher, choosing one copies its device trees and pictures to the root of BOOT
// and records it in andr36oid-profile.txt.
// ---------------------------------------------------------------------------------------------

data class AndrProfile(val id: String, val console: String, val name: String, val experimental: Boolean, val hidden: Boolean, val also: List<String>)

object AndrFlow {
    const val LIST = "andr36oid-profiles.txt"
    const val CURRENT = "andr36oid-profile.txt"
    private val PICTURES = listOf("logo.bmp", "logo_kernel.bmp", "battery_0.bmp", "battery_1.bmp", "battery_2.bmp", "battery_3.bmp", "battery_fail.bmp")
    private val SET = Regex("^[0-9]{2,5}x[0-9]{2,5}(-[a-z0-9][a-z0-9-]{0,47})?$")

    fun parse(text: String): List<AndrProfile> = text.lines().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return@mapNotNull null
        val f = line.split('|')
        val id = f.getOrNull(0)?.trim()?.trim('/') ?: return@mapNotNull null
        if (f.size < 3 || id.isEmpty()) return@mapNotNull null
        val flags = f.getOrNull(3)?.split(',')?.map { it.trim() } ?: emptyList()
        AndrProfile(
            id, f[1].trim(), f[2].trim(), "experimental" in flags, "hidden" in flags,
            flags.filter { it.startsWith("also=") }.flatMap { it.removePrefix("also=").split(';') }.map { it.trim() }.filter { it.isNotEmpty() },
        )
    }

    /** The profiles the card lists and really has a folder for, hidden copies left out. */
    fun profiles(fs: BootFs): List<AndrProfile> {
        if (!fs.isFile(LIST)) throw IllegalStateException("andr36oid-profiles.txt")
        return parse(fs.readText(LIST)).filter { !it.hidden && fs.isDir(it.id) }
    }

    fun current(fs: BootFs): String? = if (fs.isFile(CURRENT)) fs.readText(CURRENT).trim().ifEmpty { null } else null

    fun apply(fs: BootFs, profile: AndrProfile, log: (String) -> Unit = {}) {
        val dir = profile.id
        require(Regex("^(Devices|Panels|Experimental)/[A-Za-z0-9_-]+$").matches(dir)) { "invalid profile $dir" }
        val files = fs.listFiles(dir)
        val dtbs = files.filter { it.endsWith(".dtb") }
        require(dtbs.isNotEmpty()) { "no device tree in $dir" }
        // the pictures: in a shared Pictures/<set> folder named by pictures.txt, else in the profile folder
        val set = if ("pictures.txt" in files) fs.readText("$dir/pictures.txt").trim() else null
        if (set != null) require(SET.matches(set)) { "invalid picture set $set" }
        val pictures: List<Pair<String, String>> =
            if (set != null) PICTURES.map { it to "Pictures/$set/$it" }
            else files.filter { it.endsWith(".bmp") }.map { it to "$dir/$it" }
        for ((_, src) in pictures) require(fs.isFile(src)) { "missing $src" }
        // everything is read before the first write
        val data = linkedMapOf<String, ByteArray>()
        for (n in dtbs) data[n] = fs.read("$dir/$n")
        if ("boot.ini-android" in files) data["boot.ini-android"] = fs.read("$dir/boot.ini-android")
        for ((n, src) in pictures) data[n] = fs.read(src)
        for ((n, b) in data) { fs.write(n, b); log(n) }
        fs.writeText(CURRENT, profile.id + "\n")
        fs.flush()
    }
}
