package com.jason3x.r36sinstaller.dtb

import java.io.File
import java.io.IOException

/**
 * The card's boot partition as the computer mounted it (a drive letter on Windows, /Volumes/NAME on a Mac).
 * Same paths as [FatBootFs]; names are matched without regard to case, as FAT does.
 * The operating system does the FAT work, so nothing here can leave a damaged cluster chain.
 */
class DirBootFs(private val root: File, override val label: String? = null) : BootFs {
    override val partitionIndex: Int get() = 0

    /** Finds [path] under the root, ignoring case; null if a part of it does not exist. */
    private fun find(path: String): File? {
        var cur = root
        for (part in path.split('/').filter { it.isNotEmpty() }) {
            val direct = File(cur, part)
            cur = if (direct.exists()) direct
            else cur.listFiles()?.firstOrNull { it.name.equals(part, ignoreCase = true) } ?: return null
        }
        return cur
    }

    /** Where [path] goes, reusing the spelling of folders already there. */
    private fun target(path: String): File {
        var cur = root
        for (part in path.split('/').filter { it.isNotEmpty() }) {
            cur = cur.listFiles()?.firstOrNull { it.name.equals(part, ignoreCase = true) } ?: File(cur, part)
        }
        return cur
    }

    override fun exists(path: String) = find(path) != null
    override fun isDir(path: String) = find(path)?.isDirectory == true
    override fun isFile(path: String) = find(path)?.isFile == true
    override fun list(path: String): List<String> = find(path)?.takeIf { it.isDirectory }?.list()?.sorted() ?: emptyList()
    override fun listDirs(path: String) = find(path)?.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted() ?: emptyList()
    override fun listFiles(path: String) = find(path)?.listFiles()?.filter { it.isFile }?.map { it.name }?.sorted() ?: emptyList()

    override fun read(path: String): ByteArray {
        val f = find(path)?.takeIf { it.isFile } ?: throw IOException("Missing $path")
        return f.readBytes()
    }

    override fun write(path: String, data: ByteArray) {
        val f = target(path)
        f.parentFile?.mkdirs()
        if (f.isDirectory) throw IOException("$path is a folder")
        f.writeBytes(data)
    }

    override fun delete(path: String) {
        val f = find(path) ?: return
        if (!f.deleteRecursively()) throw IOException("Cannot delete $path")
    }

    override fun repairDamaged(): List<String> = emptyList()
    override fun dropIfDamaged(path: String) = false
    override fun flush() {}
    override fun close() {}
}
