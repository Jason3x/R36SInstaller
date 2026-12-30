package com.jason3x.r36sinstaller.ui

import eu.depau.etchdroid.R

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jason3x.r36sinstaller.InstallStep
import com.jason3x.r36sinstaller.MainViewModel
import com.jason3x.r36sinstaller.Phase
import com.jason3x.r36sinstaller.Source
import com.jason3x.r36sinstaller.data.ConsoleFamily
import com.jason3x.r36sinstaller.data.OsTarget

fun osDescription(os: OsTarget) = when (os) {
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
fun InstallScreen(vm: MainViewModel) {
    if (vm.mipsOpen) { MipsScreen(vm); return }
    if (vm.arcadiaOpen) { ArcadiaScreen(vm); return }
    when (vm.step) {
        InstallStep.OS -> OsStep(vm)
        InstallStep.IMAGE -> ImageStep(vm)
        InstallStep.CARD -> CardStep(vm)
        InstallStep.WORKING -> WorkingStep(vm)
        InstallStep.DONE -> DoneStep(vm)
    }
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
private fun FamilyStep(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StepHeader(1, stringResource(R.string.r36_fam_title))
        Card(onClick = { vm.family = ConsoleFamily.RK3326 }) { Text(stringResource(R.string.r36_fam_rk), color = Palette.Text, fontWeight = FontWeight.SemiBold) }
        Card(onClick = { vm.family = ConsoleFamily.MIPS }) {
            Text("R36SX · SF3000 · GB350", color = Palette.Text, fontWeight = FontWeight.SemiBold)
            Muted(stringResource(R.string.r36_fam_mips))
        }
        Card(onClick = { vm.family = ConsoleFamily.ALL }) { Text(stringResource(R.string.r36_fam_all), color = Palette.Text, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun OsStep(vm: MainViewModel) {
    val fam = vm.family
    if (fam == null) { FamilyStep(vm); return }
    var sel by remember(fam) { mutableStateOf(fam.systems.firstOrNull { it == OsTarget.DARKOSEN } ?: fam.systems.first()) }
    var tree by remember(fam) { mutableStateOf(false) }
    var arc by remember(fam) { mutableStateOf(false) }
    val treeTint = Color(0xFF3FA34D)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepHeader(2, stringResource(R.string.r36_choose_system))
        if (arc) HeroCard("Project Arcadia", stringResource(R.string.r36_arc_intro), "mehuljain866/Project-Arcadia", stringResource(R.string.r36_selected), treeTint)
        else if (tree) HeroCard("TreeFrogUI", stringResource(R.string.r36_mips_intro), "tzubertowski/TreeFrogUI", stringResource(R.string.r36_selected), treeTint)
        else HeroCard(sel.displayName, stringResource(osDescription(sel)), sel.repo, stringResource(R.string.r36_selected), Color(sel.accent))
        Muted(stringResource(R.string.r36_change_system))
        val beta = stringResource(R.string.r36_beta)
        fam.systems.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { os ->
                    Box(Modifier.weight(1f)) {
                        IconTile(os.displayName, Color(os.accent), if (os.includePrereleases && os.betaLabel) beta else null, !tree && !arc && os == sel) { sel = os; tree = false; arc = false }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (fam.treeFrog) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { IconTile("TreeFrogUI", treeTint, null, tree) { tree = true; arc = false } }
            Box(Modifier.weight(1f)) { IconTile("Project Arcadia", treeTint, null, arc) { arc = true; tree = false } }
        }
        if (arc) Notice(stringResource(R.string.r36_arc_only), Palette.Warn)
        if (tree && fam == ConsoleFamily.ALL) Notice(stringResource(R.string.r36_mips_not_r36s), Palette.Warn)
        MainButton(stringResource(R.string.r36_continue_with, if (arc) "Project Arcadia" else if (tree) "TreeFrogUI" else sel.displayName)) { if (arc) vm.arcadiaOpen = true else if (tree) vm.mipsOpen = true else vm.pickOs(sel) }
        SecondButton(stringResource(R.string.r36_back), Modifier.fillMaxWidth()) { vm.family = null }
    }
}

@Composable
private fun ImageStep(vm: MainViewModel) {
    val os = vm.os ?: return
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::pickLocal) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepHeader(3, stringResource(R.string.r36_choose_image, os.displayName))
        if (os == OsTarget.ROCKNIX) Notice(stringResource(R.string.r36_rocknix_ab_hint), Palette.Warn)
        if (os.includePrereleases) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (os.betaLabel) R.string.r36_show_beta else R.string.r36_show_prereleases), color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                vm.prereleasesOn(os), { vm.togglePrereleases(it) }, enabled = !vm.loadingImages,
                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Palette.Warn),
            )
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
        val appCtx = androidx.compose.ui.platform.LocalContext.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.r36_verify_option), color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                com.jason3x.r36sinstaller.flash.FlashSession.verify,
                { com.jason3x.r36sinstaller.flash.FlashSession.setVerify(appCtx, it) },
                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Palette.Accent),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondButton(stringResource(R.string.r36_back)) { vm.back() }
            SecondButton(stringResource(R.string.r36_refresh)) { vm.loadImages() }
        }
        SecondButton(stringResource(R.string.r36_pick_local_image), Modifier.fillMaxWidth()) { picker.launch(arrayOf("*/*")) }
    }
}

@Composable
private fun CardStep(vm: MainViewModel) {
    val src = vm.source ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepHeader(4, stringResource(R.string.r36_choose_card))
        Card {
            Muted(stringResource(R.string.r36_image))
            Text(src.name, color = Palette.Text, fontWeight = FontWeight.SemiBold)
            if (src is Source.Release) Muted("${src.choice.release} · ${formatSize(src.choice.totalSize)}")
        }
        Notice(stringResource(R.string.r36_etchdroid_hint), Palette.AccentLight)
        Notice(stringResource(R.string.r36_erase_warning), Palette.Warn)
        vm.error?.let { msg ->
            if (vm.flashFailed) StatusIcon(R.drawable.ic_write_to_usb_failed_large, Palette.Danger, stringResource(R.string.r36_failed_title))
            Notice(msg, Palette.Danger)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondButton(stringResource(R.string.r36_back)) { vm.back() }
        }
        val prepared = com.jason3x.r36sinstaller.flash.FlashSession.ready
        if (prepared != null) {
            // Same as ZyperFlasher's "Flash" button: opens EtchDroid on the prepared image
            val activity = androidx.compose.ui.platform.LocalContext.current as android.app.Activity
            Notice(stringResource(R.string.r36_image_ready, prepared.imageName, formatSize(prepared.size)), Palette.AccentLight)
            MainButton(stringResource(R.string.r36_write_with_etchdroid)) { vm.openWriter(activity) }
            SecondButton(stringResource(R.string.r36_prepare_again), Modifier.fillMaxWidth()) { vm.start() }
        } else {
            MainButton(stringResource(if (src is Source.Release) R.string.r36_download_and_write else R.string.r36_write)) { vm.start() }
        }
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
        StepHeader(5, stringResource(label))
        WriteAnimation(Modifier.align(Alignment.CenterHorizontally))
        Muted(stringResource(R.string.r36_prepare_hint))
        Card {
            val frac = if (vm.total > 0) (vm.done.toFloat() / vm.total).coerceIn(0f, 1f) else null
            if (frac != null) LinearProgressIndicator({ frac }, Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)), color = Palette.Accent, trackColor = Palette.Background)
            else LinearProgressIndicator(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)), color = Palette.Accent, trackColor = Palette.Background)
            Spacer(Modifier.height(10.dp))
            Text(
                if (frac != null) "${(frac * 100).toInt()} %  ·  ${formatSize(vm.done)} / ${formatSize(vm.total)}" else formatSize(vm.done),
                color = Palette.Text, fontWeight = FontWeight.SemiBold,
            )
            Muted(vm.source?.name ?: com.jason3x.r36sinstaller.flash.FlashSession.imageName)
        }
        SecondButton(stringResource(R.string.r36_cancel), Modifier.fillMaxWidth()) { vm.cancel() }
    }
}

/** The card-writing animation from EtchDroid / ZyperFlasher: seven frames, 200 ms each. */
@Composable
private fun WriteAnimation(modifier: Modifier = Modifier) {
    val frames = listOf(
        R.drawable.ic_write_to_usb, R.drawable.ic_write_to_usb_f1, R.drawable.ic_write_to_usb_f2, R.drawable.ic_write_to_usb_f3,
        R.drawable.ic_write_to_usb_f4, R.drawable.ic_write_to_usb_f5, R.drawable.ic_write_to_usb_f6,
    )
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(200); i = (i + 1) % frames.size } }
    Image(painterResource(frames[i]), null, modifier.size(120.dp), colorFilter = ColorFilter.tint(Palette.Accent))
}

@Composable
private fun StatusIcon(res: Int, color: Color, title: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(painterResource(res), null, Modifier.size(110.dp), colorFilter = ColorFilter.tint(color))
        Text(title, color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}


@Composable
private fun DoneStep(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepHeader(6, stringResource(R.string.r36_done_title))
        StatusIcon(R.drawable.ic_written_to_usb, Palette.Accent, stringResource(R.string.r36_done_title))
        if (vm.os == OsTarget.ROCKNIX) {
            // ROCKNIX picks its device tree by itself: nothing to do, the panel is only for some screens
            Notice(stringResource(R.string.r36_done_text_rocknix, vm.os?.displayName ?: ""), Palette.AccentLight)
            SecondButton(stringResource(R.string.r36_pick_panel_optional), Modifier.fillMaxWidth()) { vm.configureDtbNow() }
        } else {
            Notice(stringResource(R.string.r36_done_text, vm.os?.displayName ?: ""), Palette.AccentLight)
            MainButton(stringResource(R.string.r36_configure_dtb_now)) { vm.configureDtbNow() }
        }
        Muted(stringResource(R.string.r36_cache_cleaned))
        SecondButton(stringResource(R.string.r36_install_another), Modifier.fillMaxWidth()) { vm.back() }
    }
}
