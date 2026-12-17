package com.jason3x.r36sinstaller.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Starts the writer helper with administrator rights (one system prompt) and waits for it. */
object Elevation {
    private fun javaBin(): String {
        val home = File(System.getProperty("java.home"))
        val exe = if (HostOs.current == HostOs.WINDOWS) "java.exe" else "java"
        return File(File(home, "bin"), exe).absolutePath
    }

    /** The running app's class path with absolute entries (the elevated process starts elsewhere). */
    private fun classPath() = System.getProperty("java.class.path").split(File.pathSeparator).filter { it.isNotEmpty() }
        .joinToString(File.pathSeparator) { File(it).absolutePath }

    /**
     * The command that runs [WriterHelper] for [job]. In the installed app it is the app's own launcher
     * (jpackage's runtime has no java executable we could count on), told to act as the helper; from
     * Gradle or the IDE it is java with the same class path.
     */
    fun helperCommand(job: File): List<String> {
        val launcher = System.getProperty("jpackage.app-path")?.let(::File)?.takeIf { it.isFile }
        return if (launcher != null) listOf(launcher.absolutePath, HELPER_FLAG, job.absolutePath)
        else listOf(javaBin(), "-Xmx256m", "-cp", classPath(), "com.jason3x.r36sinstaller.desktop.WriterHelper", job.absolutePath)
    }

    const val HELPER_FLAG = "--writer-helper"

    /** The OS command that runs [cmd] elevated and waits. */
    fun elevated(cmd: List<String>): List<String> = when (HostOs.current) {
        HostOs.WINDOWS -> {
            // Start-Process joins the arguments by spaces: each one carries its own double quotes
            val exe = psq(cmd.first())
            val args = cmd.drop(1).joinToString(",") { psq("\"" + it + "\"") }
            listOf("powershell", "-NoProfile", "-NonInteractive", "-Command",
                "try { Start-Process -FilePath $exe -ArgumentList $args -Verb RunAs -Wait -WindowStyle Hidden } catch { exit 1 }")
        }
        HostOs.MAC -> {
            val line = cmd.joinToString(" ") { shq(it) }
            listOf("osascript", "-e", "do shell script \"${line.replace("\\", "\\\\").replace("\"", "\\\"")}\" with administrator privileges")
        }
        HostOs.LINUX -> listOf("pkexec") + cmd
    }

    /** PowerShell single-quoted string. */
    internal fun psq(s: String) = "'" + s.replace("'", "''") + "'"
    /** POSIX single-quoted string. */
    internal fun shq(s: String) = "'" + s.replace("'", "'\\''") + "'"

    /** True when this process already has administrator (root) rights: then no elevation step is needed. */
    fun isElevated(): Boolean = when (HostOs.current) {
        HostOs.WINDOWS -> run("powershell", "-NoProfile", "-NonInteractive", "-Command",
            "([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)", timeoutSec = 20)
            ?.trim().equals("True", ignoreCase = true)
        else -> run("id", "-u")?.trim() == "0"
    }

    /** What [start] runs for [job]: the helper alone when we are already administrator, else through the system's elevation. */
    fun commandFor(job: File, elevate: Boolean = true): List<String> {
        val cmd = helperCommand(job)
        return if (elevate && !isElevated()) elevated(cmd) else cmd
    }

    /** Runs the helper for [job]; returns the process, so the caller can poll the progress file and wait. */
    fun start(full: List<String>): Process =
        try { ProcessBuilder(full).redirectErrorStream(true).start().also { runCatching { it.outputStream.close() } } }
        catch (e: IOException) { throw IOException("Could not start the writer: ${e.message}") }
}

/** Finds where the OS mounted the boot (first FAT) partition of a disk that was just written. */
object Mounts {
    fun bootFolder(d: Disk): File? = when (HostOs.current) {
        HostOs.WINDOWS -> windows(d)
        HostOs.MAC -> mac(d)
        HostOs.LINUX -> linux(d)
    }

    /** The volume name (R36SBOOT on a ZyperOS card), which tells the systems apart. */
    fun label(folder: File): String? = when (HostOs.current) {
        HostOs.WINDOWS -> run("powershell", "-NoProfile", "-NonInteractive", "-Command",
            "(Get-Volume -DriveLetter '${folder.path.take(1)}').FileSystemLabel")?.trim()?.ifEmpty { null }
        else -> folder.name.ifEmpty { null }
    }

    private fun windows(d: Disk): File? {
        val n = d.id.removePrefix("Disk ").trim()
        val json = run("powershell", "-NoProfile", "-NonInteractive", "-Command",
            "Get-Partition -DiskNumber $n | Where-Object { \$_.DriveLetter } | Select-Object DriveLetter,PartitionNumber | ConvertTo-Json -Compress") ?: return null
        return parseWindowsLetters(json)?.let { File("$it:\\") }
    }

    /** The drive letter of the first partition that has one. */
    fun parseWindowsLetters(json: String): String? {
        val t = json.trim()
        if (t.isEmpty()) return null
        val arr = if (t.startsWith("[")) JSONArray(t) else JSONArray().put(JSONObject(t))
        return (0 until arr.length()).map { arr.getJSONObject(it) }.minByOrNull { it.optInt("PartitionNumber", 99) }?.let { letter(it.opt("DriveLetter")) }
    }
    // PowerShell prints a char as a number (67) or as "C" depending on the version
    private fun letter(v: Any?): String? = when (v) {
        is Number -> v.toInt().toChar().toString()
        is String -> v.trim().takeIf { it.isNotEmpty() }?.take(1)
        else -> null
    }

    private fun mac(d: Disk): File? {
        val id = d.path.removePrefix("/dev/r")
        run("diskutil", "mountDisk", id, timeoutSec = 60)
        val list = run("diskutil", "list", "-plist", id) ?: return null
        val parts = (Plist.parse(list) as? Map<*, *>)?.get("AllDisksAndPartitions") as? List<*> ?: return null
        val first = (parts.firstOrNull() as? Map<*, *>)?.get("Partitions") as? List<*> ?: return null
        for (p in first) {
            val pid = (p as? Map<*, *>)?.get("DeviceIdentifier") as? String ?: continue
            val mp = (Plist.parse(run("diskutil", "info", "-plist", pid) ?: continue) as? Map<*, *>)?.get("MountPoint") as? String
            if (!mp.isNullOrEmpty()) return File(mp)
        }
        return null
    }

    private fun linux(d: Disk): File? {
        val dev = d.path
        val part = if (dev.last().isDigit()) "${dev}p1" else "${dev}1"
        run("udisksctl", "mount", "-b", part)
        val json = run("lsblk", "-J", "-o", "PATH,MOUNTPOINT", dev) ?: return null
        val devs = JSONObject(json).optJSONArray("blockdevices") ?: return null
        for (i in 0 until devs.length()) {
            val ch = devs.getJSONObject(i).optJSONArray("children") ?: continue
            for (j in 0 until ch.length()) ch.getJSONObject(j).optString("mountpoint", "").takeIf { it.isNotEmpty() && it != "null" }?.let { return File(it) }
        }
        return null
    }
}
