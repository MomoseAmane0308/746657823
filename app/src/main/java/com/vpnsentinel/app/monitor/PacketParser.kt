package com.vpnsentinel.app.monitor

import java.net.InetAddress

data class ParsedIpPacket(
    val protocol: Int,
    val headerLength: Int,
    val totalLength: Int,
    val srcIp: String,
    val dstIp: String,
    val srcPort: Int,
    val dstPort: Int,
    val payloadOffset: Int
)

object PacketParser {
    const val PROTO_TCP = 6
    const val PROTO_UDP = 17

    fun parseIpv4(buffer: ByteArray, length: Int): ParsedIpPacket? {
        if (length < 20) return null
        val version = (buffer[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihl = (buffer[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl) return null

        val totalLen = ((buffer[2].toInt() and 0xFF) shl 8) or (buffer[3].toInt() and 0xFF)
        val protocol = buffer[9].toInt() and 0xFF
        if (protocol != PROTO_TCP && protocol != PROTO_UDP) return null

        val srcIp = runCatching {
            InetAddress.getByAddress(buffer.copyOfRange(12, 16)).hostAddress ?: ""
        }.getOrDefault("")
        val dstIp = runCatching {
            InetAddress.getByAddress(buffer.copyOfRange(16, 20)).hostAddress ?: ""
        }.getOrDefault("")

        if (length < ihl + 4) return null
        val srcPort = ((buffer[ihl].toInt() and 0xFF) shl 8) or (buffer[ihl + 1].toInt() and 0xFF)
        val dstPort = ((buffer[ihl + 2].toInt() and 0xFF) shl 8) or (buffer[ihl + 3].toInt() and 0xFF)

        val transportHeaderLen = if (protocol == PROTO_UDP) {
            8
        } else {
            if (length < ihl + 13) return null
            ((buffer[ihl + 12].toInt() ushr 4) and 0x0F) * 4
        }

        val payloadOffset = ihl + transportHeaderLen
        if (payloadOffset > length) return null

        return ParsedIpPacket(
            protocol = protocol,
            headerLength = ihl,
            totalLength = totalLen.coerceAtMost(length),
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            payloadOffset = payloadOffset
        )
    }

    fun extractDnsQueryDomain(buffer: ByteArray, offset: Int, length: Int): String? {
        // DNS header is 12 bytes
        if (length - offset < 17) return null
        var pos = offset + 12
        val sb = StringBuilder()
        var steps = 0
        while (pos < length && steps < 64) {
            steps++
            val labelLen = buffer[pos].toInt() and 0xFF
            if (labelLen == 0) break
            if ((labelLen and 0xC0) == 0xC0) break // pointer
            pos++
            if (pos + labelLen > length) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until labelLen) {
                sb.append((buffer[pos + i].toInt() and 0xFF).toChar())
            }
            pos += labelLen
        }
        val domain = sb.toString().lowercase()
        return if (domain.contains('.')) domain else null
    }

    fun extractTlsSni(buffer: ByteArray, offset: Int, length: Int): String? {
        if (length - offset < 45) return null
        // TLS Record: ContentType=22 (Handshake)
        if ((buffer[offset].toInt() and 0xFF) != 0x16) return null
        // HandshakeType=1 (ClientHello)
        if ((buffer[offset + 5].toInt() and 0xFF) != 0x01) return null

        var pos = offset + 43
        if (pos >= length) return null

        // Session ID
        val sessionIdLen = buffer[pos].toInt() and 0xFF
        pos += 1 + sessionIdLen
        if (pos + 2 > length) return null

        // Cipher suites
        val cipherSuitesLen = ((buffer[pos].toInt() and 0xFF) shl 8) or (buffer[pos + 1].toInt() and 0xFF)
        pos += 2 + cipherSuitesLen
        if (pos + 1 > length) return null

        // Compression methods
        val compLen = buffer[pos].toInt() and 0xFF
        pos += 1 + compLen
        if (pos + 2 > length) return null

        // Extensions
        val extTotalLen = ((buffer[pos].toInt() and 0xFF) shl 8) or (buffer[pos + 1].toInt() and 0xFF)
        pos += 2
        val end = (pos + extTotalLen).coerceAtMost(length)

        while (pos + 4 <= end) {
            val extType = ((buffer[pos].toInt() and 0xFF) shl 8) or (buffer[pos + 1].toInt() and 0xFF)
            val extLen = ((buffer[pos + 2].toInt() and 0xFF) shl 8) or (buffer[pos + 3].toInt() and 0xFF)
            pos += 4
            if (extType == 0x0000 && pos + 5 <= end) {
                // server_name extension
                val nameLen = ((buffer[pos + 3].toInt() and 0xFF) shl 8) or (buffer[pos + 4].toInt() and 0xFF)
                val nameStart = pos + 5
                if (nameStart + nameLen <= end) {
                    return String(buffer, nameStart, nameLen, Charsets.UTF_8).lowercase()
                }
            }
            pos += extLen
        }
        return null
    }
}
