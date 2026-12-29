package com.babymonitor.app.network

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException

object Protocol {
    const val TYPE_AUTH_REQ: Byte = 1
    const val TYPE_AUTH_RESP: Byte = 2
    const val TYPE_VIDEO_FRAME: Byte = 3
    const val TYPE_AUDIO_BABY: Byte = 4
    const val TYPE_AUDIO_TALKBACK: Byte = 5
    const val TYPE_TELEMETRY: Byte = 6
    const val TYPE_ALERT: Byte = 7
    const val TYPE_COMMAND: Byte = 8
    const val TYPE_HEARTBEAT: Byte = 9

    const val MAX_PACKET_SIZE = 2 * 1024 * 1024 // 2 MB safety cap

    @Throws(IOException::class)
    fun writePacket(out: DataOutputStream, type: Byte, payload: ByteArray) {
        out.writeByte(type.toInt())
        out.writeInt(payload.size)
        if (payload.isNotEmpty()) {
            out.write(payload)
        }
        out.flush()
    }

    @Throws(IOException::class)
    fun readPacket(input: DataInputStream): Pair<Byte, ByteArray> {
        val type = input.readByte()
        val length = input.readInt()
        if (length < 0 || length > MAX_PACKET_SIZE) {
            throw IOException("Invalid packet length: $length")
        }
        val payload = ByteArray(length)
        if (length > 0) {
            input.readFully(payload)
        }
        return type to payload
    }

    @Throws(IOException::class)
    fun readPacketOrNull(input: DataInputStream): Pair<Byte, ByteArray>? {
        return try {
            readPacket(input)
        } catch (_: EOFException) {
            null
        }
    }
}
