package com.jason3x.r36sinstaller.dtb

/** One console model of the muOS port's list (models.txt on the card's boot partition). [uboot] is its U-Boot control DTB, empty for none. */
data class MuosModel(val id: String, val name: String, val uboot: String)

/**
 * muOS (MustardOS) for R36S / R35S, the unofficial port laurorual/MustardOS-R36S-port. The card's small boot
 * partition holds models.txt (one model per line: id, name and the model's U-Boot DTB, separated by tabs),
 * and the console reads model.txt there at its next start. Choosing a model means what the port's
 * select-model script does: copy the model's U-Boot DTB over the one U-Boot loads (clones need theirs),
 * then write the model id to model.txt.
 */
object MuosFlow {
    const val MODELS = "models.txt"
    const val SELECTOR = "select-model.sh"
    const val MODEL = "model.txt"
    /** The U-Boot control DTB the card boots with. */
    const val UBOOT = "rk3326-muos-r35s-panel0-uboot.dtb"

    private val SAFE = Regex("""[A-Za-z0-9._-]+""")

    fun validId(id: String) = SAFE.matches(id)
    fun validUboot(name: String) = name.isEmpty() || (SAFE.matches(name) && name.endsWith(".dtb", true))

    /** Whether the boot partition is the port's one (its model list and selector are there). */
    fun looksLikeMuos(fs: BootFs) = fs.isFile(MODELS) && fs.isFile(SELECTOR)

    fun parseModels(text: String): List<MuosModel> =
        text.replace("\r\n", "\n").replace('\r', '\n').split('\n').mapNotNull { raw ->
            if (raw.isBlank() || raw.trimStart().startsWith("#")) return@mapNotNull null
            val c = raw.split('\t')
            if (c.size < 2) return@mapNotNull null
            val id = c[0].trim(); val name = c[1].trim(); val ub = c.getOrNull(2)?.trim().orEmpty()
            if (!validId(id) || name.isEmpty() || !validUboot(ub)) null else MuosModel(id, name, ub)
        }.distinctBy { it.id }

    fun modelsOnCard(fs: BootFs): List<MuosModel> = if (fs.isFile(MODELS)) parseModels(fs.readText(MODELS)) else emptyList()

    /** The model chosen so far (first line of model.txt), null if none (the console keeps its default, Panel 0). */
    fun current(fs: BootFs): String? =
        if (fs.isFile(MODEL)) fs.readText(MODEL).lineSequence().firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } else null

    fun apply(fs: BootFs, model: MuosModel, log: (String) -> Unit = {}) {
        val m = modelsOnCard(fs).firstOrNull { it.id == model.id } ?: throw IllegalStateException("${model.id} is not in models.txt")
        if (m.uboot.isNotEmpty()) {
            if (!fs.isFile(m.uboot)) throw IllegalStateException("${m.uboot} is not on the card. Nothing changed.")
            val src = fs.read(m.uboot)
            if (src.isEmpty()) throw IllegalStateException("${m.uboot} is empty. Nothing changed.")
            val cur = if (fs.isFile(UBOOT)) fs.read(UBOOT) else null
            if (cur == null || !cur.contentEquals(src)) {
                fs.write(UBOOT, src)
                fs.flush()
                if (!fs.read(UBOOT).contentEquals(src)) throw IllegalStateException("Could not copy ${m.uboot}. Check the card and try again.")
                log("${m.uboot} copied to $UBOOT")
            }
        }
        fs.writeText(MODEL, m.id + "\n")
        log("model.txt: ${m.id}")
        for (f in listOf("$MODEL.failed", "$MODEL.unknown")) if (fs.isFile(f)) fs.delete(f)
        fs.flush()
    }
}
