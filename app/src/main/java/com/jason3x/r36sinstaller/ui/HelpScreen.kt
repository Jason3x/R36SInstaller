package com.jason3x.r36sinstaller.ui

import eu.depau.etchdroid.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jason3x.r36sinstaller.MainViewModel
import com.jason3x.r36sinstaller.data.OsTarget

/** What goes wrong on every system, as title to steps (one step per line). */
@Composable
private fun generalProblems(): List<Pair<String, String>> = listOf(
        stringResource(R.string.r36_help_g_black_t) to stringResource(R.string.r36_help_g_black_b),
        stringResource(R.string.r36_help_g_nostart_t) to stringResource(R.string.r36_help_g_nostart_b),
        stringResource(R.string.r36_help_g_write_t) to stringResource(R.string.r36_help_g_write_b),
        stringResource(R.string.r36_help_g_reader_t) to stringResource(R.string.r36_help_g_reader_b),
        stringResource(R.string.r36_help_g_first_t) to stringResource(R.string.r36_help_g_first_b),
        stringResource(R.string.r36_help_g_undo_t) to stringResource(R.string.r36_help_g_undo_b),
        stringResource(R.string.r36_help_g_report_t) to stringResource(R.string.r36_help_g_report_b),
)

/** What goes wrong with the TreeFrogUI tab (MIPS consoles). */
@Composable
private fun treeFrogProblems(): List<Pair<String, String>> = listOf(
    stringResource(R.string.r36_help_tf_scope_t) to stringResource(R.string.r36_help_tf_scope_b),
    stringResource(R.string.r36_help_tf_list_t) to stringResource(R.string.r36_help_tf_list_b),
    stringResource(R.string.r36_help_tf_boot_t) to stringResource(R.string.r36_help_tf_boot_b),
    stringResource(R.string.r36_help_tf_stock_t) to stringResource(R.string.r36_help_tf_stock_b),
    stringResource(R.string.r36_help_tf_reader_t) to stringResource(R.string.r36_help_tf_reader_b),
    stringResource(R.string.r36_help_tf_usb_t) to stringResource(R.string.r36_help_tf_usb_b),
    stringResource(R.string.r36_help_tf_big_t) to stringResource(R.string.r36_help_tf_big_b),
    stringResource(R.string.r36_help_tf_games_t) to stringResource(R.string.r36_help_tf_games_b),
)

/** What goes wrong with Project Arcadia (HiChip E3100 clone). */
@Composable
private fun arcadiaProblems(): List<Pair<String, String>> = listOf(
    stringResource(R.string.r36_help_ar_scope_t) to stringResource(R.string.r36_help_ar_scope_b),
    stringResource(R.string.r36_help_ar_boot_t) to stringResource(R.string.r36_help_ar_boot_b),
    stringResource(R.string.r36_help_ar_space_t) to stringResource(R.string.r36_help_ar_space_b),
    stringResource(R.string.r36_help_ar_usb_t) to stringResource(R.string.r36_help_ar_usb_b),
    stringResource(R.string.r36_help_ar_games_t) to stringResource(R.string.r36_help_ar_games_b),
    stringResource(R.string.r36_help_ar_stock_t) to stringResource(R.string.r36_help_ar_stock_b),
)

private const val TREEFROG = "treefrog"
private const val ARCADIA = "arcadia"

/** What goes wrong on [os] in particular. */
@Composable
private fun problemsFor(os: OsTarget): List<Pair<String, String>> = when (os) {
    OsTarget.ARKOS4CLONE, OsTarget.DARKOS4CLONE -> listOf(
        stringResource(R.string.r36_help_c_cursor_t) to stringResource(R.string.r36_help_c_cursor_b),
        stringResource(R.string.r36_help_c_black_t) to stringResource(R.string.r36_help_c_black_b),
        stringResource(R.string.r36_help_c_missing_t) to stringResource(R.string.r36_help_c_missing_b),
        stringResource(R.string.r36_help_c_freeze_t) to stringResource(R.string.r36_help_c_freeze_b),
        stringResource(R.string.r36_help_c_battery_t) to stringResource(R.string.r36_help_c_battery_b),
        stringResource(R.string.r36_help_c_detect_t) to stringResource(R.string.r36_help_c_detect_b),
    )
    OsTarget.DARKOSEN -> listOf(
        stringResource(R.string.r36_help_d_black_t) to stringResource(R.string.r36_help_d_black_b),
        stringResource(R.string.r36_help_d_list_t) to stringResource(R.string.r36_help_d_list_b),
    )
    OsTarget.ROCKNIX -> listOf(
        stringResource(R.string.r36_help_rx_image_t) to stringResource(R.string.r36_help_rx_image_b),
        stringResource(R.string.r36_help_rx_screen_t) to stringResource(R.string.r36_help_rx_screen_b),
        stringResource(R.string.r36_help_rx_auto_t) to stringResource(R.string.r36_help_rx_auto_b),
        stringResource(R.string.r36_help_rx_back_t) to stringResource(R.string.r36_help_rx_back_b),
    )
    OsTarget.ZYPEROS -> listOf(
        stringResource(R.string.r36_help_zy_black_t) to stringResource(R.string.r36_help_zy_black_b),
        stringResource(R.string.r36_help_zy_console_t) to stringResource(R.string.r36_help_zy_console_b),
        stringResource(R.string.r36_help_zy_pre_t) to stringResource(R.string.r36_help_zy_pre_b),
    )
    OsTarget.ZENITH -> listOf(
        stringResource(R.string.r36_help_zn_boot_t) to stringResource(R.string.r36_help_zn_boot_b),
        stringResource(R.string.r36_help_zn_black_t) to stringResource(R.string.r36_help_zn_black_b),
        stringResource(R.string.r36_help_zn_none_t) to stringResource(R.string.r36_help_zn_none_b),
        stringResource(R.string.r36_help_zn_beta_t) to stringResource(R.string.r36_help_zn_beta_b),
    )
    OsTarget.PAPERPLANE -> listOf(
        stringResource(R.string.r36_help_pp_image_t) to stringResource(R.string.r36_help_pp_image_b),
        stringResource(R.string.r36_help_pp_vol_t) to stringResource(R.string.r36_help_pp_vol_b),
        stringResource(R.string.r36_help_pp_beta_t) to stringResource(R.string.r36_help_pp_beta_b),
    )
    OsTarget.X7GAME -> listOf(
        stringResource(R.string.r36_help_x7_chip_t) to stringResource(R.string.r36_help_x7_chip_b),
        stringResource(R.string.r36_help_x7_image_t) to stringResource(R.string.r36_help_x7_image_b),
        stringResource(R.string.r36_help_x7_slot_t) to stringResource(R.string.r36_help_x7_slot_b),
    )
    OsTarget.MUOS -> listOf(
        stringResource(R.string.r36_help_mu_screen_t) to stringResource(R.string.r36_help_mu_screen_b),
        stringResource(R.string.r36_help_mu_freeze_t) to stringResource(R.string.r36_help_mu_freeze_b),
        stringResource(R.string.r36_help_mu_models_t) to stringResource(R.string.r36_help_mu_models_b),
        stringResource(R.string.r36_help_mu_port_t) to stringResource(R.string.r36_help_mu_port_b),
    )
    OsTarget.ANDR36OID -> listOf(
        stringResource(R.string.r36_help_an_black_t) to stringResource(R.string.r36_help_an_black_b),
        stringResource(R.string.r36_help_an_updates_t) to stringResource(R.string.r36_help_an_updates_b),
        stringResource(R.string.r36_help_an_hotfix_t) to stringResource(R.string.r36_help_an_hotfix_b),
        stringResource(R.string.r36_help_an_kernel_t) to stringResource(R.string.r36_help_an_kernel_b),
        stringResource(R.string.r36_help_an_changed_t) to stringResource(R.string.r36_help_an_changed_b),
    )
}

@Composable
fun HelpScreen(vm: MainViewModel, showTreeFrog: Boolean = false) {
    var sel by remember { mutableStateOf(vm.os ?: OsTarget.DARKOSEN) }
    var tree by remember { mutableStateOf(false) }
    var arc by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val report = listOf("R36S Installer", if (tree) "TreeFrogUI" else if (arc) "Project Arcadia" else sel.displayName).joinToString("\n")
    val copiedText = stringResource(R.string.r36_help_copied)
    val copyText = stringResource(R.string.r36_help_copy)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(stringResource(R.string.r36_help_title))
        Muted(stringResource(R.string.r36_help_intro))
        Card {
            Muted(stringResource(R.string.r36_help_system_hint))
            Spacer(Modifier.size(6.dp))
            val ids = OsTarget.entries.map { it.id } + if (showTreeFrog) listOf(TREEFROG, ARCADIA) else emptyList()
            Chips(ids, if (tree) TREEFROG else if (arc) ARCADIA else sel.id, {
                tree = it == TREEFROG; arc = it == ARCADIA
                if (!tree && !arc) sel = OsTarget.byId(it) ?: sel
                open = null; copied = false
            }) { if (it == TREEFROG) "TreeFrogUI" else if (it == ARCADIA) "Project Arcadia" else OsTarget.byId(it)!!.displayName }
        }
        if (tree) {
            Text(stringResource(R.string.r36_mips_title), color = Palette.AccentLight, fontWeight = FontWeight.Bold)
            treeFrogProblems().forEach { (t, b) -> Problem("$TREEFROG/$t", t, b, open) { open = it } }
        } else if (arc) {
            Text("Project Arcadia", color = Palette.AccentLight, fontWeight = FontWeight.Bold)
            arcadiaProblems().forEach { (t, b) -> Problem("$ARCADIA/$t", t, b, open) { open = it } }
        } else sel.let { os ->
            Text(os.displayName, color = Palette.AccentLight, fontWeight = FontWeight.Bold)
            problemsFor(os).forEach { (t, b) -> Problem("${os.id}/$t", t, b, open) { open = it } }
        }
        Text(stringResource(R.string.r36_help_general), color = Palette.AccentLight, fontWeight = FontWeight.Bold)
        generalProblems().forEach { (t, b) -> Problem("general/$t", t, b, open) { open = it } }
        SecondButton(if (copied) copiedText else copyText, Modifier.fillMaxWidth()) {
            clipboard.setText(AnnotatedString(report)); copied = true
        }
    }
}

/** One problem: its title, and its steps once opened. */
@Composable
private fun Problem(id: String, title: String, body: String, open: String?, setOpen: (String?) -> Unit) {
    val isOpen = open == id
    Card(onClick = { setOpen(if (isOpen) null else id) }, selected = isOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Palette.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (isOpen) "\u25B4" else "\u25BE", color = Palette.AccentLight)
        }
        if (isOpen) {
            Spacer(Modifier.size(6.dp))
            body.split('\n').filter { it.isNotBlank() }.forEach { step ->
                Muted("\u2022 $step")
                Spacer(Modifier.size(4.dp))
            }
        }
    }
}
