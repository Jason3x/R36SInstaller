package com.jason3x.r36sinstaller.ui

import com.jason3x.r36sinstaller.mips.Arcadia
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import com.jason3x.r36sinstaller.ArcadiaMode
import com.jason3x.r36sinstaller.ArcadiaStep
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
    Step(1, stringResource(R.string.r36_mips_step1))
    Card {
        Text(d.name, color = Palette.Text, fontWeight = FontWeight.SemiBold)
        if (d.hasBackup) Muted("${d.backup.file} · ${formatSize(d.backup.size)}")
        if (d.note.isNotEmpty()) Muted(d.note)
    }
    Notice(stringResource(R.string.r36_mips_step1_hint, d.name), Palette.Warn)
    vm.mipsError?.let { Notice(it, Palette.Danger) }
    if (vm.mipsBusy) {
        val label = when (vm.mipsPhase) {
            3 -> R.string.r36_mips_phase_backup
            4 -> R.string.r36_mips_phase_checksum
            5 -> R.string.r36_mips_phase_format
            else -> R.string.r36_mips_phase_extract
        }
        Progress(stringResource(label), vm.mipsDone, vm.mipsTotal, vm.mipsCurrent, count = false)
        return
    }
    if (vm.readers.isEmpty()) Notice(stringResource(R.string.r36_plug_reader), Palette.Warn)
    vm.readers.forEach { r -> Card(onClick = { vm.selectReader(r) }, selected = vm.reader == r) { Text(r.name, color = Palette.Text) } }
    if (d.hasBackup) {
        MainButton(stringResource(R.string.r36_mips_write), enabled = vm.reader != null) { vm.mipsStartRestore() }
    } else {
        Notice(stringResource(R.string.r36_mips_no_backup), Palette.Warn)
    }
    SecondButton(stringResource(R.string.r36_refresh), Modifier.fillMaxWidth()) { vm.refreshReaders() }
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


/** Project Arcadia (HiChip E3100, R36S V2.7 clone): installed over the console's own card, or on a new card. */
@Composable
fun ArcadiaScreen(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (vm.arcadiaStep) {
            ArcadiaStep.MODE -> {
                Title("Project Arcadia")
                Muted(stringResource(R.string.r36_arc_intro))
                Muted(stringResource(R.string.r36_arc_pc_note))
                Notice(stringResource(R.string.r36_arc_only), Palette.Warn)
                Card(onClick = { vm.arcadiaChoose(ArcadiaMode.IN_PLACE) }) {
                    Text(stringResource(R.string.r36_arc_inplace), color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.r36_arc_inplace_hint))
                }
                Card(onClick = { vm.arcadiaChoose(ArcadiaMode.NEW_CARD) }) {
                    Text(stringResource(R.string.r36_arc_new), color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.r36_arc_new_hint))
                }
                Muted(stringResource(R.string.r36_arc_tools_title))
                for ((m, t, h) in listOf(
                    Triple(ArcadiaMode.UPDATE, R.string.r36_arc_update, R.string.r36_arc_update_hint),
                    Triple(ArcadiaMode.GAMES, R.string.r36_arc_games, R.string.r36_arc_games_hint),
                    Triple(ArcadiaMode.COVERS, R.string.r36_arc_covers, R.string.r36_arc_covers_hint),
                    Triple(ArcadiaMode.CHECK, R.string.r36_arc_check, R.string.r36_arc_check_hint),
                    Triple(ArcadiaMode.LOGS, R.string.r36_arc_logs, R.string.r36_arc_logs_hint),
                    Triple(ArcadiaMode.RESTORE, R.string.r36_arc_restore, R.string.r36_arc_restore_hint),
                )) Card(onClick = { vm.arcadiaChoose(m) }) {
                    Text(stringResource(t), color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(h))
                }
                SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.arcadiaBack() }
                Muted(stringResource(R.string.r36_arc_credit))
            }
            ArcadiaStep.BOARD -> {
                Step(1, stringResource(R.string.r36_arc_board_title))
                Muted(stringResource(R.string.r36_arc_board_hint))
                vm.arcadiaError?.let { Notice(it, Palette.Danger) }
                if (vm.arcadiaBusy) { Progress(stringResource(R.string.r36_mips_phase_checksum), vm.arcadiaDone, vm.arcadiaTotal, ""); return@Column }
                if (vm.readers.isEmpty()) Notice(stringResource(R.string.r36_plug_reader), Palette.Warn)
                vm.readers.forEach { r -> Card(onClick = { vm.selectReader(r) }, selected = vm.reader == r) { Text(r.name, color = Palette.Text) } }
                MainButton(stringResource(R.string.r36_arc_board_read), enabled = vm.reader != null) { vm.arcadiaReadBoard() }
                SecondButton(stringResource(R.string.r36_refresh), Modifier.fillMaxWidth()) { vm.refreshReaders() }
                Notice(stringResource(R.string.r36_arc_rescue_warn), Palette.Warn)
                SecondButton(stringResource(R.string.r36_arc_board_rescue), Modifier.fillMaxWidth()) { vm.arcadiaUseRescue() }
                SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.arcadiaBack() }
            }
            ArcadiaStep.RUN -> {
                if (vm.arcadiaMode !in listOf(ArcadiaMode.NEW_CARD, ArcadiaMode.IN_PLACE)) { ArcadiaToolRun(vm); return@Column }
                val newCard = vm.arcadiaMode == ArcadiaMode.NEW_CARD
                Step(if (newCard) 2 else 1, stringResource(if (newCard) R.string.r36_arc_run_new else R.string.r36_arc_run_inplace))
                Muted(stringResource(R.string.r36_arc_run_hint))
                vm.arcadiaError?.let { Notice(it, Palette.Danger) }
                if (vm.arcadiaBusy) {
                    val label = when (vm.arcadiaPhase) {
                        0 -> R.string.r36_arc_ph_download
                        1 -> R.string.r36_mips_phase_checksum
                        2 -> R.string.r36_mips_phase_format
                        else -> R.string.r36_arc_ph_copy
                    }
                    Progress(stringResource(label), vm.arcadiaDone, vm.arcadiaTotal, vm.arcadiaCurrent)
                    Muted(stringResource(R.string.r36_arc_keep_open))
                    return@Column
                }
                if (vm.readers.isEmpty()) Notice(stringResource(R.string.r36_plug_reader), Palette.Warn)
                vm.readers.forEach { r -> Card(onClick = { vm.selectReader(r) }, selected = vm.reader == r) { Text(r.name, color = Palette.Text) } }
                if (newCard) {
                    Notice(stringResource(R.string.r36_arc_erase_warn), Palette.Danger)
                    Card(onClick = { vm.arcadiaErase = !vm.arcadiaErase }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(vm.arcadiaErase, { vm.arcadiaErase = it }, colors = CheckboxDefaults.colors(checkedColor = Palette.Accent))
                            Text(stringResource(R.string.r36_arc_erase_ok), color = Palette.Text)
                        }
                    }
                } else {
                    Card(onClick = { vm.arcadiaOverwriteData = !vm.arcadiaOverwriteData }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(vm.arcadiaOverwriteData, { vm.arcadiaOverwriteData = it }, colors = CheckboxDefaults.colors(checkedColor = Palette.Accent))
                            Text(stringResource(R.string.r36_arc_overwrite_data), color = Palette.Text)
                        }
                    }
                }
                MainButton(stringResource(R.string.r36_arc_install), enabled = vm.reader != null && (!newCard || vm.arcadiaErase)) { vm.arcadiaInstall() }
                SecondButton(stringResource(R.string.r36_refresh), Modifier.fillMaxWidth()) { vm.refreshReaders() }
                SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.arcadiaBack() }
                Muted(stringResource(R.string.r36_arc_credit))
            }
            ArcadiaStep.DONE -> {
                Step(3, stringResource(R.string.r36_mips_done_title))
                if (vm.arcadiaMode == ArcadiaMode.NEW_CARD || vm.arcadiaMode == ArcadiaMode.IN_PLACE) Notice(stringResource(R.string.r36_arc_done), Palette.AccentLight)
                else vm.arcadiaResult.forEach { Notice(it, Palette.AccentLight) }
                vm.arcadiaError?.let { Notice(it, Palette.Danger) }
                if (vm.arcadiaMode == ArcadiaMode.LOGS && vm.arcadiaLogs != null) {
                    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let(vm::arcadiaSaveLogs) }
                    MainButton(stringResource(R.string.r36_arc_logs_save)) { save.launch("arcadia-logs.txt") }
                }
                SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.arcadiaBack() }
            }
        }
    }
}

/** The screen of one tool: pick the card, say what is needed, run. */
@Composable
private fun ArcadiaToolRun(vm: MainViewModel) {
    val mode = vm.arcadiaMode
    val title = when (mode) {
        ArcadiaMode.UPDATE -> R.string.r36_arc_update
        ArcadiaMode.RESTORE -> R.string.r36_arc_restore
        ArcadiaMode.LOGS -> R.string.r36_arc_logs
        ArcadiaMode.GAMES -> R.string.r36_arc_games
        ArcadiaMode.COVERS -> R.string.r36_arc_covers
        else -> R.string.r36_arc_check
    }
    Step(1, stringResource(title))
    vm.arcadiaError?.let { Notice(it, Palette.Danger) }
    if (vm.arcadiaBusy) {
        val label = when (vm.arcadiaPhase) { 0 -> R.string.r36_arc_ph_download; 1 -> R.string.r36_mips_phase_checksum; else -> R.string.r36_arc_ph_copy }
        Progress(stringResource(label), vm.arcadiaDone, vm.arcadiaTotal, vm.arcadiaCurrent)
        Muted(stringResource(R.string.r36_arc_keep_open))
        return
    }
    Muted(stringResource(when (mode) {
        ArcadiaMode.UPDATE -> R.string.r36_arc_update_hint
        ArcadiaMode.RESTORE -> R.string.r36_arc_restore_hint
        ArcadiaMode.LOGS -> R.string.r36_arc_logs_hint
        ArcadiaMode.GAMES -> R.string.r36_arc_games_hint
        ArcadiaMode.COVERS -> R.string.r36_arc_covers_hint
        else -> R.string.r36_arc_check_hint
    }))
    if (vm.readers.isEmpty()) Notice(stringResource(R.string.r36_plug_reader), Palette.Warn)
    vm.readers.forEach { r -> Card(onClick = { vm.selectReader(r) }, selected = vm.reader == r) { Text(r.name, color = Palette.Text) } }
    val ok = vm.reader != null
    when (mode) {
        ArcadiaMode.UPDATE -> MainButton(stringResource(R.string.r36_arc_update), enabled = ok) { vm.arcadiaUpdate() }
        ArcadiaMode.RESTORE -> {
            Card(onClick = { vm.arcadiaDeleteData = !vm.arcadiaDeleteData }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(vm.arcadiaDeleteData, { vm.arcadiaDeleteData = it }, colors = CheckboxDefaults.colors(checkedColor = Palette.Accent))
                    Text(stringResource(R.string.r36_arc_restore_delete), color = Palette.Text)
                }
            }
            MainButton(stringResource(R.string.r36_arc_restore), enabled = ok) { vm.arcadiaRestoreStock() }
        }
        ArcadiaMode.LOGS -> MainButton(stringResource(R.string.r36_arc_logs), enabled = ok) { vm.arcadiaReadLogs() }
        ArcadiaMode.GAMES -> {
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.arcadiaAddGames(it) }
            Muted(stringResource(R.string.r36_arc_games_system))
            Arcadia.GAME_SYSTEMS.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { sys ->
                        Card(onClick = { vm.arcadiaGameSystem = sys }, selected = vm.arcadiaGameSystem == sys, modifier = Modifier.weight(1f)) { Text(sys, color = Palette.Text) }
                    }
                }
            }
            MainButton(stringResource(R.string.r36_arc_games_pick), enabled = ok) { pick.launch(arrayOf("*/*")) }
        }
        ArcadiaMode.COVERS -> MainButton(stringResource(R.string.r36_arc_covers), enabled = ok) { vm.arcadiaCovers() }
        else -> MainButton(stringResource(R.string.r36_arc_check), enabled = ok) { vm.arcadiaCheck() }
    }
    SecondButton(stringResource(R.string.r36_refresh), Modifier.fillMaxWidth()) { vm.refreshReaders() }
    SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.arcadiaBack() }
}
