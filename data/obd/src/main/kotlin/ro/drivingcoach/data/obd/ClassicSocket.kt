package ro.drivingcoach.data.obd

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ro.drivingcoach.core.domain.AdapterBinding
import ro.drivingcoach.core.domain.AdapterDirectory
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.PairedAdapter
import java.util.UUID

internal interface ElmSocket :
    RawObdWire,
    ByteSource {
    suspend fun open()

    fun close()
}

class ClassicDirectory(
    private val context: Context,
) : AdapterDirectory {
    @Volatile private var routes: Map<String, AdapterBinding> = emptyMap()

    private fun permitted() =
        Build.VERSION.SDK_INT < 31 ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun radio(): BluetoothAdapter {
        if (!permitted()) throw LinkException(LinkFailure.PERMISSION)
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: throw LinkException(LinkFailure.NO_RADIO)
        if (!adapter.isEnabled) throw LinkException(LinkFailure.DISABLED)
        return adapter
    }

    private fun supported(device: BluetoothDevice): Boolean =
        try {
            device.type in setOf(BluetoothDevice.DEVICE_TYPE_CLASSIC, BluetoothDevice.DEVICE_TYPE_DUAL) &&
                !device.name.orEmpty().contains("obdeleven", ignoreCase = true)
        } catch (_: SecurityException) {
            throw LinkException(LinkFailure.PERMISSION)
        }

    override suspend fun paired(known: List<AdapterBinding>): List<PairedAdapter> =
        withContext(Dispatchers.IO) {
            routes = emptyMap()
            try {
                val bindings = mutableMapOf<String, AdapterBinding>()
                val devices =
                    radio().bondedDevices.map { device ->
                        val route =
                            known.firstOrNull { it.routingId == device.address }
                                ?: AdapterBinding(UUID.randomUUID().toString(), device.address, null)
                        val allowed = supported(device)
                        if (allowed) bindings[route.id] = route
                        val label =
                            device.name
                                .orEmpty()
                                .replace(Regex("(?i)([a-f0-9]{2}[:-]){5}[a-f0-9]{2}"), "")
                                .filterNot(Char::isISOControl)
                                .trim()
                                .take(48)
                        PairedAdapter(route.id, label, allowed)
                    }
                // Identical names cannot safely distinguish a specific dongle. Ask for a system rename.
                val duplicates =
                    devices
                        .groupingBy { it.label }
                        .eachCount()
                        .filterValues { it > 1 }
                        .keys
                val choices =
                    devices.map { item ->
                        if (item.label.isBlank() || item.label in duplicates) {
                            bindings.remove(item.id)
                            PairedAdapter(item.id, item.label, false)
                        } else {
                            item
                        }
                    }
                routes = bindings.toMap()
                choices
            } catch (_: SecurityException) {
                throw LinkException(LinkFailure.PERMISSION)
            }
        }

    override fun binding(id: String): AdapterBinding = routes[id] ?: throw LinkException(LinkFailure.MISSING)

    internal fun socket(id: String): ElmSocket =
        try {
            val route = binding(id)
            val device = radio().bondedDevices.singleOrNull { it.address == route.routingId } ?: throw LinkException(LinkFailure.MISSING)
            if (!supported(device)) throw LinkException(LinkFailure.UNSUPPORTED)
            val spp = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
            ClassicSocket(device.createRfcommSocketToServiceRecord(spp)) { radio() }
        } catch (_: SecurityException) {
            throw LinkException(LinkFailure.PERMISSION)
        }
}

private class ClassicSocket(
    private val socket: BluetoothSocket,
    private val checkAccess: () -> Unit,
) : ElmSocket {
    override suspend fun open() = socket.connect()

    private val input by lazy { socket.inputStream.buffered() }

    override suspend fun write(frame: ByteArray) {
        checkAccess()
        socket.outputStream.write(frame)
        socket.outputStream.flush()
    }

    override suspend fun next(): Int = input.read()

    override fun close() = socket.close()
}
