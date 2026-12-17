package com.jason3x.r36sinstaller.desktop

import androidx.compose.runtime.Composable
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The strings of the Android app (values-xx/r36_strings.xml, copied into the jar), in the
 * system language, falling back to English string by string as Android does.
 */
object Strings {
    private val cache = HashMap<String, Map<String, String>>()

    private fun load(folder: String): Map<String, String>? = cache.getOrPut(folder) {
        // The Android app's strings, then the few that only the desktop app has
        listOf("/strings/$folder.xml", "/strings-desktop/$folder.xml").fold(emptyMap<String, String>()) { acc, path ->
            val stream = Strings::class.java.getResourceAsStream(path)
            if (stream == null) acc else acc + stream.use { parse(it.readBytes().toString(Charsets.UTF_8)) }
        }
    }.takeIf { it.isNotEmpty() }

    /** Android resource folders to try, most specific first, for [locale]. */
    fun folders(locale: Locale): List<String> {
        val lang = when (locale.language) { "iw" -> "he"; "in" -> "id"; "no" -> "nb"; else -> locale.language }
        val country = locale.country
        val out = mutableListOf<String>()
        if (country.isNotEmpty()) out += "values-$lang-r$country"
        // Languages the app ships with a single region
        when (lang) { "zh" -> if (country != "TW" && country != "HK") out += "values-zh-rCN" else out += "values-zh-rTW"; "nb" -> out += "values-nb-rNO"; "bn" -> out += "values-bn-rBD" }
        out += "values-$lang"
        return out.distinct()
    }

    @Volatile var locale: Locale = Locale.getDefault()
        set(v) { field = v; chain = null }
    @Volatile private var chain: List<Map<String, String>>? = null

    private fun chain(): List<Map<String, String>> = chain ?: (folders(locale).mapNotNull { load(it) } + listOfNotNull(load("values"))).also { chain = it }

    fun get(id: String, vararg args: Any): String {
        val raw = chain().firstNotNullOfOrNull { it[id] } ?: id
        return if (args.isEmpty()) raw else runCatching { String.format(locale, raw, *args) }.getOrDefault(raw)
    }

    /** Android resource XML in, id -> text out (escapes undone as Android does). */
    fun parse(xml: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
        val nodes = doc.getElementsByTagName("string")
        val out = HashMap<String, String>()
        for (i in 0 until nodes.length) {
            val n = nodes.item(i) as org.w3c.dom.Element
            out[n.getAttribute("name")] = unescape(n.textContent)
        }
        return out
    }

    fun unescape(s: String): String {
        var t = s.trim()
        if (t.length >= 2 && t.first() == '"' && t.last() == '"') t = t.substring(1, t.length - 1)
        val sb = StringBuilder()
        var i = 0
        while (i < t.length) {
            val c = t[i]
            if (c == '\\' && i + 1 < t.length) {
                when (val d = t[i + 1]) {
                    'n' -> sb.append('\n'); 't' -> sb.append('\t')
                    'u' -> if (i + 5 < t.length + 0 && t.length >= i + 6) { sb.append(t.substring(i + 2, i + 6).toInt(16).toChar()); i += 4 } else sb.append('u')
                    else -> sb.append(d)
                }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }
}

@Composable
fun stringResource(id: String, vararg args: Any): String = Strings.get(id, *args)
