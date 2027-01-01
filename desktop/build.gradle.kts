import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

group = "com.jason3x.r36sinstaller"
version = "2.1.1"

// The logic shared with the Android app is copied here at build time (it is pure Kotlin/Java), so
// both apps always use the same DTB, release and image code. The two screens that show it are copied
// too, with the few Android-only lines swapped for their desktop counterparts.
val androidApp = rootDir.resolve("../app/src/main")
val sharedKotlin = listOf(
    "data/GitHub.kt", "data/ImageReader.kt", "data/OsTarget.kt", "data/Downloader.kt",
    "dtb/BootFs.kt", "dtb/DirBootFs.kt", "dtb/RawFat.kt", "dtb/Strategies.kt", "dtb/AndrExtras.kt", "dtb/ZenithFlow.kt", "dtb/MuosFlow.kt",
    "usb/RawDisk.kt", "usb/Sector0.kt", "ui/Theme.kt", "ui/DtbScreen.kt", "ui/HelpScreen.kt",
)
val generated = layout.buildDirectory.dir("generated")
val syncShared by tasks.registering(Sync::class) {
    from(androidApp.resolve("java")) {
        include(sharedKotlin.map { "com/jason3x/r36sinstaller/$it" })
        include("de/waldheinz/**")
        eachFile {
            if (name == "DtbScreen.kt" || name == "HelpScreen.kt") filter { line ->
                when {
                    line.startsWith("import eu.depau.etchdroid.R") -> "import com.jason3x.r36sinstaller.desktop.R"
                    line.startsWith("import androidx.activity") -> ""
                    line.startsWith("import androidx.compose.ui.res.stringResource") -> "import com.jason3x.r36sinstaller.desktop.stringResource\nimport com.jason3x.r36sinstaller.desktop.rememberFilePicker"
                    line.contains("rememberLauncherForActivityResult") -> "    val picker = rememberFilePicker { f -> f?.let(vm::installRocknixOverlay) }"
                    else -> line
                }
            }
        }
    }
    into(generated.map { it.dir("shared") })
}
// Strings: every language of the Android app, read at run time (values-fr/r36_strings.xml -> strings/values-fr.xml)
val syncStrings by tasks.registering(Sync::class) {
    from(androidApp.resolve("res")) {
        include("values*/r36_strings.xml")
        eachFile { path = "strings/" + relativePath.parent.lastName + ".xml" }
        includeEmptyDirs = false
    }
    from(androidApp.resolve("assets")) { include("clone_consoles.go", "zenith_catalog.json"); into("assets") }
    into(generated.map { it.dir("resources") })
}
// R.string.<name> constants, so the copied screens compile unchanged
val genR by tasks.registering {
    val xml = androidApp.resolve("res/values/r36_strings.xml")
    val xmlDesktop = projectDir.resolve("src/main/resources/strings-desktop/values.xml")
    val out = generated.map { it.file("r/R.kt") }
    inputs.files(xml, xmlDesktop); outputs.file(out)
    doLast {
        val names = Regex("""<string name="([A-Za-z0-9_]+)"""").findAll(xml.readText() + xmlDesktop.readText()).map { it.groupValues[1] }.toSortedSet()
        out.get().asFile.apply {
            parentFile.mkdirs()
            writeText(buildString {
                append("package com.jason3x.r36sinstaller.desktop\n\n/** Generated: the names of the strings of the Android app (values/r36_strings.xml). */\nobject R {\n    object string {\n")
                names.forEach { append("        const val $it = \"$it\"\n") }
                append("    }\n}\n")
            })
        }
    }
}
sourceSets["main"].java.srcDir(generated.map { it.dir("shared") })
sourceSets["main"].kotlin.srcDir(generated.map { it.dir("shared") })
sourceSets["main"].kotlin.srcDir(generated.map { it.dir("r") })
sourceSets["main"].resources.srcDir(generated.map { it.dir("resources") })
tasks.matching { it.name.startsWith("compile") || it.name.endsWith("Resources") || it.name.startsWith("kspKotlin") }.configureEach {
    dependsOn(syncShared, syncStrings, genR)
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.json:json:20240303")
    implementation("org.tukaani:xz:1.10")
    implementation("org.apache.commons:commons-compress:1.27.1")
    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.jason3x.r36sinstaller.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "R36S Installer"
            packageVersion = "2.1.1"
            vendor = "Jason3x"
            description = "Write and set up R36S / RK3326 handheld systems"
            modules("java.prefs", "java.xml", "jdk.unsupported", "java.net.http")
            windows { menuGroup = "R36S Installer"; upgradeUuid = "6f1f7a9e-3a54-4d6e-9c0e-7a36b5d0c136"; iconFile.set(project.file("icons/icon.ico")) }
            macOS { bundleID = "com.jason3x.r36sinstaller"; iconFile.set(project.file("icons/icon.icns")) }
            linux { iconFile.set(project.file("icons/icon.png")) }
        }
    }
}
