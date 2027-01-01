package com.jason3x.r36sinstaller.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.jason3x.r36sinstaller.MainViewModel
import com.jason3x.r36sinstaller.Tab
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.ui.AppTheme
import com.jason3x.r36sinstaller.ui.Card
import com.jason3x.r36sinstaller.ui.DtbScreen
import com.jason3x.r36sinstaller.ui.HelpScreen
import com.jason3x.r36sinstaller.ui.InstallScreen
import com.jason3x.r36sinstaller.ui.Muted
import com.jason3x.r36sinstaller.ui.Palette
import com.jason3x.r36sinstaller.ui.PillTabs
import com.jason3x.r36sinstaller.ui.SecondButton
import com.jason3x.r36sinstaller.ui.Title

const val APP_VERSION = "2.1.1"

fun main(args: Array<String>) {
    // The elevated copy of the app: writes the card, shows no window
    if (args.size == 2 && args[0] == Elevation.HELPER_FLAG) { WriterHelper.main(arrayOf(args[1])); return }
    application {
        val vm = remember { MainViewModel() }
        Window(
            onCloseRequest = { vm.closeCard(); exitApplication() },
            title = "R36S Installer",
            icon = remember { runCatching { BitmapPainter(useResource("icon.png", ::loadImageBitmap)) }.getOrNull() },
            state = rememberWindowState(size = DpSize(520.dp, 820.dp)),
        ) { AppTheme { App(vm) } }
    }
}

@Composable
fun App(vm: MainViewModel) {
    Box(Modifier.fillMaxSize().background(Palette.Background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().widthIn(max = 760.dp).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(16.dp))
            Text("R36S Installer", color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Muted("ArkOS4Clone · dArkOS4Clone · dArkOSen · ROCKNIX · ZyperOS · Zenith · PaperPlane · X7 Game · muOS · AndR36oid")
            Spacer(Modifier.height(14.dp))
            PillTabs(
                listOf(stringResource(R.string.r36_tab_install), stringResource(R.string.r36_tab_dtb), stringResource(R.string.r36_tab_help), stringResource(R.string.r36_tab_about)),
                vm.tab.ordinal,
                { if (!vm.busy) vm.tab = Tab.entries[it] },
                Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                when (vm.tab) {
                    Tab.INSTALL -> InstallScreen(vm)
                    Tab.DTB -> DtbScreen(vm)
                    Tab.HELP -> HelpScreen(vm)
                    Tab.ABOUT -> AboutScreen()
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun AboutScreen() {
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(stringResource(R.string.r36_tab_about))
        Card {
            Text("R36S Installer $APP_VERSION", color = Palette.Text, fontWeight = FontWeight.Bold)
            Muted(stringResource(R.string.r36_desktop_about_text))
            Spacer(Modifier.height(8.dp))
            Text("by Jason3x", color = Palette.AccentLight)
            Spacer(Modifier.height(8.dp))
            SecondButton("☕ " + stringResource(R.string.r36_support), Modifier.fillMaxWidth()) { uri.openUri("https://ko-fi.com/jason3x") }
        }
        Card {
            Text(stringResource(R.string.r36_about_credits), color = Palette.Text, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            OsTarget.entries.distinctBy { it.repo }.forEach { os ->
                SecondButton(os.repo, Modifier.fillMaxWidth()) { uri.openUri("https://github.com/${os.repo}") }
            }
            Spacer(Modifier.height(6.dp))
            Muted(stringResource(R.string.r36_about_andr))
            Spacer(Modifier.height(4.dp))
            Muted(stringResource(R.string.r36_about_licenses))
            Spacer(Modifier.height(4.dp))
            Muted(stringResource(R.string.r36_desktop_about_libs))
        }
    }
}
