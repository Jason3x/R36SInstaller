package com.jason3x.r36sinstaller.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.driver.BlockDeviceDriverFactory
import me.jahnen.libaums.core.usb.UsbCommunication
import me.jahnen.libaums.core.usb.UsbCommunicationFactory
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

/** A USB card reader plugged into the phone (USB mass storage, SCSI, bulk only). */
data class UsbReader(val device: UsbDevice, val iface: UsbInterface, val inEp: UsbEndpoint, val outEp: UsbEndpoint) {
    val name: String
        get() = listOfNotNull(device.manufacturerName, device.productName).joinToString(" ").ifBlank { device.deviceName }
}

object UsbCard {
    private const val ACTION = "com.jason3x.r36sinstaller.USB_PERMISSION"

    fun readers(context: Context): List<UsbReader> {
        val mgr = context.getSystemService(Context.USB_SERVICE) as UsbManager
        return mgr.deviceList.values.mapNotNull { dev ->
            (0 until dev.interfaceCount).map { dev.getInterface(it) }.firstNotNullOfOrNull { itf ->
                if (itf.interfaceClass != UsbConstants.USB_CLASS_MASS_STORAGE || itf.interfaceSubclass != 6 || itf.interfaceProtocol != 80) return@firstNotNullOfOrNull null
                var i: UsbEndpoint? = null
                var o: UsbEndpoint? = null
                for (e in 0 until itf.endpointCount) {
                    val ep = itf.getEndpoint(e)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.direction == UsbConstants.USB_DIR_IN) i = ep else o = ep
                    }
                }
                if (i != null && o != null) UsbReader(dev, itf, i, o) else null
            }
        }
    }

    suspend fun requestPermission(context: Context, reader: UsbReader): Boolean {
        val mgr = context.getSystemService(Context.USB_SERVICE) as UsbManager
        if (mgr.hasPermission(reader.device)) return true
        return suspendCancellableCoroutine { cont ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    runCatching { context.unregisterReceiver(this) }
                    if (cont.isActive) cont.resume(mgr.hasPermission(reader.device))
                }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(context, 0, Intent(ACTION).setPackage(context.packageName), flags)
            mgr.requestPermission(reader.device, pi)
            cont.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
        }
    }

    /** Opens the card raw, the whole device (no partition needed: a blank card works too). */
    fun open(context: Context, reader: UsbReader): RawDisk {
        val mgr = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val comm = UsbCommunicationFactory.createUsbCommunication(mgr, reader.device, reader.iface, reader.outEp, reader.inEp)
        // Multi-slot readers expose one LUN per slot (the microSD slot is often LUN 1):
        // like EtchDroid, take the first one that has a card in it
        val maxLun = ByteArray(1)
        val got = runCatching { comm.controlTransfer(161, 254, 0, reader.iface.id, maxLun, 1) }.getOrDefault(-1)
        val luns = if (got == 1) 0..(maxLun[0].toInt() and 0x0F) else 0..0
        var driver: BlockDeviceDriver? = null
        var last: Exception? = null
        for (lun in luns) {
            val d = BlockDeviceDriverFactory.createBlockDevice(comm, lun = lun.toByte())
            try {
                d.init()
                if (d.blocks > 0) { driver = d; break }
            } catch (e: Exception) {
                last = e
            }
        }
        if (driver == null) {
            comm.close()
            throw IOException("No card in the reader" + (last?.message?.let { " ($it)" } ?: ""), last)
        }
        return DriverRawDisk(driver, reader.name) { comm.close() }
    }
}

/**
 * A libaums block device seen as a [RawDisk]. libaums addresses the card by block (the LBA of the
 * SCSI READ(10)/WRITE(10) commands), not by byte: byte offsets are converted here.
 */
internal class DriverRawDisk(private val drv: BlockDeviceDriver, override val label: String, private val onClose: () -> Unit = {}) : RawDisk {
    override val blockSize = drv.blockSize
    override val sizeBytes = drv.blocks * drv.blockSize
    private fun lba(offset: Long): Long {
        require(offset % blockSize == 0L) { "Unaligned offset $offset" }
        return offset / blockSize
    }
    override fun readAligned(offset: Long, dst: ByteBuffer) = drv.read(lba(offset), dst)
    override fun writeAligned(offset: Long, src: ByteBuffer) = drv.write(lba(offset), src)
    override fun close() { runCatching { onClose() } }
}
