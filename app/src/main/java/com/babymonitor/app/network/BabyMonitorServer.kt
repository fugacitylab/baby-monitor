package com.babymonitor.app.network

import com.babymonitor.app.model.AlertEvent
import com.babymonitor.app.model.MonitorCommand
import com.babymonitor.app.model.TelemetryData
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Dual-protocol Pro Baby Monitor Server running on the Baby Unit:
 * 1. Binary TCP server (port 8444) for native Android Parent Units (video, 2-way audio, telemetry, commands).
 * 2. Embedded HTTP Pro PWA Web Viewer + MJPEG + Live WAV Audio + REST API (port 8443)
 *    with strict no-cache headers, QR auto-login, Wake Lock, zoom, chime alerts, and Care Log.
 */
class BabyMonitorServer(
    private val pin: String,
    private val streamPort: Int = NetworkUtils.DEFAULT_STREAM_PORT,
    private val webPort: Int = NetworkUtils.DEFAULT_WEB_PORT,
    private val onCommand: (MonitorCommand) -> Unit,
    private val onTalkBackAudio: (ByteArray) -> Unit,
    private val onViewerCountChanged: (nativeParents: Int, webViewers: Int) -> Unit
) {

    private val running = AtomicBoolean(false)
    private var streamServerSocket: ServerSocket? = null
    private var webServerSocket: ServerSocket? = null
    private val executor: ExecutorService = Executors.newCachedThreadPool()

    private val nativeClients = CopyOnWriteArrayList<NativeClientSession>()
    private val webAudioQueues = CopyOnWriteArrayList<ArrayBlockingQueue<ByteArray>>()
    private val activeWebStreamers = AtomicInteger(0)

    private val latestJpeg = AtomicReference<ByteArray?>(null)
    private val latestTelemetry = AtomicReference(TelemetryData())
    private val recentAlerts = CopyOnWriteArrayList<AlertEvent>()

    fun hasActiveVideoViewers(): Boolean = nativeClients.isNotEmpty() || activeWebStreamers.get() > 0

    fun hasActiveAudioListeners(): Boolean = nativeClients.isNotEmpty() || webAudioQueues.isNotEmpty()

    private fun notifyViewerCounts() {
        onViewerCountChanged(nativeClients.size, activeWebStreamers.get())
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        executor.execute { runStreamAcceptLoop() }
        executor.execute { runWebAcceptLoop() }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { streamServerSocket?.close() }
        runCatching { webServerSocket?.close() }
        nativeClients.forEach { it.close() }
        nativeClients.clear()
        webAudioQueues.clear()
        activeWebStreamers.set(0)
        notifyViewerCounts()
        executor.shutdownNow()
    }

    fun broadcastVideoFrame(jpegBytes: ByteArray) {
        latestJpeg.set(jpegBytes)
        if (nativeClients.isEmpty()) return
        for (client in nativeClients) {
            client.offerVideo(jpegBytes)
        }
    }

    fun broadcastAudioFrame(pcmBytes: ByteArray) {
        for (client in nativeClients) {
            client.offerAudio(pcmBytes)
        }
        if (webAudioQueues.isNotEmpty()) {
            for (q in webAudioQueues) {
                if (!q.offer(pcmBytes)) {
                    q.poll()
                    q.offer(pcmBytes)
                }
            }
        }
    }

    fun broadcastTelemetry(telemetry: TelemetryData) {
        latestTelemetry.set(telemetry)
        if (nativeClients.isEmpty()) return
        val bytes = telemetry.toJson().toString().toByteArray(StandardCharsets.UTF_8)
        for (client in nativeClients) {
            client.offerControl(Protocol.TYPE_TELEMETRY, bytes)
        }
    }

    fun broadcastAlert(alert: AlertEvent) {
        recentAlerts.add(0, alert)
        while (recentAlerts.size > 50) {
            recentAlerts.removeAt(recentAlerts.lastIndex)
        }
        if (nativeClients.isEmpty()) return
        val bytes = alert.toJson().toString().toByteArray(StandardCharsets.UTF_8)
        for (client in nativeClients) {
            client.offerControl(Protocol.TYPE_ALERT, bytes)
        }
    }

    private fun runStreamAcceptLoop() {
        try {
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(streamPort))
            }
            streamServerSocket = ss
            while (running.get()) {
                val socket = try {
                    ss.accept()
                } catch (_: Exception) {
                    if (!running.get()) break
                    continue
                }
                executor.execute { handleNativeClient(socket) }
            }
        } catch (_: Exception) {
        }
    }

    private fun handleNativeClient(socket: Socket) {
        var session: NativeClientSession? = null
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 15_000

            val input = DataInputStream(BufferedInputStream(socket.getInputStream(), 32 * 1024))
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 64 * 1024))

            val first = Protocol.readPacketOrNull(input) ?: return
            if (first.first != Protocol.TYPE_AUTH_REQ) return
            val reqJson = JSONObject(String(first.second, StandardCharsets.UTF_8))
            val clientPin = reqJson.optString("pin", "")

            if (clientPin != pin) {
                val resp = JSONObject().put("ok", false).put("reason", "Invalid PIN").toString()
                Protocol.writePacket(output, Protocol.TYPE_AUTH_RESP, resp.toByteArray(StandardCharsets.UTF_8))
                return
            }

            val okResp = JSONObject().put("ok", true).put("reason", "Authenticated").toString()
            Protocol.writePacket(output, Protocol.TYPE_AUTH_RESP, okResp.toByteArray(StandardCharsets.UTF_8))

            session = NativeClientSession(socket, output)
            nativeClients.add(session)
            notifyViewerCounts()

            session.offerControl(
                Protocol.TYPE_TELEMETRY,
                latestTelemetry.get().toJson().toString().toByteArray(StandardCharsets.UTF_8)
            )
            latestJpeg.get()?.let { session.offerVideo(it) }

            executor.execute { session.runWriteLoop() }

            socket.soTimeout = 20_000
            while (running.get() && session.isOpen()) {
                val packet = Protocol.readPacketOrNull(input) ?: break
                when (packet.first) {
                    Protocol.TYPE_COMMAND -> {
                        val json = JSONObject(String(packet.second, StandardCharsets.UTF_8))
                        onCommand(MonitorCommand.fromJson(json))
                    }
                    Protocol.TYPE_AUDIO_TALKBACK -> {
                        onTalkBackAudio(packet.second)
                    }
                    Protocol.TYPE_HEARTBEAT -> {
                        session.offerControl(Protocol.TYPE_HEARTBEAT, ByteArray(0))
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            session?.let {
                it.close()
                nativeClients.remove(it)
                notifyViewerCounts()
            } ?: runCatching { socket.close() }
        }
    }

    private inner class NativeClientSession(
        private val socket: Socket,
        private val output: DataOutputStream
    ) {
        private val open = AtomicBoolean(true)
        private val videoQueue = ArrayBlockingQueue<ByteArray>(2)
        private val audioQueue = ArrayBlockingQueue<ByteArray>(12)
        private val controlQueue = ArrayBlockingQueue<Pair<Byte, ByteArray>>(24)
        private val wakeSignal = Object()

        fun isOpen(): Boolean = open.get() && !socket.isClosed

        fun offerVideo(jpeg: ByteArray) {
            if (!isOpen()) return
            while (!videoQueue.offer(jpeg)) {
                videoQueue.poll()
            }
            synchronized(wakeSignal) { wakeSignal.notify() }
        }

        fun offerAudio(pcm: ByteArray) {
            if (!isOpen()) return
            while (!audioQueue.offer(pcm)) {
                audioQueue.poll()
            }
            synchronized(wakeSignal) { wakeSignal.notify() }
        }

        fun offerControl(type: Byte, payload: ByteArray) {
            if (!isOpen()) return
            controlQueue.offer(type to payload)
            synchronized(wakeSignal) { wakeSignal.notify() }
        }

        fun runWriteLoop() {
            try {
                while (running.get() && isOpen()) {
                    var sentAny = false

                    while (true) {
                        val ctrl = controlQueue.poll() ?: break
                        Protocol.writePacket(output, ctrl.first, ctrl.second)
                        sentAny = true
                    }

                    var audioBurst = 0
                    while (audioBurst < 4) {
                        val audio = audioQueue.poll() ?: break
                        Protocol.writePacket(output, Protocol.TYPE_AUDIO_BABY, audio)
                        sentAny = true
                        audioBurst++
                    }

                    val frame = videoQueue.poll()
                    if (frame != null) {
                        Protocol.writePacket(output, Protocol.TYPE_VIDEO_FRAME, frame)
                        sentAny = true
                    }

                    if (!sentAny) {
                        synchronized(wakeSignal) {
                            if (controlQueue.isEmpty() && audioQueue.isEmpty() && videoQueue.isEmpty()) {
                                wakeSignal.wait(250)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                close()
            }
        }

        fun close() {
            if (open.compareAndSet(true, false)) {
                synchronized(wakeSignal) { wakeSignal.notifyAll() }
                runCatching { socket.close() }
            }
        }
    }

    // =========================================================================
    // Embedded HTTP Pro PWA Web Viewer (http://<baby-ip>:8443)
    // =========================================================================

    private fun runWebAcceptLoop() {
        try {
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(webPort))
            }
            webServerSocket = ss
            while (running.get()) {
                val socket = try {
                    ss.accept()
                } catch (_: Exception) {
                    if (!running.get()) break
                    continue
                }
                executor.execute { handleWebClient(socket) }
            }
        } catch (_: Exception) {
        }
    }

    private fun handleWebClient(socket: Socket) {
        try {
            socket.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val out = BufferedOutputStream(socket.getOutputStream(), 32 * 1024)

            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val fullPath = parts[1]

            var contentLength = 0
            while (true) {
                val header = reader.readLine() ?: break
                if (header.isEmpty()) break
                if (header.lowercase().startsWith("content-length:")) {
                    contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val pathOnly = fullPath.substringBefore("?")
            val queryParams = parseQuery(fullPath.substringAfter("?", ""))
            val reqPin = queryParams["pin"] ?: ""

            when {
                pathOnly == "/" || pathOnly == "/index.html" -> {
                    sendHttpResponse(out, "200 OK", "text/html; charset=utf-8", buildWebViewerHtml())
                }
                pathOnly == "/manifest.json" -> {
                    sendHttpResponse(out, "200 OK", "application/manifest+json", buildManifestJson())
                }
                pathOnly == "/icon.svg" -> {
                    sendHttpResponse(out, "200 OK", "image/svg+xml", buildIconSvg())
                }
                reqPin != pin -> {
                    sendHttpResponse(out, "401 Unauthorized", "application/json", """{"error":"Invalid PIN"}""")
                }
                pathOnly == "/api/status" -> {
                    val root = JSONObject().apply {
                        put("telemetry", latestTelemetry.get().toJson())
                        val alertsArr = JSONArray()
                        recentAlerts.take(25).forEach { alertsArr.put(it.toJson()) }
                        put("alerts", alertsArr)
                    }
                    sendHttpResponse(out, "200 OK", "application/json", root.toString())
                }
                pathOnly == "/api/command" && method == "POST" -> {
                    val bodyChars = CharArray(contentLength.coerceIn(0, 4096))
                    var readTotal = 0
                    while (readTotal < bodyChars.size) {
                        val r = reader.read(bodyChars, readTotal, bodyChars.size - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    val body = String(bodyChars, 0, readTotal)
                    runCatching {
                        val cmd = MonitorCommand.fromJson(JSONObject(body))
                        onCommand(cmd)
                    }
                    sendHttpResponse(out, "200 OK", "application/json", """{"ok":true}""")
                }
                pathOnly == "/snapshot.jpg" -> {
                    val frame = latestJpeg.get()
                    if (frame != null) {
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: image/jpeg\r\n")
                            append("Content-Disposition: attachment; filename=\"babymonitor-snapshot.jpg\"\r\n")
                            append("Cache-Control: no-store, no-cache, must-revalidate, max-age=0\r\n")
                            append("Content-Length: ${frame.size}\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
                        out.write(frame)
                        out.flush()
                    } else {
                        sendHttpResponse(out, "503 Service Unavailable", "text/plain", "No frame ready")
                    }
                }
                pathOnly == "/stream.mjpg" -> {
                    socket.soTimeout = 0
                    streamMjpeg(out)
                }
                pathOnly == "/audio.wav" -> {
                    socket.soTimeout = 0
                    streamLiveWavAudio(out)
                }
                else -> {
                    sendHttpResponse(out, "404 Not Found", "text/plain", "Not Found")
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun streamMjpeg(out: OutputStream) {
        activeWebStreamers.incrementAndGet()
        notifyViewerCounts()
        try {
            val boundary = "babymonitorframe"
            val header = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Cache-Control: no-store, no-cache, must-revalidate, max-age=0\r\n")
                append("Pragma: no-cache\r\n")
                append("Expires: 0\r\n")
                append("Connection: close\r\n")
                append("Content-Type: multipart/x-mixed-replace; boundary=$boundary\r\n\r\n")
            }
            out.write(header.toByteArray(StandardCharsets.US_ASCII))
            out.flush()

            var lastSentRef: ByteArray? = null
            while (running.get()) {
                val frame = latestJpeg.get()
                if (frame != null && frame !== lastSentRef) {
                    lastSentRef = frame
                    val partHeader = "--$boundary\r\nContent-Type: image/jpeg\r\nContent-Length: ${frame.size}\r\n\r\n"
                    out.write(partHeader.toByteArray(StandardCharsets.US_ASCII))
                    out.write(frame)
                    out.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
                    out.flush()
                } else {
                    Thread.sleep(40)
                }
            }
        } finally {
            activeWebStreamers.decrementAndGet()
            notifyViewerCounts()
        }
    }

    private fun streamLiveWavAudio(out: OutputStream) {
        val queue = ArrayBlockingQueue<ByteArray>(24)
        webAudioQueues.add(queue)
        try {
            val header = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: audio/wav\r\n")
                append("Cache-Control: no-store, no-cache, max-age=0\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(header.toByteArray(StandardCharsets.US_ASCII))
            out.write(buildStreamingWavHeader(16_000, 1, 16))
            out.flush()

            while (running.get()) {
                val pcm = queue.poll(500, TimeUnit.MILLISECONDS)
                if (pcm != null) {
                    out.write(pcm)
                    out.flush()
                }
            }
        } finally {
            webAudioQueues.remove(queue)
        }
    }

    private fun buildStreamingWavHeader(sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val maxDataSize = 0x7FFFF000
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(StandardCharsets.US_ASCII))
            putInt(maxDataSize + 36)
            put("WAVE".toByteArray(StandardCharsets.US_ASCII))
            put("fmt ".toByteArray(StandardCharsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(StandardCharsets.US_ASCII))
            putInt(maxDataSize)
        }.array()
    }

    private fun sendHttpResponse(out: OutputStream, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate, max-age=0\r\n")
            append("Pragma: no-cache\r\n")
            append("Expires: 0\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null else {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun buildManifestJson(): String = """
{
  "name": "Baby Monitor Pro",
  "short_name": "Baby Monitor",
  "start_url": "/",
  "display": "standalone",
  "background_color": "#090E1A",
  "theme_color": "#090E1A",
  "icons": [
    {
      "src": "/icon.svg",
      "sizes": "any",
      "type": "image/svg+xml"
    }
  ]
}
""".trimIndent()

    private fun buildIconSvg(): String = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <rect width="108" height="108" rx="24" fill="#0E172E"/>
  <circle cx="54" cy="54" r="34" fill="#18294F" stroke="#38BDF8" stroke-width="3.5"/>
  <path fill="#FBBF24" d="M61 36c-8.5 0-15 6.8-15 15.2S52.5 66.5 61 66.5c2.7 0 5.1-.7 7.2-1.9-2.9 4.2-7.8 6.9-13.3 6.9-9 0-16.2-7.2-16.2-16.2S45.9 39 54.9 39c2.2 0 4.3.5 6.1 1.3z"/>
  <circle cx="72" cy="36" r="3.5" fill="#34D399"/>
</svg>
""".trimIndent()

    private fun buildWebViewerHtml(): String = """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<meta http-equiv="Cache-Control" content="no-store, no-cache, must-revalidate" />
<meta http-equiv="Pragma" content="no-cache" />
<meta name="theme-color" content="#090E1A" />
<meta name="mobile-web-app-capable" content="yes" />
<link rel="manifest" href="/manifest.json" />
<link rel="icon" type="image/svg+xml" href="/icon.svg" />
<title>Baby Monitor Pro</title>
<style>
  :root{--bg:#090E1A;--card:#131B2E;--border:#243356;--text:#F1F5F9;--muted:#94A3B8;--accent:#38BDF8;--amber:#FBBF24;--ok:#34D399;--alert:#FB7185;}
  *{box-sizing:border-box;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;-webkit-tap-highlight-color:transparent;}
  body{margin:0;background:var(--bg);color:var(--text);min-height:100vh;display:flex;flex-direction:column;align-items:center;padding:12px;}
  .wrap{width:100%;max-width:780px;}
  .header{display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;gap:8px;}
  .title{font-size:18px;font-weight:800;display:flex;align-items:center;gap:8px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}
  .badge{font-size:11.5px;padding:4px 10px;border-radius:999px;background:#132A24;color:var(--ok);border:1px solid #1E5A47;font-weight:700;white-space:nowrap;}
  .badge.warn{background:#3A1320;color:var(--alert);border-color:var(--alert);}
  .banner{background:#3A1320;border:1px solid var(--alert);color:#FFE4E6;border-radius:14px;padding:10px 12px;margin-bottom:10px;font-size:12.5px;line-height:1.45;}
  .card{background:var(--card);border:1px solid var(--border);border-radius:18px;padding:13px;margin-bottom:12px;}
  .video-box{width:100%;background:#040710;border-radius:14px;overflow:hidden;position:relative;display:flex;align-items:center;justify-content:center;max-height:58vh;min-height:240px;}
  .video-box img{max-width:100%;max-height:58vh;width:auto;height:auto;object-fit:contain;transition:transform 0.2s ease;}
  .zoom-tag{position:absolute;top:10px;right:10px;background:rgba(9,14,26,0.78);border:1px solid var(--border);color:var(--text);padding:4px 9px;border-radius:999px;font-size:11px;font-weight:700;cursor:pointer;}
  .hud{display:flex;flex-wrap:wrap;gap:6px;margin-top:10px;}
  .pill{background:#0E162A;border:1px solid var(--border);padding:5px 10px;border-radius:10px;font-size:12px;color:var(--muted);}
  .pill b{color:var(--text);}
  .meter{height:6px;background:#1A2540;border-radius:99px;overflow:hidden;margin-top:10px;}
  .meter-fill{height:100%;width:10%;background:var(--ok);transition:width 0.18s ease,background 0.18s ease;}
  .controls{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin-top:11px;}
  @media (min-width:560px){.controls{grid-template-columns:repeat(3,minmax(0,1fr));}}
  button,select,input{border-radius:12px;border:1px solid var(--border);background:#0E162A;color:var(--text);padding:10px 10px;font-size:13px;width:100%;}
  button{cursor:pointer;font-weight:600;transition:0.15s;}
  button.active{background:#16334E;border-color:var(--accent);color:#E0F2FE;}
  button.ok{background:#123328;border-color:var(--ok);color:#D1FAE5;}
  button.primary{background:var(--accent);color:#082032;border:none;font-weight:800;}
  .care-row{display:grid;grid-template-columns:repeat(4,1fr);gap:7px;margin-bottom:10px;}
  .login{max-width:360px;margin:48px auto;text-align:center;}
  .login input{text-align:center;font-size:22px;letter-spacing:6px;margin:14px 0;}
  .alerts{max-height:190px;overflow:auto;font-size:12.5px;}
  .alert-item{padding:7px 0;border-bottom:1px solid #1E293B;display:flex;justify-content:space-between;gap:8px;color:var(--muted);}
  .hidden{display:none;}
</style>
</head>
<body>
<div class="wrap">
  <div id="loginBox" class="card login">
    <div style="font-size:36px;margin-bottom:4px;">🌙</div>
    <h2 style="margin:0 0 6px;">Baby Monitor Pro</h2>
    <p style="color:var(--muted);font-size:13.5px;margin:0;">Enter the 6-digit Pairing PIN shown on the Baby Unit.</p>
    <input id="pinInput" type="password" inputmode="numeric" maxlength="6" placeholder="••••••" />
    <button class="primary" onclick="connect()">Connect Live</button>
    <p id="err" style="color:var(--alert);font-size:13px;min-height:18px;"></p>
  </div>

  <div id="viewer" class="hidden">
    <div class="header">
      <div class="title">🌙 <span id="devName">Baby Nursery</span></div>
      <div class="badge" id="sleepBadge">CONNECTING</div>
    </div>

    <div id="offlineBanner" class="banner hidden">
      <b>Connection paused — reconnecting...</b><br/>
      Keep the Baby Unit app open (use its <b>Dim</b> button instead of locking with the Power button) and confirm both phones are on the same Wi-Fi.
    </div>

    <div class="card">
      <div class="video-box" onclick="cycleZoom()">
        <img id="streamImg" alt="Live Nursery Video" />
        <div class="zoom-tag" id="zoomTag">1x</div>
      </div>

      <div class="meter"><div id="soundBar" class="meter-fill"></div></div>

      <div class="hud">
        <div class="pill">Bat: <b id="bat">--%</b></div>
        <div class="pill" style="cursor:pointer" onclick="toggleUnit()">Temp: <b id="temp">--</b></div>
        <div class="pill">Sound: <b id="sound">-- dB</b></div>
        <div class="pill">Move: <b id="motion">--%</b></div>
        <div class="pill">Vision: <b id="nvLabel">--</b></div>
        <div class="pill">FPS: <b id="fps">--</b></div>
      </div>

      <audio id="liveAudio" style="display:none"></audio>

      <div class="controls">
        <button id="btnAudio" onclick="toggleAudio()">🔊 Listen Live</button>
        <button id="btnChime" onclick="toggleChime()">🔔 Alert Chime</button>
        <button id="btnNv" onclick="cycleNightVision()">🌙 Night Vision</button>
        <button id="btnAutoNv" onclick="toggleAutoNv()">✨ Auto Night</button>
        <button id="btnTorch" onclick="sendCmd('toggle_torch')">🔦 Flashlight</button>
        <button id="btnGlow" onclick="sendCmd('toggle_nightlight')">💡 Nightlight</button>
        <button id="btnFlip" onclick="sendCmd('flip_camera')">🔄 Flip Cam</button>
        <button id="btnWake" onclick="toggleWakeLock()">📱 Keep Awake</button>
        <button onclick="downloadSnapshot()">📸 Snapshot</button>
        <select id="powerSel" onchange="sendCmd('set_power_profile', this.value)">
          <option value="ECO">Eco Overnight</option>
          <option value="BALANCED">Balanced</option>
          <option value="HD_PRO">HD Pro</option>
        </select>
        <select id="lullabySel" onchange="setLullaby(this.value)">
          <option value="NONE">Lullaby: Off</option>
          <option value="WHITE_NOISE">White Noise</option>
          <option value="PINK_RAIN">Gentle Rain</option>
          <option value="OCEAN_WAVES">Ocean Shush</option>
          <option value="WOMB_HEARTBEAT">Womb Heartbeat</option>
          <option value="TWINKLE">Twinkle Star</option>
          <option value="BRAHMS">Brahms' Lullaby</option>
        </select>
        <button onclick="reconnectStream()">↻ Refresh Feed</button>
      </div>
    </div>

    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;">
        <div style="font-weight:700;font-size:14px;">Care Log</div>
        <div id="careSummary" style="font-size:11.5px;color:var(--muted);"></div>
      </div>
      <div class="care-row">
        <button onclick="logCare('Feed')">🍼 Feed</button>
        <button onclick="logCare('Diaper')">🧷 Diaper</button>
        <button onclick="logCare('Nap')">😴 Nap</button>
        <button onclick="logCare('Meds')">💊 Meds</button>
      </div>
      <div id="careList" class="alerts"></div>
    </div>

    <div class="card">
      <div style="font-weight:700;font-size:14px;margin-bottom:8px;">Recent Alerts</div>
      <div id="alertList" class="alerts"><div style="color:var(--muted)">No recent alerts.</div></div>
    </div>
  </div>
</div>

<script>
let PIN = '';
let state = {};
let useF = localStorage.getItem('bm_useF') === '1';
let audioPlaying = false;
let chimeEnabled = localStorage.getItem('bm_chime') !== '0';
let zoomLevels = [1, 1.5, 2, 3];
let zoomIdx = 0;
let wakeLock = null;
let failCount = 0;
let wasOffline = false;
let lastAlertId = 0;
let pollTimer = null;
const nvOrder = ['OFF','IR_MONO','COLOR_NIGHT','GREEN_NVG'];

window.addEventListener('DOMContentLoaded', () => {
  renderCare();
  updateChimeBtn();
  const params = new URLSearchParams(window.location.search);
  const urlPin = params.get('pin');
  const savedPin = localStorage.getItem('bm_pin') || '';
  if (urlPin) {
    document.getElementById('pinInput').value = urlPin;
    connect(urlPin, true);
  } else if (savedPin) {
    document.getElementById('pinInput').value = savedPin;
    connect(savedPin, true);
  }
});

async function connect(overridePin, silent) {
  PIN = (overridePin || document.getElementById('pinInput').value || '').trim();
  if (!PIN) return;
  try {
    const r = await fetch('/api/status?pin=' + encodeURIComponent(PIN) + '&_t=' + Date.now(), { cache: 'no-store' });
    if (!r.ok) {
      if (!silent) document.getElementById('err').textContent = 'Incorrect PIN. Check Baby Unit screen.';
      return;
    }
    localStorage.setItem('bm_pin', PIN);
    if (window.location.search.includes('pin=')) {
      try { history.replaceState(null, '', '/'); } catch(e) {}
    }
    document.getElementById('loginBox').classList.add('hidden');
    document.getElementById('viewer').classList.remove('hidden');
    reconnectStream();
    if (pollTimer) clearInterval(pollTimer);
    pollStatus();
    pollTimer = setInterval(pollStatus, 1400);
  } catch(e) {
    if (!silent) document.getElementById('err').textContent = 'Baby Unit unreachable on Wi-Fi.';
  }
}

function reconnectStream() {
  document.getElementById('streamImg').src = '/stream.mjpg?pin=' + encodeURIComponent(PIN) + '&_t=' + Date.now();
}

function cycleZoom() {
  zoomIdx = (zoomIdx + 1) % zoomLevels.length;
  const z = zoomLevels[zoomIdx];
  document.getElementById('streamImg').style.transform = 'scale(' + z + ')';
  document.getElementById('zoomTag').textContent = z + 'x';
}

function toggleUnit() {
  useF = !useF;
  localStorage.setItem('bm_useF', useF ? '1' : '0');
  pollStatus();
}

function updateChimeBtn() {
  const b = document.getElementById('btnChime');
  b.className = chimeEnabled ? 'active' : '';
  b.textContent = chimeEnabled ? '🔔 Chime: On' : '🔕 Chime: Off';
}

function toggleChime() {
  chimeEnabled = !chimeEnabled;
  localStorage.setItem('bm_chime', chimeEnabled ? '1' : '0');
  updateChimeBtn();
  if (chimeEnabled) playAlertTone();
}

function playAlertTone() {
  try {
    const ctx = new (window.AudioContext || window.webkitAudioContext)();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.setValueAtTime(784, ctx.currentTime);
    osc.frequency.setValueAtTime(1046, ctx.currentTime + 0.14);
    gain.gain.setValueAtTime(0.18, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.42);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.44);
  } catch(e) {}
}

async function toggleWakeLock() {
  const btn = document.getElementById('btnWake');
  if (wakeLock) {
    try { await wakeLock.release(); } catch(e) {}
    wakeLock = null;
    btn.className = '';
    btn.textContent = '📱 Keep Awake';
    return;
  }
  if ('wakeLock' in navigator) {
    try {
      wakeLock = await navigator.wakeLock.request('screen');
      btn.className = 'ok';
      btn.textContent = '📱 Awake: On';
      wakeLock.addEventListener('release', () => {
        wakeLock = null;
        btn.className = '';
        btn.textContent = '📱 Keep Awake';
      });
    } catch(e) {}
  }
}

function toggleAudio() {
  const el = document.getElementById('liveAudio');
  const btn = document.getElementById('btnAudio');
  if (!audioPlaying) {
    el.src = '/audio.wav?pin=' + encodeURIComponent(PIN) + '&_t=' + Date.now();
    el.play().catch(()=>{});
    audioPlaying = true;
    btn.className = 'ok';
    btn.textContent = '🔇 Mute Audio';
  } else {
    el.pause();
    el.removeAttribute('src');
    audioPlaying = false;
    btn.className = '';
    btn.textContent = '🔊 Listen Live';
  }
}

function downloadSnapshot() {
  window.open('/snapshot.jpg?pin=' + encodeURIComponent(PIN) + '&_t=' + Date.now(), '_blank');
}

function fmtDur(sec) {
  const m = Math.floor((sec||0)/60), h = Math.floor(m/60);
  return h > 0 ? h + 'h ' + (m%60) + 'm' : m + 'm';
}

function logCare(type) {
  const items = JSON.parse(localStorage.getItem('bm_care') || '[]');
  items.unshift({ type, ts: Date.now() });
  localStorage.setItem('bm_care', JSON.stringify(items.slice(0, 25)));
  renderCare();
}

function renderCare() {
  const items = JSON.parse(localStorage.getItem('bm_care') || '[]');
  const lastFeed = items.find(i => i.type === 'Feed');
  document.getElementById('careSummary').textContent = lastFeed
    ? 'Last Fed: ' + fmtDur((Date.now() - lastFeed.ts) / 1000) + ' ago'
    : 'Tap to log';
  const el = document.getElementById('careList');
  if (!items.length) {
    el.innerHTML = '<div style="color:var(--muted)">No entries logged yet.</div>';
  } else {
    el.innerHTML = items.slice(0, 8).map(i =>
      '<div class="alert-item"><span><b>' + i.type + '</b></span><span>' + new Date(i.ts).toLocaleTimeString() + '</span></div>'
    ).join('');
  }
}

async function pollStatus() {
  try {
    const r = await fetch('/api/status?pin=' + encodeURIComponent(PIN) + '&_t=' + Date.now(), { cache: 'no-store' });
    if (!r.ok) { failCount++; throw new Error('status'); }
    const data = await r.json();
    failCount = 0;
    document.getElementById('offlineBanner').classList.add('hidden');
    if (wasOffline) {
      wasOffline = false;
      reconnectStream();
    }

    const t = data.telemetry || {};
    state = t;
    document.getElementById('devName').textContent = t.deviceName || 'Baby Nursery';
    document.getElementById('bat').textContent = (t.batteryPercent ?? '--') + '%' + (t.isCharging ? ' ⚡' : '');
    const tc = t.temperatureCelsius ?? 22;
    document.getElementById('temp').textContent = useF ? ((tc*9/5+32).toFixed(1) + '°F') : (tc.toFixed(1) + '°C');
    const db = Math.round(t.soundLevelDb ?? 24);
    document.getElementById('sound').textContent = db + ' dB' + (t.isCrying ? ' 😢' : '');
    document.getElementById('motion').textContent = Math.round(t.motionScore ?? 0) + '%';
    document.getElementById('nvLabel').textContent = t.nightVisionMode || 'OFF';
    document.getElementById('fps').textContent = (t.fps ?? 0) + (t.thermalThrottled ? ' Eco' : '');

    const pct = Math.max(4, Math.min(100, ((db - 20) / 68) * 100));
    const bar = document.getElementById('soundBar');
    bar.style.width = pct + '%';
    bar.style.background = t.isCrying || db >= 58 ? 'var(--alert)' : (db >= 45 ? 'var(--amber)' : 'var(--ok)');

    const sb = document.getElementById('sleepBadge');
    sb.className = t.isCrying ? 'badge warn' : 'badge';
    sb.textContent = (t.sleepState || 'ASLEEP') + ' • ' + fmtDur(t.sleepStateDurationSec);

    document.getElementById('btnNv').className = t.nightVisionMode !== 'OFF' ? 'ok' : '';
    document.getElementById('btnAutoNv').className = t.autoNightVision ? 'active' : '';
    document.getElementById('btnTorch').className = t.torchEnabled ? 'active' : '';
    document.getElementById('btnGlow').className = t.screenNightlightEnabled ? 'active' : '';
    document.getElementById('lullabySel').value = t.activeLullaby || 'NONE';
    document.getElementById('powerSel').value = t.powerProfile || 'BALANCED';

    const alerts = data.alerts || [];
    if (alerts.length && alerts[0].id !== lastAlertId) {
      if (lastAlertId !== 0 && chimeEnabled) playAlertTone();
      lastAlertId = alerts[0].id;
    }
    const list = document.getElementById('alertList');
    if (!alerts.length) {
      list.innerHTML = '<div style="color:var(--muted)">No recent alerts.</div>';
    } else {
      list.innerHTML = alerts.map(a => {
        const dt = new Date(a.timestampMs).toLocaleTimeString();
        return '<div class="alert-item"><span><b style="color:var(--amber)">' + a.type + '</b> — ' + a.message + '</span><span>' + dt + '</span></div>';
      }).join('');
    }
  } catch(e) {
    failCount++;
    if (failCount >= 2) {
      wasOffline = true;
      document.getElementById('offlineBanner').classList.remove('hidden');
      const sb = document.getElementById('sleepBadge');
      sb.className = 'badge warn';
      sb.textContent = 'OFFLINE';
    }
  }
}

async function sendCmd(action, value='', floatValue=0, intValue=0) {
  await fetch('/api/command?pin=' + encodeURIComponent(PIN) + '&_t=' + Date.now(), {
    method:'POST',
    headers:{'Content-Type':'application/json'},
    body:JSON.stringify({action, value, floatValue, intValue})
  });
  setTimeout(pollStatus, 250);
}

function cycleNightVision() {
  const cur = nvOrder.indexOf(state.nightVisionMode || 'OFF');
  const next = nvOrder[(cur + 1) % nvOrder.length];
  sendCmd('set_night_vision', next);
}

function toggleAutoNv() {
  sendCmd('set_auto_night', (!state.autoNightVision).toString());
}

function setLullaby(val) {
  sendCmd('play_lullaby', val, 0, 30);
}
</script>
</body>
</html>
""".trimIndent()
}
