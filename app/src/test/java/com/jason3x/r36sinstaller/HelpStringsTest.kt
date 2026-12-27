package com.jason3x.r36sinstaller

import java.io.File
import org.junit.Test

class HelpStringsTest {
    @Test fun everyHelpStringExistsInEveryLanguage() {
        // The help screen asks for these names: a missing one would show the raw id
        val res = File("src/main/res")
        val kt = File("src/main/java/com/jason3x/r36sinstaller/ui/HelpScreen.kt").readText()
        val names = Regex("""R\.string\.(r36_[a-z0-9_]+)""").findAll(kt).map { it.groupValues[1] }.toSet()
        val folders = res.listFiles { f -> f.isDirectory && File(f, "r36_strings.xml").exists() }!!
        for (dir in folders) {
            val xml = File(dir, "r36_strings.xml").readText()
            for (n in names) assert(xml.contains("name=\"$n\"")) { "${dir.name} misses $n" }
        }
    }
}
