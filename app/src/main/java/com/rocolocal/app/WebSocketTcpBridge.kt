package com.rocolocal.app

import android.util.Base64
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A loopback-only WebSocket to TCP relay for Ruffle's socketProxy feature.
 *
 * It accepts binary WebSocket frames only from the official Roco origins and connects only to
 * dir.17roco.qq.com, stat.17roco.qq.com and zoneN.17roco.qq.com on port 443. Packet contents are
 * never parsed, stored or logged.
 */
class WebSocketTcpBridge : Closeable {
    private val running = AtomicBoolean(false)
    private val sessions = ConcurrentHashMap.newKeySet<Session>()
    private val workers = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "roco-socket").apply { isDaemon = true }
    }
    private val random = SecureRandom()
    private var server: ServerSocket? = null

    val token: String = ByteArray(16).also(random::nextBytes)
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    @Volatile var port: Int = 0
        private set

    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return port != 0
        return try {
            val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            server = socket
            port = socket.localPort
            workers.execute(::acceptLoop)
            SafeLog.add("bridge", "loopback ready on 127.0.0.1:$port")
            true
        } catch (error: Exception) {
            running.set(false)
            SafeLog.add("bridge", "start failed: ${error.javaClass.simpleName}")
            false
        }
    }

    override fun close() {
        if (!running.compareAndSet(true, false)) return
        runCatching { server?.close() }
        sessions.toList().forEach(Session::close)
        sessions.clear()
        workers.shutdownNow()
        SafeLog.add("bridge", "closed")
    }

    private fun acceptLoop() {
        val localServer = server ?: return
        while (running.get()) {
            try {
                val client = localServer.accept()
                workers.execute { handleClient(client) }
            } catch (error: SocketException) {
                if (running.get()) SafeLog.add("bridge", "accept failed: SocketException")
            } catch (error: Exception) {
                SafeLog.add("bridge", "accept failed: ${error.javaClass.simpleName}")
            }
        }
    }

    private fun handleClient(client: Socket) {
        var tcp: Socket? = null
        try {
            client.soTimeout = HANDSHAKE_TIMEOUT_MS
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()
            val head = readHttpHead(input)
            val request = parseRequestLine(head.requestLine)
            val headers = head.headers
            val origin = headers["origin"]
            if (request.method != "GET" || origin !in allowedOrigins ||
                headers["upgrade"]?.lowercase() != "websocket" ||
                headers["sec-websocket-version"] != "13"
            ) {
                reject(output, "400 Bad Request")
                return
            }

            val expectedHost = "127.0.0.1:$port"
            if (headers["host"] != expectedHost) {
                reject(output, "403 Forbidden")
                return
            }

            val path = request.target.substringBefore('?')
            val query = request.target.substringAfter('?', "")
            if (path != "/ws/$token") {
                reject(output, "404 Not Found")
                return
            }

            val queryMap = parseQuery(query)
            val host = queryMap["host"].orEmpty()
            val targetPort = queryMap["port"]?.toIntOrNull() ?: -1
            val target = SocketTarget(host, targetPort)
            if (!GameSocketPolicy.isAllowed(target)) {
                reject(output, "403 Forbidden")
                return
            }

            val address = InetAddress.getAllByName(host)
                .firstOrNull(GameSocketPolicy::isPublicAddress)
            if (address == null) {
                reject(output, "403 Forbidden")
                SafeLog.add("socket", "blocked non-public resolution for ${targetCategory(host)}")
                return
            }

            val websocketKey = headers["sec-websocket-key"]
            if (websocketKey.isNullOrBlank()) {
                reject(output, "400 Bad Request")
                return
            }

            tcp = Socket().apply {
                tcpNoDelay = true
                connect(InetSocketAddress(address, targetPort), TCP_CONNECT_TIMEOUT_MS)
            }

            val accept = Base64.encodeToString(
                MessageDigest.getInstance("SHA-1")
                    .digest((websocketKey + WEBSOCKET_GUID).toByteArray(StandardCharsets.US_ASCII)),
                Base64.NO_WRAP,
            )
            output.write(
                ("HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Accept: $accept\r\n\r\n").toByteArray(StandardCharsets.US_ASCII),
            )
            output.flush()
            client.soTimeout = 0

            val session = Session(client, input, output, tcp)
            sessions.add(session)
            SafeLog.add("socket", "connected ${targetCategory(host)}:443")
            workers.execute(session::pumpTcpToWebSocket)
            session.pumpWebSocketToTcp()
        } catch (error: Exception) {
            SafeLog.add("socket", "bridge error: ${error.javaClass.simpleName}")
            runCatching { tcp?.close() }
            runCatching { client.close() }
        }
    }

    private inner class Session(
        private val client: Socket,
        private val websocketInput: InputStream,
        private val websocketOutput: OutputStream,
        private val tcp: Socket,
    ) : Closeable {
        private val closed = AtomicBoolean(false)
        private val websocketWriteLock = Any()
        private val tcpWriteLock = Any()

        fun pumpWebSocketToTcp() {
            try {
                while (!closed.get()) {
                    val frame = readFrame(websocketInput) ?: break
                    when (frame.opcode) {
                        OPCODE_BINARY, OPCODE_CONTINUATION -> synchronized(tcpWriteLock) {
                            tcp.getOutputStream().write(frame.payload)
                            tcp.getOutputStream().flush()
                        }
                        OPCODE_CLOSE -> {
                            runCatching { sendFrame(OPCODE_CLOSE, closePayload()) }
                            break
                        }
                        OPCODE_PING -> runCatching { sendFrame(OPCODE_PONG, frame.payload) }
                        OPCODE_PONG -> Unit
                    }
                }
            } catch (error: EOFException) {
                // Normal clean-up when either endpoint disappears.
            } catch (error: Exception) {
                if (!closed.get()) SafeLog.add("socket", "ws ended: ${error.javaClass.simpleName}")
            } finally {
                close()
            }
        }

        fun pumpTcpToWebSocket() {
            val buffer = ByteArray(TCP_BUFFER_SIZE)
            try {
                val input = tcp.getInputStream()
                while (!closed.get()) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) sendFrame(OPCODE_BINARY, buffer.copyOf(count))
                }
            } catch (error: Exception) {
                if (!closed.get()) SafeLog.add("socket", "tcp ended: ${error.javaClass.simpleName}")
            } finally {
                runCatching { sendFrame(OPCODE_CLOSE, closePayload()) }
                close()
            }
        }

        private fun sendFrame(opcode: Int, payload: ByteArray) {
            synchronized(websocketWriteLock) {
                val output = websocketOutput
                output.write(0x80 or (opcode and 0x0f))
                when {
                    payload.size <= 125 -> output.write(payload.size)
                    payload.size <= 0xffff -> {
                        output.write(126)
                        output.write((payload.size ushr 8) and 0xff)
                        output.write(payload.size and 0xff)
                    }
                    else -> {
                        output.write(127)
                        var length = payload.size.toLong()
                        val encoded = ByteArray(8)
                        for (index in 7 downTo 0) {
                            encoded[index] = (length and 0xff).toByte()
                            length = length ushr 8
                        }
                        output.write(encoded)
                    }
                }
                if (payload.isNotEmpty()) output.write(payload)
                output.flush()
            }
        }

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            sessions.remove(this)
            runCatching { tcp.close() }
            runCatching { client.close() }
        }
    }

    private data class HttpHead(val requestLine: String, val headers: Map<String, String>)
    private data class ParsedRequest(val method: String, val target: String)
    private data class WsFrame(val fin: Boolean, val opcode: Int, val payload: ByteArray)

    private fun readHttpHead(input: InputStream): HttpHead {
        var total = 0
        val requestLine = readHttpLine(input, MAX_HEADER_LINE).also { total += it.length }
        val headers = linkedMapOf<String, String>()
        while (true) {
            val line = readHttpLine(input, MAX_HEADER_LINE).also { total += it.length }
            if (total > MAX_HEADER_BYTES) throw IllegalArgumentException("headers too large")
            if (line.isEmpty()) break
            val separator = line.indexOf(':')
            if (separator <= 0) continue
            val name = line.substring(0, separator).trim().lowercase()
            val value = line.substring(separator + 1).trim()
            headers[name] = value
        }
        return HttpHead(requestLine, headers)
    }

    private fun readHttpLine(input: InputStream, limit: Int): String {
        val output = ByteArrayOutputStream()
        var previous = -1
        while (output.size() <= limit) {
            val current = input.read()
            if (current < 0) {
                if (output.size() == 0) throw EOFException("empty HTTP request")
                throw EOFException("truncated HTTP request")
            }
            if (previous == '\r'.code && current == '\n'.code) {
                val bytes = output.toByteArray()
                return String(bytes, 0, bytes.size - 1, StandardCharsets.US_ASCII)
            }
            output.write(current)
            previous = current
        }
        throw IllegalArgumentException("HTTP line too long")
    }

    private fun parseRequestLine(line: String): ParsedRequest {
        val parts = line.split(' ', limit = 3)
        if (parts.size < 2) throw IllegalArgumentException("bad request line")
        return ParsedRequest(parts[0], parts[1])
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { item ->
            val separator = item.indexOf('=')
            if (separator <= 0) null
            else {
                val name = URLDecoder.decode(item.substring(0, separator), "UTF-8")
                val value = URLDecoder.decode(item.substring(separator + 1), "UTF-8")
                name to value
            }
        }.toMap()
    }

    private fun reject(output: OutputStream, status: String) {
        runCatching {
            output.write(
                ("HTTP/1.1 $status\r\nConnection: close\r\nContent-Length: 0\r\n\r\n")
                    .toByteArray(StandardCharsets.US_ASCII),
            )
            output.flush()
        }
    }

    private fun readFrame(input: InputStream): WsFrame? {
        val first = input.read()
        if (first < 0) return null
        val second = input.read()
        if (second < 0) throw EOFException("truncated frame")
        val fin = (first and 0x80) != 0
        val reserved = first and 0x70
        val opcode = first and 0x0f
        val masked = (second and 0x80) != 0
        if (reserved != 0 || !masked) throw IllegalArgumentException("invalid WebSocket frame")

        var length = (second and 0x7f).toLong()
        if (length == 126L) {
            length = ((input.readUnsignedByte() shl 8) or input.readUnsignedByte()).toLong()
        } else if (length == 127L) {
            length = 0
            repeat(8) { length = (length shl 8) or input.readUnsignedByte().toLong() }
        }
        if (length < 0 || length > MAX_FRAME_BYTES) {
            throw IllegalArgumentException("WebSocket frame too large")
        }

        val mask = ByteArray(4)
        readFully(input, mask)
        val payload = ByteArray(length.toInt())
        readFully(input, payload)
        for (index in payload.indices) {
            payload[index] = (payload[index].toInt() xor mask[index and 3].toInt()).toByte()
        }
        return WsFrame(fin, opcode, payload)
    }

    private fun readFully(input: InputStream, target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val count = input.read(target, offset, target.size - offset)
            if (count < 0) throw EOFException("truncated frame payload")
            offset += count
        }
    }

    private fun InputStream.readUnsignedByte(): Int {
        val value = read()
        if (value < 0) throw EOFException("truncated frame length")
        return value
    }

    private fun closePayload(): ByteArray = byteArrayOf(0x03, 0xe8.toByte())

    private fun targetCategory(host: String): String = when {
        host == "dir.17roco.qq.com" -> "directory"
        host == "stat.17roco.qq.com" -> "statistics"
        host.startsWith("zone") -> "game-zone"
        else -> "rejected"
    }

    companion object {
        private const val WEBSOCKET_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val HANDSHAKE_TIMEOUT_MS = 10_000
        private const val TCP_CONNECT_TIMEOUT_MS = 10_000
        private const val MAX_HEADER_LINE = 8_192
        private const val MAX_HEADER_BYTES = 32_768
        private const val MAX_FRAME_BYTES = 4L * 1024L * 1024L
        private const val TCP_BUFFER_SIZE = 16 * 1024
        private const val OPCODE_CONTINUATION = 0x0
        private const val OPCODE_CLOSE = 0x8
        private const val OPCODE_PING = 0x9
        private const val OPCODE_PONG = 0xa
        private const val OPCODE_BINARY = 0x2
        private val allowedOrigins = setOf(
            "https://17roco.qq.com",
            "https://web2.17roco.qq.com",
        )
    }
}
