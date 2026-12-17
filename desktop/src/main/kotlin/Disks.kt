package com.jason3x.r36sinstaller.desktop

import com.jason3x.r36sinstaller.ui.formatSize
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

enum class HostOs { WINDOWS, MAC, LINUX;
    companion object {
        val current: HostOs by lazy {
            val n = System.getProperty("os.name").lowercase()
            when { n.contains("win") -> WINDOWS; n.contains("mac") || n.contains("darwin") -> MAC; else -> LINUX }
        }
    }
}

/**
 * A disk the user can write to: only USB / SD card readers, never the disk the computer runs from.
 * [path] is what the writer opens (\\.\PhysicalDrive2, /dev/rdisk4, /dev/sdb); [id] the OS's own number or name.
 */
data class Disk(val id: String, val path: String, val label: String, val size: Long) {
    val name: String get() = "$label · ${formatSize(size)} · $id"
}

/**
 * Runs a command and returns its output, or null if it failed or took longer than [timeoutSec].
 * Its input is closed at once (PowerShell waits on an open input) and its output is read while it
 * runs, so a command that hangs cannot hang us.
 */
internal fun run(vararg cmd: String, timeoutSec: Long = 30): String? = runFull(*cmd, timeoutSec = timeoutSec).let { if (it.first == 0) it.second else null }

/** Like [run] but keeps the exit code (-1: could not start, -2: timed out) and the text, errors included, for the log. */
internal fun runFull(vararg cmd: String, timeoutSec: Long = 30): Pair<Int, String> = try {
    val p = ProcessBuilder(*cmd).start()
    runCatching { p.outputStream.close() }
    val out = StringBuffer()
    val reader = Thread { runCatching { out.append(p.inputStream.bufferedReader().readText()) } }.apply { isDaemon = true; start() }
    val err = Thread { runCatching { out.append(p.errorStream.bufferedReader().readText()) } }.apply { isDaemon = true; start() }
    if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) { p.destroyForcibly(); -2 to out.toString() }
    else { reader.join(2000); err.join(2000); p.exitValue() to out.toString() }
} catch (e: Exception) { -1 to (e.message ?: e.toString()) }

object Disks {
    fun list(): List<Disk> = when (HostOs.current) {
        HostOs.WINDOWS -> run("powershell", "-NoProfile", "-NonInteractive", "-Command", WINDOWS_QUERY)?.let(::parseWindows)
        HostOs.MAC -> macList()
        HostOs.LINUX -> run("lsblk", "-J", "-b", "-d", "-o", "NAME,SIZE,TRAN,RM,HOTPLUG,TYPE,MODEL,VENDOR,RO")?.let(::parseLsblk)
    } ?: emptyList()

    // ---- Windows: Get-Disk, USB and SD buses only, never a boot or system disk
    const val WINDOWS_QUERY =
        "Get-Disk | Where-Object { (\$_.BusType -eq 'USB' -or \$_.BusType -eq 'SD' -or \$_.BusType -eq 'MMC') -and -not \$_.IsBoot -and -not \$_.IsSystem } | " +
            "Select-Object Number,FriendlyName,Size,BusType,IsReadOnly | ConvertTo-Json -Compress"

    fun parseWindows(json: String): List<Disk> {
        val t = json.trim()
        if (t.isEmpty()) return emptyList()
        val arr = if (t.startsWith("[")) JSONArray(t) else JSONArray().put(JSONObject(t))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { !it.optBoolean("IsReadOnly") && it.optLong("Size") > 0 }
            .map { d ->
                val n = d.getInt("Number")
                Disk("Disk $n", "\\\\.\\PhysicalDrive$n", d.optString("FriendlyName", "USB disk").trim(), d.getLong("Size"))
            }
    }

    // ---- Linux: lsblk
    fun parseLsblk(json: String): List<Disk> {
        val arr = JSONObject(json).optJSONArray("blockdevices") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }.filter { d ->
            d.optString("type") == "disk" && !truthy(d.opt("ro")) && d.optLong("size") > 0 &&
                (d.optString("tran") == "usb" || truthy(d.opt("rm")) || truthy(d.opt("hotplug")))
        }.map { d ->
            val name = d.getString("name")
            Disk(name, "/dev/$name", listOf(d.optString("vendor"), d.optString("model")).map { it.trim() }.filter { it.isNotEmpty() && it != "null" }.joinToString(" ").ifEmpty { "Disk" }, d.getLong("size"))
        }
    }
    private fun truthy(v: Any?) = v == true || v == 1 || v == "1" || v == "true"

    // ---- macOS: diskutil
    private fun macList(): List<Disk> {
        val list = run("diskutil", "list", "-plist", "external", "physical") ?: return emptyList()
        return parseDiskutilList(list).mapNotNull { id ->
            run("diskutil", "info", "-plist", id)?.let { parseDiskutilInfo(it) }
        }
    }

    /** Device identifiers (disk4) of the whole disks in `diskutil list -plist`. */
    fun parseDiskutilList(xml: String): List<String> {
        val top = Plist.parse(xml) as? Map<*, *> ?: return emptyList()
        val parts = top["AllDisksAndPartitions"] as? List<*> ?: return emptyList()
        return parts.mapNotNull { (it as? Map<*, *>)?.get("DeviceIdentifier") as? String }
    }

    /** One external, writable, physical disk from `diskutil info -plist diskN`; null for anything else. */
    fun parseDiskutilInfo(xml: String): Disk? {
        val m = Plist.parse(xml) as? Map<*, *> ?: return null
        val id = m["DeviceIdentifier"] as? String ?: return null
        if (m["Internal"] == true || m["WholeDisk"] == false || m["VirtualOrPhysical"] == "Virtual") return null
        if (m["WritableMedia"] == false) return null
        val size = (m["TotalSize"] ?: m["Size"]) as? Long ?: return null
        val name = (m["MediaName"] as? String)?.takeIf { it.isNotBlank() } ?: (m["IORegistryEntryName"] as? String) ?: "Disk"
        return Disk(id, "/dev/r$id", name.trim(), size)
    }
}

/** Just enough of Apple's XML property list: dict, array, string, integer, true/false. */
object Plist {
    fun parse(xml: String): Any? {
        val f = DocumentBuilderFactory.newInstance()
        f.isValidating = false
        runCatching { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        val doc = f.newDocumentBuilder().parse(xml.byteInputStream())
        val root = doc.documentElement.childNodes.let { n -> (0 until n.length).map { n.item(it) }.firstOrNull { it is org.w3c.dom.Element } } ?: return null
        return value(root as org.w3c.dom.Element)
    }

    private fun kids(e: org.w3c.dom.Element) = (0 until e.childNodes.length).map { e.childNodes.item(it) }.filterIsInstance<org.w3c.dom.Element>()

    private fun value(e: org.w3c.dom.Element): Any? = when (e.tagName) {
        "dict" -> {
            val out = LinkedHashMap<String, Any?>()
            val k = kids(e)
            var i = 0
            while (i + 1 < k.size) { out[k[i].textContent] = value(k[i + 1]); i += 2 }
            out
        }
        "array" -> kids(e).map { value(it) }
        "string" -> e.textContent
        "integer" -> e.textContent.trim().toLong()
        "real" -> e.textContent.trim().toDouble()
        "true" -> true
        "false" -> false
        else -> e.textContent
    }
}
