package com.babymonitor.app.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.babymonitor.app.model.AlertEvent
import com.babymonitor.app.model.AlertType
import com.babymonitor.app.model.MonitorCommand
import com.babymonitor.app.model.TelemetryData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data class Connecting(val host: String) : ConnectionState()
    data class Connected(val host: String) : ConnectionState()
    data class Reconnecting(val host: String, val attempt: Int) : ConnectionState()
    data class AuthFailed(val reason: String) : ConnectionState()
}

class ParentMonitorClient(
    private val onAudioReceived: (ByteArray) -> Unit,
    private val onAlertReceived: (AlertEvent) -> Unit
) {

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _latestFrame = MutableStateFlow<Bitmap?>(null)
    val latestFrame: StateFlow<Bitmap?> = _latestFrame.asStateFlow()

    private val _telemetry = MutableStateFlow(TelemetryData())
    val telemetry: StateFlow<TelemetryData> = _telemetry.asStateFlow()

    private val active = AtomicBoolean(false)
    @Volatile
    private var currentSocket: Socket? = null
    private val outboundQueue = ArrayBlockingQueue<Pair<Byte, ByteArray>>(32)
    private var executor: ExecutorService? = null

    fun connect(host: String, port: Int, pin: String) {
        disconnect()
        active.set(true)
        val exec = Executors.newCachedThreadPool()
        executor = exec
        exec.execute { connectionLoop(host, port, pin) }
    }

    fun disconnect() {
        active.set(false)
        outboundQueue.clear()
        runCatching { currentSocket?.close() }
        currentSocket = null
        executor?.shutdownNow()
        executor = null
        _connectionState.value = ConnectionState.Disconnected
    }

    fun sendCommand(command: MonitorCommand) {
        val payload = command.toJson().toString().toByteArray(StandardCharsets.UTF_8)
        if (!outboundQueue.offer(Protocol.TYPE_COMMAND to payload)) {
            outboundQueue.poll()
            outboundQueue.offer(Protocol.TYPE_COMMAND to payload)
        }
    }

    fun sendTalkBackAudio(pcmBytes: ByteArray) {
        if (!outboundQueue.offer(Protocol.TYPE_AUDIO_TALKBACK to pcmBytes)) {
            outboundQueue.poll()
            outboundQueue.offer(Protocol.TYPE_AUDIO_TALKBACK to pcmBytes)
        }
    }

    private fun connectionLoop(host: String, port: Int, pin: String) {
        var attempt = 0
        var wasConnectedOnce = false

        while (active.get()) {
            attempt++
            _connectionState.value = if (attempt == 1) {
                ConnectionState.Connecting(host)
            } else {
                ConnectionState.Reconnecting(host, attempt)
            }

            var socket: Socket? = null
            var writerRunning = AtomicBoolean(false)

            try {
                socket = Socket().apply {
                    tcpNoDelay = true
                    connect(InetSocketAddress(host, port), 5000)
                    soTimeout = 10_000
                }
                currentSocket = socket

                val input = DataInputStream(BufferedInputStream(socket.getInputStream(), 64 * 1024))
                val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 32 * 1024))

                // Authenticate with PIN
                val authPayload = JSONObject().put("pin", pin).toString().toByteArray(StandardCharsets.UTF_8)
                Protocol.writePacket(output, Protocol.TYPE_AUTH_REQ, authPayload)

                val resp = Protocol.readPacketOrNull(input)
                if (resp == null || resp.first != Protocol.TYPE_AUTH_RESP) {
                    throw IllegalStateException("Handshake failed")
                }
                val respJson = JSONObject(String(resp.second, StandardCharsets.UTF_8))
                if (!respJson.optBoolean("ok", false)) {
                    active.set(false)
                    _connectionState.value = ConnectionState.AuthFailed(
                        respJson.optString("reason", "Invalid PIN")
                    )
                    return
                }

                // Authenticated!
                attempt = 0
                wasConnectedOnce = true
                _connectionState.value = ConnectionState.Connected(host)

                writerRunning.set(true)
                val exec = executor
                exec?.execute {
                    var lastHeartbeat = System.currentTimeMillis()
                    try {
                        while (active.get() && writerRunning.get() && !socket.isClosed) {
                            val item = outboundQueue.poll(1, java.util.concurrent.TimeUnit.SECONDS)
                            if (item != null) {
                                Protocol.writePacket(output, item.first, item.second)
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastHeartbeat >= 3000L) {
                                Protocol.writePacket(output, Protocol.TYPE_HEARTBEAT, ByteArray(0))
                                lastHeartbeat = now
                            }
                        }
                    } catch (_: Exception) {
                        runCatching { socket.close() }
                    }
                }

                val decodeOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }

                while (active.get() && !socket.isClosed) {
                    val packet = Protocol.readPacketOrNull(input) ?: break
                    when (packet.first) {
                        Protocol.TYPE_VIDEO_FRAME -> {
                            val bmp = BitmapFactory.decodeByteArray(packet.second, 0, packet.second.size, decodeOpts)
                            if (bmp != null) {
                                _latestFrame.value = bmp
                            }
                        }
                        Protocol.TYPE_AUDIO_BABY -> {
                            onAudioReceived(packet.second)
                        }
                        Protocol.TYPE_TELEMETRY -> {
                            val json = JSONObject(String(packet.second, StandardCharsets.UTF_8))
                            _telemetry.value = TelemetryData.fromJson(json)
                        }
                        Protocol.TYPE_ALERT -> {
                            val json = JSONObject(String(packet.second, StandardCharsets.UTF_8))
                            onAlertReceived(AlertEvent.fromJson(json))
                        }
                        Protocol.TYPE_HEARTBEAT -> Unit
                    }
                }
            } catch (_: Exception) {
                // Will retry if active
            } finally {
                writerRunning.set(false)
                runCatching { socket?.close() }
                if (currentSocket === socket) currentSocket = null
            }

            if (active.get() && wasConnectedOnce && attempt == 0) {
                onAlertReceived(
                    AlertEvent(
                        type = AlertType.DISCONNECTED,
                        message = "Lost Wi-Fi connection to Baby Unit — reconnecting..."
                    )
                )
            }

            if (active.get()) {
                try {
                    Thread.sleep(2000L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }
}
