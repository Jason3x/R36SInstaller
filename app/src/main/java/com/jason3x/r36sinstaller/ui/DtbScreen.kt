package com.jason3x.r36sinstaller.ui

import eu.depau.etchdroid.R

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jason3x.r36sinstaller.MainViewModel
import com.jason3x.r36sinstaller.data.OsTarget
import com.jason3x.r36sinstaller.dtb.CloneConsole
import com.jason3x.r36sinstaller.dtb.CloneFlow
import com.jason3x.r36sinstaller.dtb.DarkosenFlow
import com.jason3x.r36sinstaller.dtb.ZenithFlow
import com.jason3x.r36sinstaller.dtb.MuosModel
import com.jason3x.r36sinstaller.dtb.Overclock
import com.jason3x.r36sinstaller.dtb.ZyperFlow

@Composable
fun DtbScreen(vm: MainViewModel) {
    vm.dtbConfirm?.let { ConfirmDtbDialog(it, vm::confirmDtb, vm::dismissDtb) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(stringResource(R.string.r36_dtb_title))
        Muted(stringResource(R.string.r36_dtb_intro))
        if (!vm.cardOpen) {
            if (vm.readers.isEmpty()) Notice(stringResource(R.string.r36_plug_reader), Palette.Warn)
            vm.readers.forEach { r ->
                Card(onClick = { vm.selectReader(r) }, selected = vm.reader == r) { Text(r.name, color = Palette.Text) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondButton(stringResource(R.string.r36_refresh)) { vm.refreshReaders() }
            }
            MainButton(stringResource(R.string.r36_open_card), enabled = vm.reader != null && !vm.dtbBusy) { vm.openCard() }
        } else {
            Card {
                Muted(stringResource(R.string.r36_system_on_card))
                Spacer(Modifier.size(6.dp))
                Chips(OsTarget.entries.map { it.id }, vm.cardOs?.id, { vm.chooseCardOs(OsTarget.byId(it)) }) { OsTarget.byId(it)!!.displayName }
                if (vm.cardOs == null) { Spacer(Modifier.size(6.dp)); Notice(stringResource(R.string.r36_os_not_detected), Palette.Warn) }
            }
            when (vm.cardOs) {
                OsTarget.ARKOS4CLONE, OsTarget.DARKOS4CLONE -> ClonePanel(vm)
                OsTarget.DARKOSEN -> DarkosenPanel(vm)
                OsTarget.ZYPEROS -> ZyperPanel(vm)
                OsTarget.ZENITH -> ZenithPanel(vm)
                OsTarget.PAPERPLANE -> Notice(stringResource(R.string.r36_paperplane_no_dtb), Palette.AccentLight)
                OsTarget.X7GAME -> Notice(stringResource(R.string.r36_x7game_no_dtb), Palette.AccentLight)
                OsTarget.MUOS -> MuosPanel(vm)
                OsTarget.ROCKNIX -> RocknixPanel(vm)
                OsTarget.ANDR36OID -> AndrPanel(vm)
                null -> Unit
            }
            SecondButton(stringResource(R.string.r36_close_card), Modifier.fillMaxWidth()) { vm.closeCard() }
        }
        if (vm.dtbBusy) Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), color = Palette.AccentLight, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp)); Muted(stringResource(R.string.r36_working))
        }
        vm.dtbMessage?.let { Notice(it, Palette.AccentLight) }
        vm.dtbError?.let { err ->
            Notice(err, Palette.Danger)
            // a write cut short leaves files or folders the FAT no longer knows: the app can remove them
            if (Regex("is free|is damaged").containsMatchIn(err))
                SecondButton(stringResource(R.string.r36_repair_card), Modifier.fillMaxWidth()) { if (!vm.dtbBusy) vm.repairCard() }
        }
        if (vm.dtbLog.isNotEmpty()) Card {
            vm.dtbLog.takeLast(14).forEach { Text("• $it", color = Palette.Muted, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun ClonePanel(vm: MainViewModel) {
    var console by remember { mutableStateOf<CloneConsole?>(null) }
    var display by remember { mutableStateOf<String?>(null) }
    var kernel by remember { mutableStateOf(CloneFlow.K44) }
    var battery by remember { mutableStateOf(CloneFlow.BATTERY_ORIGINAL) }
    var ocOn by remember { mutableStateOf(false) }
    var oc by remember { mutableStateOf(CloneFlow.defaultOc(CloneFlow.CHIP_RK3326)) }
    var query by remember { mutableStateOf("") }

    // Every name a console is sold under, as one tile each, A to Z
    val tiles = vm.cloneConsoles.flatMap { c -> c.brands.map { it.second }.ifEmpty { listOf(c.realName) }.map { it to c } }
        .distinctBy { it.first.lowercase() }.sortedBy { it.first.lowercase() }

    val picked = console
    if (picked != null && display != null) {
        PickedCard(stringResource(R.string.r36_console), display!!) { console = null; display = null }
    } else Card {
        Text(stringResource(R.string.r36_console), fontWeight = FontWeight.Bold, color = Palette.Text)
        Spacer(Modifier.size(8.dp))
        SearchField(query) { query = it }
        Spacer(Modifier.size(10.dp))
        val shown = tiles.filter { (name, c) -> query.isBlank() || name.contains(query.trim(), true) || c.realName.contains(query.trim(), true) }
        if (shown.isEmpty()) Muted(stringResource(R.string.r36_no_match))
        Grid(shown) { (name, c) ->
            Tile(name, if (c.chip == CloneFlow.CHIP_RK3326S) "PX30S" else null) {
                console = c; display = name
                oc = CloneFlow.defaultOc(c.chip)
            }
        }
    }
    val c = console ?: return
    if (vm.cloneKernels.size > 1 || vm.cloneBatteries.size > 1) Card {
        if (vm.cloneKernels.size > 1) {
            Text(stringResource(R.string.r36_kernel), fontWeight = FontWeight.Bold, color = Palette.Text)
            Spacer(Modifier.size(8.dp))
            Chips(vm.cloneKernels.toList(), kernel, { kernel = it; oc = CloneFlow.defaultOc(c.chip) })
        }
        if (kernel == CloneFlow.K44 && vm.cloneBatteries.size > 1) {
            if (vm.cloneKernels.size > 1) Spacer(Modifier.size(12.dp))
            Text(stringResource(R.string.r36_battery_driver), fontWeight = FontWeight.Bold, color = Palette.Text)
            Spacer(Modifier.size(8.dp))
            Chips(vm.cloneBatteries.toList(), battery, { battery = it }) {
                if (it == CloneFlow.BATTERY_ORIGINAL) "Original" else "ArkOS4Clone fix"
            }
        }
    }
    if (c.known) Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.r36_overclock), Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Palette.Text)
            Switch(ocOn, { ocOn = it }, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Accent))
        }
        if (ocOn) {
            Notice(stringResource(R.string.r36_oc_warning), Palette.Warn)
            FreqRow("CPU max", CloneFlow.cpuOptions(c.chip), oc.cpuMax) { oc = oc.copy(cpuMax = it, cpuBoot = minOf(oc.cpuBoot, it)) }
            FreqRow("CPU boot", CloneFlow.cpuOptions(c.chip).filter { it <= oc.cpuMax }, oc.cpuBoot) { oc = oc.copy(cpuBoot = it) }
            FreqRow("GPU", CloneFlow.gpuOptions(c.chip, kernel), oc.gpu) { oc = oc.copy(gpu = it) }
            FreqRow("DDR", CloneFlow.ddrOptions(c.chip, kernel), oc.ddr) { oc = oc.copy(ddr = it) }
            if (c.chip != CloneFlow.CHIP_RK3326S) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.r36_oc_voltage), Modifier.weight(1f), color = Palette.Danger)
                Switch(oc.voltage, { oc = oc.copy(voltage = it) }, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Danger))
            }
        }
    }
    MainButton(stringResource(R.string.r36_apply_to_card), enabled = !vm.dtbBusy) {
        vm.applyClone(c, display ?: c.realName, kernel, battery, if (ocOn && c.known) oc else null)
    }
}

@Composable
private fun FreqRow(label: String, options: List<Int>, value: Int, onPick: (Int) -> Unit) {
    Spacer(Modifier.size(10.dp))
    Muted(label)
    Spacer(Modifier.size(4.dp))
    Chips(options.map { it.toString() }, value.toString(), { onPick(it.toInt()) }) { "$it MHz" }
}

@Composable
private fun DarkosenPanel(vm: MainViewModel) {
    val variants = DarkosenFlow.variants(vm.darkosenModels)
    var variant by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<com.jason3x.r36sinstaller.dtb.DarkosenModel?>(null) }
    var query by remember { mutableStateOf("") }
    val label: (String) -> String = {
        when (it) { "r36s" -> "R36S"; "clone" -> "Clone"; "soysauce" -> "Soy Sauce"; else -> it.replaceFirstChar { c -> c.uppercase() } }
    }
    if (vm.darkosenModels.isEmpty()) Notice(stringResource(R.string.r36_no_match), Palette.Warn)

    // 1. The kind of console: R36S, clone or Soy Sauce
    val v = variant
    if (v != null) PickedCard(stringResource(R.string.r36_variant), label(v)) { variant = null; pick = null; query = "" }
    else if (variants.isNotEmpty()) Card {
        Text(stringResource(R.string.r36_variant), fontWeight = FontWeight.Bold, color = Palette.Text)
        Spacer(Modifier.size(10.dp))
        Grid(variants) { it ->
            Tile(label(it), "${vm.darkosenModels.count { m -> m.variant == it }} DTB") { variant = it; pick = null }
        }
    }

    // 2. The board of that kind
    val model = pick
    if (v != null) {
        if (model != null) PickedCard("DTB", model.name) { pick = null }
        else Card {
            Text("DTB", fontWeight = FontWeight.Bold, color = Palette.Text)
            Spacer(Modifier.size(4.dp))
            Muted(stringResource(R.string.r36_board_hint))
            Spacer(Modifier.size(8.dp))
            val list = vm.darkosenModels.filter { it.variant == v }
            if (list.size > 8) {
                SearchField(query) { query = it }
                Spacer(Modifier.size(10.dp))
            }
            val shown = list.filter { query.isBlank() || it.name.contains(query.trim(), true) }
            if (shown.isEmpty()) Muted(stringResource(R.string.r36_no_match))
            Grid(shown) { m -> Tile(m.name, null) { pick = m } }
        }
    }
    MainButton(stringResource(R.string.r36_apply_to_card), enabled = model != null && !vm.dtbBusy) { model?.let(vm::applyDarkosen) }
}

@Composable
private fun ZenithPanel(vm: MainViewModel) {
    val models = vm.zenithModels
    var family by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<com.jason3x.r36sinstaller.dtb.ZenithModel?>(null) }
    var query by remember { mutableStateOf("") }
    val cardLabel = stringResource(R.string.r36_zenith_on_card)
    // brand name -> its consoles, in the order of Zenith's list; the .dtb files it does not name come last
    val families = models.groupBy { it.family }.entries.toList().let { l -> l.filter { it.key != ZenithFlow.FAMILY_CARD } + l.filter { it.key == ZenithFlow.FAMILY_CARD } }
    val familyName: (String) -> String = { f -> if (f == ZenithFlow.FAMILY_CARD) cardLabel else models.firstOrNull { it.family == f }?.familyName ?: f }

    Card {
        Text(stringResource(R.string.r36_zenith_title), fontWeight = FontWeight.Bold, color = Palette.Text)
        Muted(stringResource(R.string.r36_zenith_hint))
        vm.zenithCurrent?.let { cur ->
            Spacer(Modifier.size(6.dp))
            val names = models.filter { it.dtb.equals(cur, true) && it.family != ZenithFlow.FAMILY_CARD }.map { it.name }.distinct().take(3)
            Muted(stringResource(R.string.r36_zenith_current, cur) + if (names.isEmpty()) "" else " · " + names.joinToString(" / "))
        }
    }
    if (models.isEmpty()) { Notice(stringResource(R.string.r36_zenith_none), Palette.Warn); return }

    // 1. The brand
    val f = family
    if (f != null) PickedCard(stringResource(R.string.r36_zenith_brand), familyName(f)) { family = null; pick = null; query = "" }
    else Card {
        Text(stringResource(R.string.r36_zenith_brand), fontWeight = FontWeight.Bold, color = Palette.Text)
        Spacer(Modifier.size(10.dp))
        Grid(families) { (id, list) -> Tile(familyName(id), "${list.size} DTB") { family = id; pick = null } }
    }

    // 2. The console of that brand
    val model = pick
    if (f != null) {
        if (model != null) PickedCard("DTB", model.name) { pick = null }
        else Card {
            Text("DTB", fontWeight = FontWeight.Bold, color = Palette.Text)
            Spacer(Modifier.size(4.dp))
            Muted(stringResource(R.string.r36_board_hint))
            Spacer(Modifier.size(8.dp))
            val list = models.filter { it.family == f }
            if (list.size > 8) {
                SearchField(query) { query = it }
                Spacer(Modifier.size(10.dp))
            }
            val shown = list.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.dtb.contains(query.trim(), true) }
            if (shown.isEmpty()) Muted(stringResource(R.string.r36_no_match))
            Grid(shown) { m -> Tile(m.name, if (m.dtb.equals(vm.zenithCurrent, true)) stringResource(R.string.r36_zenith_in_use) else null, selected = m.dtb.equals(vm.zenithCurrent, true)) { pick = m } }
        }
    }
    MainButton(stringResource(R.string.r36_apply_to_card), enabled = model != null && !vm.dtbBusy) { model?.let(vm::applyZenith) }
}

@Composable
private fun MuosPanel(vm: MainViewModel) {
    val models = vm.muosModels
    var pick by remember { mutableStateOf<MuosModel?>(null) }
    var query by remember { mutableStateOf("") }
    Card {
        Text(stringResource(R.string.r36_muos_title), fontWeight = FontWeight.Bold, color = Palette.Text)
        Muted(stringResource(R.string.r36_muos_hint))
        Spacer(Modifier.size(6.dp))
        val cur = vm.muosCurrent
        Muted(if (cur == null) stringResource(R.string.r36_muos_default) else stringResource(R.string.r36_muos_current, models.firstOrNull { it.id == cur }?.name ?: cur))
    }
    if (models.isEmpty()) { Notice(stringResource(R.string.r36_muos_none), Palette.Warn); return }
    val model = pick
    if (model != null) PickedCard("DTB", model.name) { pick = null }
    else Card {
        Text("DTB", fontWeight = FontWeight.Bold, color = Palette.Text)
        Spacer(Modifier.size(4.dp))
        Muted(stringResource(R.string.r36_board_hint))
        Spacer(Modifier.size(8.dp))
        if (models.size > 8) {
            SearchField(query) { query = it }
            Spacer(Modifier.size(10.dp))
        }
        val shown = models.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.id.contains(query.trim(), true) }
        if (shown.isEmpty()) Muted(stringResource(R.string.r36_no_match))
        Grid(shown) { m -> Tile(m.name, if (m.id == vm.muosCurrent) stringResource(R.string.r36_muos_in_use) else null, selected = m.id == vm.muosCurrent) { pick = m } }
    }
    MainButton(stringResource(R.string.r36_apply_to_card), enabled = model != null && !vm.dtbBusy) { model?.let(vm::applyMuos) }
}

@Composable
private fun AndrPanel(vm: MainViewModel) {
    val all = vm.andrProfiles
    val consoles = all.flatMap { listOf(it.console) + it.also }.distinct()
    var console by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<com.jason3x.r36sinstaller.dtb.AndrProfile?>(null) }
    var query by remember { mutableStateOf("") }
    if (all.isEmpty()) Notice(stringResource(R.string.r36_andr_no_profiles), Palette.Warn)
    vm.andrCurrent?.let { Card { Muted(stringResource(R.string.r36_andr_current, it)) } }

    val c = console
    if (c != null) PickedCard(stringResource(R.string.r36_console), c) { console = null; pick = null; query = "" }
    else if (consoles.isNotEmpty()) Card {
        Text(stringResource(R.string.r36_console), fontWeight = FontWeight.Bold, color = Palette.Text)
        Spacer(Modifier.size(10.dp))
        Grid(consoles) { n -> Tile(n, null) { console = n; pick = null } }
    }
    val p = pick
    if (c != null) {
        if (p != null) PickedCard(stringResource(R.string.r36_andr_profile), p.name) { pick = null }
        else Card {
            Text(stringResource(R.string.r36_andr_profile), fontWeight = FontWeight.Bold, color = Palette.Text)
            Spacer(Modifier.size(8.dp))
            val list = all.filter { it.console == c || c in it.also }
            if (list.size > 8) { SearchField(query) { query = it }; Spacer(Modifier.size(10.dp)) }
            val shown = list.filter { query.isBlank() || it.name.contains(query.trim(), true) }
            if (shown.isEmpty()) Muted(stringResource(R.string.r36_no_match))
            Grid(shown) { m -> Tile(m.name, if (m.experimental) stringResource(R.string.r36_andr_experimental) else null) { pick = m } }
        }
    }
    if (p?.experimental == true) Notice(stringResource(R.string.r36_andr_experimental_warn), Palette.Warn)
    MainButton(stringResource(R.string.r36_apply_to_card), enabled = p != null && !vm.dtbBusy) { p?.let(vm::applyAndr) }

    // Hotfixes: small fixes for the exact build on the card, installed by the console at its next start
    Card {
        Text(stringResource(R.string.r36_andr_hotfixes), fontWeight = FontWeight.Bold, color = Palette.Text)
        Muted(stringResource(R.string.r36_andr_hotfixes_hint))
        Spacer(Modifier.size(8.dp))
        val offer = vm.andrHotfixes
        offer?.hotfixes?.forEach { h ->
            val on = h.file in vm.andrHotfixPicked
            Card(onClick = { if (on) vm.andrHotfixPicked.remove(h.file) else vm.andrHotfixPicked.add(h.file) }, selected = on) {
                Text(h.title, color = Palette.Text, fontWeight = FontWeight.SemiBold)
                if (h.description.isNotBlank()) Muted(h.description)
                if (!h.bugfix) Muted(stringResource(R.string.r36_andr_optional))
            }
            Spacer(Modifier.size(6.dp))
        }
        if (offer != null && offer.hotfixes.isNotEmpty())
            MainButton(stringResource(R.string.r36_andr_install_hotfixes), enabled = vm.andrHotfixPicked.isNotEmpty() && !vm.dtbBusy) { vm.applyAndrHotfixes() }
        else SecondButton(stringResource(R.string.r36_andr_check), Modifier.fillMaxWidth()) { if (!vm.dtbBusy) vm.checkAndrHotfixes() }
    }

    // Kernel updates
    Card {
        Text(stringResource(R.string.r36_andr_kernel), fontWeight = FontWeight.Bold, color = Palette.Text)
        Muted(stringResource(R.string.r36_andr_kernel_hint))
        Spacer(Modifier.size(8.dp))
        val k = vm.andrKernel
        if (k != null) {
            Text("${k.title} (${k.version})", color = Palette.Text, fontWeight = FontWeight.SemiBold)
            if (k.description.isNotBlank()) Muted(k.description)
            Spacer(Modifier.size(8.dp))
            MainButton(stringResource(R.string.r36_andr_install_kernel), enabled = !vm.dtbBusy) { vm.applyAndrKernel() }
        } else SecondButton(stringResource(R.string.r36_andr_check), Modifier.fillMaxWidth()) { if (!vm.dtbBusy) vm.checkAndrKernel() }
    }
}

@Composable
private fun ZyperPanel(vm: MainViewModel) {
    var pick by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    vm.zyperConsole?.takeIf { it != "R36S" }?.let { Notice(stringResource(R.string.r36_zyper_other_console, it), Palette.Danger) }
    Card {
        Muted(stringResource(R.string.r36_current_panel, vm.zyperCurrent ?: stringResource(R.string.r36_panel_default)))
    }
    val clones = com.jason3x.r36sinstaller.dtb.ZyperFlow.cloneBoards(vm.zyperCloneIds, vm.zyperBoards)
    val all = vm.zyperBoards.filter { it.clone == null } + clones + vm.zyperPanels
    val sections = (vm.zyperBoards.filter { it.clone == null } + clones).groupBy(com.jason3x.r36sinstaller.dtb.ZyperFlow::sectionOf)
    fun sec(x: com.jason3x.r36sinstaller.dtb.ZyperFlow.Section) = sections[x].orEmpty()
    val groups = listOf(
        R.string.r36_boards_original to sec(com.jason3x.r36sinstaller.dtb.ZyperFlow.Section.ORIGINAL),
        R.string.r36_boards_plus to sec(com.jason3x.r36sinstaller.dtb.ZyperFlow.Section.PLUS),
        R.string.r36_boards_brands to sec(com.jason3x.r36sinstaller.dtb.ZyperFlow.Section.BRANDS),
        R.string.r36_boards_clone_r36s to sec(com.jason3x.r36sinstaller.dtb.ZyperFlow.Section.CLONE),
        R.string.r36_boards_clone_other to sec(com.jason3x.r36sinstaller.dtb.ZyperFlow.Section.CLONE_OTHER),
        R.string.r36_boards_panel to vm.zyperPanels,
    )
    val chosen = all.firstOrNull { it.id == pick }

    // Every console at once, by kind: original, Plus/R36H, other brands, clones, or by panel
    val visible = groups.filter { it.second.isNotEmpty() }
    Card {
        Text("DTB", fontWeight = FontWeight.Bold, color = Palette.Text)
        Spacer(Modifier.size(4.dp))
        Muted(stringResource(R.string.r36_board_hint))
        if (chosen != null) {
            Spacer(Modifier.size(8.dp))
            Text(chosen.name + (chosen.panel?.let { " · panel $it" } ?: ""), color = Palette.AccentLight, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.size(10.dp))
        if (visible.sumOf { it.second.size } > 12) { SearchField(query) { query = it }; Spacer(Modifier.size(10.dp)) }
        var any = false
        visible.forEach { (title, list) ->
            val shown = list.filter { query.isBlank() || it.name.contains(query.trim(), true) }
            if (shown.isEmpty()) return@forEach
            any = true
            Text(stringResource(title), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.size(6.dp))
            Grid(shown) { b -> Tile(b.name, b.clone?.let { "clone $it" } ?: b.panel?.let { "panel $it" }, selected = b.id == pick) { pick = b.id } }
            Spacer(Modifier.size(14.dp))
        }
        if (!any) Muted(stringResource(R.string.r36_no_match))
    }
    val board = all.firstOrNull { it.id == pick }
    MainButton(stringResource(R.string.r36_apply_to_card), enabled = board != null && !vm.dtbBusy) { board?.let(vm::applyZyper) }
}

@Composable
private fun RocknixPanel(vm: MainViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::installRocknixOverlay) }
    // The screens are fetched as soon as the page opens (a button stays for a retry)
    androidx.compose.runtime.LaunchedEffect(Unit) { if (vm.rocknixPanels.isNullOrEmpty()) vm.loadRocknixPanels() }
    // ROCKNIX finds the console itself: only the screen is chosen
    Card {
        Text(stringResource(R.string.r36_rocknix_panel_title), fontWeight = FontWeight.Bold, color = Palette.Text)
        Muted(stringResource(R.string.r36_rocknix_panel_hint))
        Spacer(Modifier.size(8.dp))
        val panels = vm.rocknixPanels
        if (panels.isNullOrEmpty()) {
            MainButton(
                stringResource(if (vm.rocknixPanelsLoading) R.string.r36_rocknix_panels_loading else R.string.r36_rocknix_panels_get),
                enabled = !vm.rocknixPanelsLoading && !vm.dtbBusy,
            ) { vm.loadRocknixPanels() }
        } else {
            Muted(stringResource(R.string.r36_rocknix_panels_hint))
            Spacer(Modifier.size(8.dp))
            listOf(R.string.r36_boards_original to 0, R.string.r36_boards_clone_r36s to 1, R.string.r36_boards_brands to 2).forEach { (title, kind) ->
                val list = panels.filter { it.kind == kind }
                if (list.isEmpty()) return@forEach
                Text(stringResource(title), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(6.dp))
                Grid(list) { p ->
                    Tile(p.label.replace("r36s-panel", "R36S panel ").replace("r36s_clone", "R36S clone").replace("r36xx", "R36XX"), "${p.size} B") { if (!vm.dtbBusy) vm.installRocknixPanel(p) }
                }
                Spacer(Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.size(8.dp))
        SecondButton(stringResource(R.string.r36_pick_dtbo), Modifier.fillMaxWidth()) { picker.launch(arrayOf("*/*")) }
    }
}

/** The search box above a grid of more than 8 tiles. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    androidx.compose.material3.OutlinedTextField(
        query, onChange, Modifier.fillMaxWidth(), singleLine = true,
        placeholder = { Text(stringResource(R.string.r36_search_console), color = Palette.Muted) },
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedTextColor = Palette.Text, unfocusedTextColor = Palette.Text,
            focusedBorderColor = Palette.AccentLight, unfocusedBorderColor = Palette.SurfaceHigh, cursorColor = Palette.AccentLight),
    )
}

/** Last check before the boot partition is changed. */
@Composable
private fun ConfirmDtbDialog(c: MainViewModel.DtbConfirm, onOk: () -> Unit, onCancel: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Palette.Surface,
        title = { Text(stringResource(R.string.r36_confirm_title), color = Palette.Text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                c.lines.forEach { (label, value) ->
                    Row {
                        Text(label, Modifier.weight(0.4f), color = Palette.Muted)
                        Text(value, Modifier.weight(0.6f), color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.size(4.dp))
                Text(c.note ?: stringResource(R.string.r36_confirm_note), color = Palette.Muted, fontSize = 13.sp)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onOk) { Text(stringResource(R.string.r36_confirm_ok), color = Palette.Accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onCancel) { Text(stringResource(R.string.r36_cancel), color = Palette.Muted) }
        },
    )
}

/** A choice made, folded to one line so the next steps stay in view. */
@Composable
private fun PickedCard(title: String, value: String, onChange: () -> Unit) {
    Card(selected = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Muted(title)
                Text(value, color = Palette.Text, fontWeight = FontWeight.Bold)
            }
            androidx.compose.material3.TextButton(onChange) {
                Text(stringResource(R.string.r36_change), color = Palette.AccentLight, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Two columns of equal tiles. */
@Composable
private fun <T> Grid(items: List<T>, tile: @Composable (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { Box(Modifier.weight(1f)) { tile(it) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(name: String, note: String?, selected: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(if (selected) androidx.compose.ui.graphics.Color(0xFF1F1C14) else androidx.compose.ui.graphics.Color(0xFF181B20))
            .border(1.5.dp, if (selected) Palette.Accent else androidx.compose.ui.graphics.Color(0xFF2C3139), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(name, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        note?.let { Text(it, color = Palette.Muted, fontSize = 11.sp) }
    }
}
