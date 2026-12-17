package com.jason3x.r36sinstaller.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** "Choose a file" dialog of the operating system. [launch] ignores the type list the Android code passes. */
class FilePicker(private val onPicked: (File?) -> Unit) {
    @Suppress("UNUSED_PARAMETER")
    fun launch(types: Array<String> = emptyArray()) {
        val dialog = FileDialog(null as Frame?, "R36S Installer", FileDialog.LOAD)
        dialog.isVisible = true
        val name = dialog.file
        onPicked(if (name == null) null else File(dialog.directory, name))
    }
}

@Composable
fun rememberFilePicker(onPicked: (File?) -> Unit): FilePicker {
    val latest = rememberUpdatedState(onPicked)
    return remember { FilePicker { latest.value(it) } }
}
