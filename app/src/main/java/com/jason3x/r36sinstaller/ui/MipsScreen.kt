package com.jason3x.r36sinstaller.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jason3x.r36sinstaller.MainViewModel
import com.jason3x.r36sinstaller.MipsStep
import com.jason3x.r36sinstaller.Phase
import com.jason3x.r36sinstaller.flash.FlashSession
import com.jason3x.r36sinstaller.mips.MipsDevice
import eu.depau.etchdroid.R

/** The TreeFrogUI screen, opened from its tile in the Install tab: restore a MIPS console's stock backup, then put TreeFrogUI on the card. */
@Composable
fun MipsScreen(vm: MainViewModel) {
    LaunchedEffect(Unit) { if (vm.mipsDevices == null && !vm.mipsLoading) vm.loadMips() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (vm.mipsStep) {
            MipsStep.PICK -> PickStep(vm)
            MipsStep.RESTORE -> RestoreStep(vm)
            MipsStep.COPY -> CopyStep(vm)
            MipsStep.DONE -> DoneStep(vm)
        }
    }
}

@Composable
private fun Step(n: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Palette.Accent), contentAlignment = Alignment.Center) {
            Text("$n", color = Palette.OnAccent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Title(title)
    }
}

@Composable
private fun PickStep(vm: MainViewModel) {
    Title(stringResource(R.string.r36_mips_title))
    Muted(stringResource(R.string.r36_mips_intro))
    Notice(stringResource(R.string.r36_mips_not_r36s), Palette.Warn)
    Muted(stringResource(R.string.r36_mips_pick))
    if (vm.mipsLoading) Muted(stringResource(R.string.r36_mips_loading))
    vm.mipsError?.let { Notice(it, Palette.Danger) }
    vm.mipsDevices?.forEach { d -> DeviceCard(d) { vm.pickMips(d) } }
    if (!vm.mipsLoading) SecondButton(stringResource(R.string.r36_refresh), Modifier.fillMaxWidth()) { vm.loadMips() }
    SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.mipsBack() }
    Muted(stringResource(R.string.r36_mips_license))
}

@Composable
private fun DeviceCard(d: MipsDevice, onClick: () -> Unit) {
    Card(onClick = onClick) {
        Text(d.name, color = Palette.Text, fontWeight = FontWeight.SemiBold)
        if (d.hasBackup) Muted("${d.backup.file} · ${formatSize(d.backup.size)}")
        else Muted(stringResource(R.string.r36_mips_no_backup_short))
    }
}

@Composable
private fun RestoreStep(vm: MainViewModel) {
    val d = vm.mipsDevice ?: return
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.mipsPickLocal(uri) }
    val running = FlashSession.busy && vm.mipsRestoring
    Step(1, stringResource(R.string.r36_mips_step1))
    Card {
        Text(d.name, color = Palette.Text, fontWeight = FontWeight.SemiBold)
        if (d.hasBackup) Muted("${d.backup.file} · ${formatSize(d.backup.size)}")
        if (d.note.isNotEmpty()) Muted(d.note)
    }
    Notice(stringResource(R.string.r36_mips_step1_hint, d.name), Palette.Warn)
    (vm.mipsError ?: vm.error.takeIf { vm.mipsRestoring })?.let { Notice(it, Palette.Danger) }
    if (running) {
        val label = when (vm.phase) {
            Phase.DOWNLOAD -> R.string.r36_phase_download
            Phase.CHECKSUM -> R.string.r36_phase_checksum
            Phase.PREPARE -> R.string.r36_phase_prepare
            Phase.WRITE -> R.string.r36_phase_write
            Phase.VERIFY -> R.string.r36_phase_verify
        }
        Progress(stringResource(label), vm.done, vm.total, FlashSession.imageName)
        SecondButton(stringResource(R.string.r36_cancel), Modifier.fillMaxWidth()) { vm.cancel() }
        return
    }
    val prepared = FlashSession.ready.takeIf { vm.mipsRestoring }
    if (prepared != null) {
        val activity = androidx.compose.ui.platform.LocalContext.current as android.app.Activity
        Notice(stringResource(R.string.r36_image_ready, prepared.imageName, formatSize(prepared.size)), Palette.AccentLight)
        MainButton(stringResource(R.string.r36_write_with_etchdroid)) { vm.openWriter(activity) }
    } else if (d.hasBackup) {
        MainButton(stringResource(R.string.r36_mips_write)) { vm.mipsStartRestore() }
    } else {
        Notice(stringResource(R.string.r36_mips_no_backup), Palette.Warn)
    }
    SecondButton(stringResource(R.string.r36_mips_pick_file), Modifier.fillMaxWidth()) { picker.launch(arrayOf("*/*")) }
    SecondButton(stringResource(R.string.r36_mips_skip), Modifier.fillMaxWidth()) { vm.mipsSkipRestore() }
    SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.mipsBack() }
}

@Composable
private fun CopyStep(vm: MainViewModel) {
    val d = vm.mipsDevice ?: return
    Step(2, stringResource(R.string.r36_mips_step2))
    Muted(stringResource(R.string.r36_mips_step2_hint, d.name))
    vm.mipsError?.let { Notice(it, Palette.Danger) }
    if (vm.mipsBusy) {
        val label = when (vm.mipsPhase) {
            0 -> R.string.r36_mips_phase_download
            1 -> R.string.r36_mips_phase_checksum
            else -> R.string.r36_mips_phase_copy
        }
        Progress(stringResource(label), vm.mipsDone, vm.mipsTotal, vm.mipsCurrent, count = vm.mipsPhase == 2)
        return
    }
    if (vm.readers.isEmpty()) Notice(stringResource(R.string.r36_plug_reader), Palette.Warn)
    vm.readers.forEach { r -> Card(onClick = { vm.selectReader(r) }, selected = vm.reader == r) { Text(r.name, color = Palette.Text) } }
    MainButton(stringResource(R.string.r36_mips_copy), enabled = vm.reader != null) { vm.mipsCopy() }
    SecondButton(stringResource(R.string.r36_refresh), Modifier.fillMaxWidth()) { vm.refreshReaders() }
    SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.mipsBack() }
    Muted(stringResource(R.string.r36_mips_license))
}

@Composable
private fun DoneStep(vm: MainViewModel) {
    Step(3, stringResource(R.string.r36_mips_done_title))
    Notice(stringResource(R.string.r36_mips_done_text), Palette.AccentLight)
    SecondButton(stringResource(R.string.r36_mips_again), Modifier.fillMaxWidth()) { vm.mipsBack() }
}

@Composable
private fun Progress(label: String, done: Long, total: Long, name: String, count: Boolean = false) {
    Card {
        Text(label, color = Palette.Text, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        val frac = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
        val bar = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
        if (frac != null) LinearProgressIndicator({ frac }, bar, color = Palette.Accent, trackColor = Palette.Background)
        else LinearProgressIndicator(bar, color = Palette.Accent, trackColor = Palette.Background)
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                frac == null -> if (count) "$done" else formatSize(done)
                count -> "${(frac * 100).toInt()} %  ·  $done / $total"
                else -> "${(frac * 100).toInt()} %  ·  ${formatSize(done)} / ${formatSize(total)}"
            },
            color = Palette.Text,
        )
        if (name.isNotEmpty()) Muted(name)
    }
}
