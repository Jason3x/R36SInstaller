package com.jason3x.r36sinstaller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jason3x.r36sinstaller.InstallStep
import com.jason3x.r36sinstaller.MainViewModel
import com.jason3x.r36sinstaller.Phase
import com.jason3x.r36sinstaller.Source
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.desktop.R
import com.jason3x.r36sinstaller.desktop.rememberFilePicker
import com.jason3x.r36sinstaller.desktop.stringResource

/** The "Install" tab of the desktop app: system, image, card, write. Same steps as the Android app. */
@Composable
fun InstallScreen(vm: MainViewModel) {
    when (vm.step) {
        InstallStep.OS -> OsStep(vm)
        InstallStep.IMAGE -> ImageStep(vm)
        InstallStep.CARD -> CardStep(vm)
        InstallStep.WORKING -> WorkingStep(vm)
        InstallStep.DONE -> DoneStep(vm)
    }
}

private fun osDescription(os: OsTarget) = when (os) {
    OsTarget.ARKOS4CLONE -> R.string.r36_os_arkos4clone
    OsTarget.DARKOS4CLONE -> R.string.r36_os_darkos4clone
    OsTarget.DARKOSEN -> R.string.r36_os_darkosen
    OsTarget.ROCKNIX -> R.string.r36_os_rocknix
    OsTarget.ZYPEROS -> R.string.r36_os_zyperos
    OsTarget.ZENITH -> R.string.r36_os_zenith
    OsTarget.PAPERPLANE -> R.string.r36_os_paperplane
    OsTarget.X7GAME -> R.string.r36_os_x7game
    OsTarget.MUOS -> R.string.r36_os_muos
    OsTarget.ANDR36OID -> R.string.r36_os_andr36oid
}

@Composable
private fun StepHeader(n: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Palette.Accent), contentAlignment = Alignment.Center) {
            Text("$n", color = Palette.OnAccent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Title(title)
    }
}

@Composable
private fun OsStep(vm: MainViewModel) {
    var sel by remember { mutableStateOf(OsTarget.DARKOSEN) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepHeader(1, stringResource(R.string.r36_choose_system))
        HeroCard(sel.displayName, stringResource(osDescription(sel)), sel.repo, stringResource(R.string.r36_selected), Color(sel.accent))
        Muted(stringResource(R.string.r36_change_system))
        val beta = stringResource(R.string.r36_beta)
        OsTarget.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { os ->
                    Box(Modifier.weight(1f)) {
                        IconTile(os.displayName, Color(os.accent), if (os.includePrereleases && os.betaLabel) beta else null, os == sel) { sel = os }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        MainButton(stringResource(R.string.r36_continue_with, sel.displayName)) { vm.pickOs(sel) }
    }
}

@Composable
private fun ImageStep(vm: MainViewModel) {
    val os = vm.os ?: return
    val picker = rememberFilePicker { f -> f?.let(vm::pickLocal) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepHeader(2, stringResource(R.string.r36_choose_image, os.displayName))
        if (os == OsTarget.ROCKNIX) Notice(stringResource(R.string.r36_rocknix_ab_hint), Palette.Warn)
        if (os.includePrereleases) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (os.betaLabel) R.string.r36_show_beta else R.string.r36_show_prereleases), color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Switch(vm.prereleasesOn(os), { vm.togglePrereleases(it) }, enabled = !vm.loadingImages, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Warn))
        }
        when {
            vm.loadingImages -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), color = Palette.AccentLight, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp)); Muted(stringResource(R.string.r36_loading_releases))
            }
            vm.imagesError != null -> Notice(vm.imagesError!!, Palette.Danger)
        }
        vm.images.forEach { img ->
            Card(onClick = { vm.pickImage(img) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(img.displayName, fontWeight = FontWeight.SemiBold, color = Palette.Text, fontSize = 14.sp)
                        Muted(buildString {
                            append(img.release); append(" · "); append(formatSize(img.totalSize))
                            if (img.parts.size > 1) append(" · ${img.parts.size} parts")
                        })
                    }
                    if (img.prerelease) Text(stringResource(if (os.betaLabel) R.string.r36_beta else R.string.r36_prerelease), color = Palette.Warn, fontSize = 12.sp)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.r36_verify_option), color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Switch(vm.verify, { vm.changeVerify(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Accent))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondButton(stringResource(R.string.r36_back)) { vm.back() }
            SecondButton(stringResource(R.string.r36_refresh)) { vm.loadImages() }
        }
        SecondButton(stringResource(R.string.r36_desktop_pick_local_image), Modifier.fillMaxWidth()) { picker.launch() }
    }
}

@Composable
private fun CardStep(vm: MainViewModel) {
    val src = vm.source ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepHeader(3, stringResource(R.string.r36_choose_card))
        Card {
            Muted(stringResource(R.string.r36_image))
            Text(src.name, color = Palette.Text, fontWeight = FontWeight.SemiBold)
            if (src is Source.Release) Muted("${src.choice.release} · ${formatSize(src.choice.totalSize)}")
        }
        Title(stringResource(R.string.r36_desktop_pick_disk))
        if (vm.readers.isEmpty()) Notice(stringResource(R.string.r36_desktop_no_disk), Palette.Warn)
        vm.readers.forEach { d ->
            Card(onClick = { vm.selectReader(d) }, selected = vm.reader == d) { Text(d.name, color = Palette.Text) }
        }
        Notice(stringResource(R.string.r36_desktop_admin_hint), Palette.AccentLight)
        Notice(stringResource(R.string.r36_erase_warning), Palette.Warn)
        vm.error?.let { Notice(it, Palette.Danger) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondButton(stringResource(R.string.r36_back)) { vm.back() }
            SecondButton(stringResource(R.string.r36_refresh)) { vm.refreshReaders() }
        }
        MainButton(stringResource(if (src is Source.Release) R.string.r36_download_and_write else R.string.r36_write), enabled = vm.reader != null) { vm.start() }
    }
    vm.eraseConfirm?.let { d ->
        AlertDialog(
            onDismissRequest = { vm.dismissErase() },
            containerColor = Palette.Surface,
            title = { Text(stringResource(R.string.r36_desktop_erase_title), color = Palette.Text, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.r36_desktop_erase_body, d.label, formatSize(d.size), src.name), color = Palette.Text) },
            confirmButton = { TextButton({ vm.confirmErase() }) { Text(stringResource(R.string.r36_desktop_erase_yes), color = Palette.Danger, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ vm.dismissErase() }) { Text(stringResource(R.string.r36_cancel), color = Palette.AccentLight) } },
        )
    }
}

@Composable
private fun WorkingStep(vm: MainViewModel) {
    val label = when (vm.phase) {
        Phase.DOWNLOAD -> R.string.r36_phase_download
        Phase.CHECKSUM -> R.string.r36_phase_checksum
        Phase.PREPARE -> R.string.r36_phase_prepare
        Phase.WRITE -> R.string.r36_phase_write
        Phase.VERIFY -> R.string.r36_phase_verify
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepHeader(4, stringResource(label))
        Muted(stringResource(if (vm.phase == Phase.PREPARE) R.string.r36_desktop_prepare_hint else R.string.r36_desktop_write_hint))
        Card {
            val frac = if (vm.total > 0) (vm.done.toFloat() / vm.total).coerceIn(0f, 1f) else null
            val bar = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
            if (frac != null) LinearProgressIndicator({ frac }, bar, color = Palette.Accent, trackColor = Palette.Background)
            else LinearProgressIndicator(bar, color = Palette.Accent, trackColor = Palette.Background)
            Spacer(Modifier.height(10.dp))
            val writing = vm.phase == Phase.WRITE || vm.phase == Phase.VERIFY
            Text(
                when {
                    frac == null -> if (writing) "…" else formatSize(vm.done)
                    // while writing, the counters are bytes of the compressed file read so far
                    else -> "${(frac * 100).toInt()} %" + if (writing) "" else "  ·  ${formatSize(vm.done)} / ${formatSize(vm.total)}"
                },
                color = Palette.Text, fontWeight = FontWeight.SemiBold,
            )
            Muted(vm.source?.name ?: "")
        }
        SecondButton(stringResource(R.string.r36_cancel), Modifier.fillMaxWidth()) { vm.cancel() }
    }
}

@Composable
private fun DoneStep(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepHeader(5, stringResource(R.string.r36_done_title))
        if (vm.os == OsTarget.ROCKNIX) {
            Notice(stringResource(R.string.r36_done_text_rocknix, vm.os?.displayName ?: ""), Palette.AccentLight)
            SecondButton(stringResource(R.string.r36_pick_panel_optional), Modifier.fillMaxWidth()) { vm.configureDtbNow() }
        } else {
            Notice(stringResource(R.string.r36_done_text, vm.os?.displayName ?: ""), Palette.AccentLight)
            MainButton(stringResource(R.string.r36_configure_dtb_now)) { vm.configureDtbNow() }
        }
        SecondButton(stringResource(R.string.r36_install_another), Modifier.fillMaxWidth()) { vm.back() }
    }
}
