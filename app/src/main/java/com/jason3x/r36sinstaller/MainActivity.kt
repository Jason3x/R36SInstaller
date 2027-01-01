package com.jason3x.r36sinstaller

import eu.depau.etchdroid.R
import eu.depau.etchdroid.BuildConfig

import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.ui.AppTheme
import com.jason3x.r36sinstaller.ui.Card
import com.jason3x.r36sinstaller.ui.DtbScreen
import com.jason3x.r36sinstaller.ui.HelpScreen
import com.jason3x.r36sinstaller.ui.MipsScreen
import com.jason3x.r36sinstaller.ui.InstallScreen
import com.jason3x.r36sinstaller.ui.Muted
import com.jason3x.r36sinstaller.ui.Palette
import com.jason3x.r36sinstaller.ui.PillTabs
import com.jason3x.r36sinstaller.ui.SecondButton
import com.jason3x.r36sinstaller.ui.Title

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleResult(intent)
        setContent {
            AppTheme {
                val busy = vm.busy || vm.dtbBusy || vm.mipsBusy || vm.arcadiaBusy
                LaunchedEffect(busy) {
                    if (busy) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                // Long copies run in this screen, not in the writer's service: keep the processor awake too
                androidx.compose.runtime.DisposableEffect(vm.mipsBusy || vm.arcadiaBusy) {
                    val lock = if (vm.mipsBusy || vm.arcadiaBusy) (getSystemService(POWER_SERVICE) as android.os.PowerManager)
                        .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "R36SInstaller::copy").also { it.acquire(3 * 60 * 60 * 1000L) } else null
                    onDispose { if (lock?.isHeld == true) lock.release() }
                }
                // The image has just been prepared: hand it to EtchDroid's writer
                val auto = com.jason3x.r36sinstaller.flash.FlashSession.autoLaunch
                LaunchedEffect(auto) { if (auto) vm.openWriter(this@MainActivity) }
                App(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) vm.refreshReaders()
        handleResult(intent)
    }

    /** EtchDroid's last screen sends the user back here with the outcome. */
    private fun handleResult(i: Intent?) {
        if (i == null || !i.hasExtra(EXTRA_WRITE_OK)) return
        val ok = i.getBooleanExtra(EXTRA_WRITE_OK, false)
        i.removeExtra(EXTRA_WRITE_OK)
        vm.onWriterResult(ok)
    }

    companion object {
        const val EXTRA_WRITE_OK = "r36.write_ok"

        /** Used by EtchDroid's ProgressActivity: back to R36S Installer after writing. */
        @JvmStatic
        fun afterWrite(ctx: android.content.Context, success: Boolean): Intent =
            Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WRITE_OK, success)
            }
    }

    override fun onResume() {
        super.onResume()
        if (!vm.busy) vm.refreshReaders()
    }

    // Readers plugged or unplugged while the app is open. This is a receiver and not a manifest
    // filter: a filter relaunches this activity, and with it closes EtchDroid's screens on top of it.
    private val usbReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context?, i: Intent?) { if (!vm.busy) vm.refreshReaders() }
    }

    override fun onStart() {
        super.onStart()
        val f = android.content.IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        androidx.core.content.ContextCompat.registerReceiver(this, usbReceiver, f, androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStop() {
        runCatching { unregisterReceiver(usbReceiver) }
        super.onStop()
    }
}

@Composable
fun App(vm: MainViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .safeDrawingPadding()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text("R36S Installer", color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Muted("ArkOS4Clone · dArkOS4Clone · dArkOSen · ROCKNIX · ZyperOS · Zenith · PaperPlane · X7 Game · TreeFrogUI · Project Arcadia · muOS · AndR36oid")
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
                Tab.HELP -> HelpScreen(vm, showTreeFrog = true)
                Tab.ABOUT -> AboutScreen()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun AboutScreen() {
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(stringResource(R.string.r36_tab_about))
        Card {
            Text("R36S Installer ${BuildConfig.VERSION_NAME}", color = Palette.Text, fontWeight = FontWeight.Bold)
            Muted(stringResource(R.string.r36_about_text))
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
            Spacer(Modifier.height(10.dp))
            Text("TreeFrogUI", color = Palette.Text, fontWeight = FontWeight.Bold)
            CreditGroup(null, com.jason3x.r36sinstaller.mips.Mips.creditsProgram, uri)
            CreditGroup(stringResource(R.string.r36_credits_backups), com.jason3x.r36sinstaller.mips.Mips.creditsBackups, uri)
            CreditGroup(stringResource(R.string.r36_credits_files), com.jason3x.r36sinstaller.mips.Mips.creditsAssets, uri)
            Spacer(Modifier.height(10.dp))
            Text("Project Arcadia", color = Palette.Text, fontWeight = FontWeight.Bold)
            CreditGroup(null, com.jason3x.r36sinstaller.mips.Arcadia.creditsProgram, uri)
            CreditGroup(stringResource(R.string.r36_credits_built_on), com.jason3x.r36sinstaller.mips.Arcadia.creditsBase, uri)
            Spacer(Modifier.height(6.dp))
            Muted(stringResource(R.string.r36_about_andr))
            Spacer(Modifier.height(4.dp))
            Muted(stringResource(R.string.r36_about_licenses))
            Spacer(Modifier.height(4.dp))
            Muted(stringResource(R.string.r36_about_libs))
        }
    }
}

/** One group of credit buttons, with an optional small sub-heading. */
@Composable
private fun CreditGroup(label: String?, items: List<Pair<String, String>>, uri: androidx.compose.ui.platform.UriHandler) {
    if (label != null) { Spacer(Modifier.height(4.dp)); Muted(label) }
    items.forEach { (name, url) -> SecondButton(name, Modifier.fillMaxWidth()) { uri.openUri(url) } }
}
