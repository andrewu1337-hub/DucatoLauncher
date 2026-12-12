package com.ducato.launcher.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import com.ducato.launcher.model.ObdPid
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

class ObdBluetoothManager(
    private val tankCapacityProvider: () -> Float
) {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var socket: BluetoothSocket? = null
    private var pollingJob: Job? = null

    private val _values = MutableStateFlow<Map<ObdPid, String>>(emptyMap())
    val values: StateFlow<Map<ObdPid, String>> = _values

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    @SuppressLint("MissingPermission")
    fun startPolling(
        adapter: BluetoothAdapter?,
        macAddress: String,
        pidsProvider: () -> List<ObdPid>,
        scope: CoroutineScope
    ) {
        stop()
        pollingJob = scope.launch(Dispatchers.IO) {
            try {
                val device = adapter?.getRemoteDevice(macAddress) ?: return@launch
                socket = device.createRfcommSocketToServiceRecord(sppUuid)
                adapter.cancelDiscovery()
                socket?.connect()
                _connected.value = true

                val input = socket!!.inputStream
                val output = socket!!.outputStream

                listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0").forEach { cmd ->
                    sendCommand(output, input, cmd)
                    delay(120)
                }

                while (isActive && socket?.isConnected == true) {
                    val activePids = pidsProvider().take(5)
                    val updated = _values.value.toMutableMap()
                    for (pid in activePids) {
                        val raw = sendCommand(output, input, pid.command)
                        updated[pid] = parsePid(pid, raw)
                        delay(80)
                    }
                    _values.value = updated
                    delay(400)
                }
            } catch (_: Exception) {
                _connected.value = false
            }
        }
    }

    private fun sendCommand(out: OutputStream, input: InputStream, cmd: String): String {
        out.write("$cmd\r".toByteArray())
        out.flush()
        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + 800
        while (System.currentTimeMillis() < deadline) {
            if (input.available() > 0) {
                val byteRead = input.read()
                if (byteRead == -1) break
                val c = byteRead.toChar()
                if (c == '>') break
                if (c != '\r' && c != '\n') sb.append(c)
            } else {
                Thread.sleep(10)
            }
        }
        return sb.toString().trim()
    }

    private fun parsePid(pid: ObdPid, raw: String): String {
        if (raw.isEmpty() || raw.contains("NODATA", true) || raw.contains("ERROR", true)) {
            return "--"
        }
        if (pid == ObdPid.BATTERY_VOLT) {
            return raw.replace("V", "", true).trim()
        }
        val clean = raw.replace(" ", "")
        val expectedHeader = "41" + pid.command.drop(2)
        val idx = clean.indexOf(expectedHeader, ignoreCase = true)
        if (idx == -1) return "--"

        val data = clean.substring(idx + 4)
        val a = data.take(2).toIntOrNull(16) ?: return "--"
        val b = data.drop(2).take(2).toIntOrNull(16) ?: 0

        return when (pid) {
            ObdPid.COOLANT_TEMP, ObdPid.OIL_TEMP, ObdPid.INTAKE_TEMP -> "${a - 40}"
            ObdPid.RPM -> "${((a * 256) + b) / 4}"
            ObdPid.FUEL_LITERS -> {
                val liters = (a / 255f) * tankCapacityProvider()
                "%.0f".format(liters)
            }
            ObdPid.BOOST_KPA -> "%.2f".format((a - 100) / 100f)
            ObdPid.ENGINE_LOAD -> "${(a * 100) / 255}"
            else -> "--"
        }
    }

    fun stop() {
        pollingJob?.cancel()
        pollingJob = null
        runCatching { socket?.close() }
        socket = null
        _connected.value = false
    }
}
