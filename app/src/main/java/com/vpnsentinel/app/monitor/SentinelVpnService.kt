package com.vpnsentinel.app.monitor

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.vpnsentinel.app.data.EventType
import com.vpnsentinel.app.data.SentinelRepository
import com.vpnsentinel.app.data.ThreatSeverity
import com.vpnsentinel.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

class SentinelVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var tunJob: Job? = null
    private lateinit var repo: SentinelRepository

    override fun onCreate() {
        super.onCreate()
        repo = SentinelRepository.getInstance(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }

        startForeground(
            NotificationHelper.VPN_NOTIFICATION_ID,
            NotificationHelper.buildServiceNotification(
                this,
                "Локальный VPN-инспектор активен",
                "Перехват DNS-запросов и автоблокировка IP заблокированных доменов"
            )
        )

        if (tunJob == null) {
            startVpn()
        }
        return START_STICKY
    }

    private fun startVpn() {
        val builder = Builder()
            .setSession("VPN Sentinel Inspector")
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(VIRTUAL_DNS)
            .addRoute(VIRTUAL_DNS, 32)
            .setMtu(1500)

        // Exclude our own app and whitelisted VPN apps
        runCatching { builder.addDisallowedApplication(packageName) }
        repo.whitelist.value.forEach { entry ->
            if (!entry.pattern.endsWith("*")) {
                runCatching { builder.addDisallowedApplication(entry.pattern) }
            }
        }

        // Also route already-blocked IPs into blackhole TUN
        repo.blockedIps.value.forEach { blocked ->
            runCatching { builder.addRoute(blocked.ip, 32) }
        }

        vpnInterface = builder.establish()
        val pfd = vpnInterface ?: run {
            stopSelf()
            return
        }

        repo.setVpnInspectorRunning(true)
        WidgetUpdater.refreshAll(applicationContext)

        tunJob = scope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val buffer = ByteArray(32767)

            while (isActive) {
                val len = runCatching { input.read(buffer) }.getOrDefault(-1)
                if (len <= 0) {
                    if (len < 0) break
                    continue
                }

                val parsed = PacketParser.parseIpv4(buffer, len) ?: continue
                if (parsed.protocol == PacketParser.PROTO_UDP && parsed.dstPort == 53) {
                    val packetCopy = buffer.copyOf(len)
                    launch {
                        handleDnsPacket(packetCopy, parsed, output)
                    }
                }
                // Packets routed here for already-blocked IPs are silently dropped
            }
        }
    }

    private fun handleDnsPacket(
        rawPacket: ByteArray,
        parsed: ParsedIpPacket,
        tunOutput: FileOutputStream
    ) {
        val dnsPayload = rawPacket.copyOfRange(parsed.payloadOffset, parsed.totalLength)
        val domain = PacketParser.extractDnsQueryDomain(rawPacket, parsed.payloadOffset, parsed.totalLength)

        val pkgName = resolveCallingPackage(parsed)
        val appName = repo.resolveAppName(pkgName)
        val isWhitelisted = repo.isWhitelisted(pkgName)
        val isBlacklisted = repo.isBlacklisted(pkgName)

        // Forward DNS query to upstream 1.1.1.1 via protected socket
        val upstreamResponse = forwardDnsQuery(dnsPayload) ?: return
        val resolvedIps = extractARecordIps(upstreamResponse)

        var shouldSinkhole = false

        if (domain != null && !isWhitelisted && repo.isBlockedDomain(domain)) {
            shouldSinkhole = true
            val hits = repo.recordHitAndCheckThreshold(pkgName)
            val firstIp = resolvedIps.firstOrNull()

            repo.logEvent(
                packageName = pkgName,
                appName = appName,
                type = EventType.BLOCKED_DOMAIN_PROBE,
                severity = if (isBlacklisted || hits >= repo.monitorState.value.alertThreshold) {
                    ThreatSeverity.CRITICAL
                } else {
                    ThreatSeverity.WARNING
                },
                domain = domain,
                ipAddress = firstIp,
                details = "Стучится на заблокированный домен $domain (попытка #$hits)"
            )

            // If site responded with IP(s) and autoBlockIp is on -> block IP immediately
            if (repo.monitorState.value.autoBlockIp && resolvedIps.isNotEmpty()) {
                for (ip in resolvedIps) {
                    val newlyBlocked = repo.blockIp(ip, domain, pkgName, appName)
                    if (newlyBlocked) {
                        if (repo.monitorState.value.rootModeEnabled) {
                            RootFirewallHelper.blockIpWithIptables(ip)
                        }
                        repo.logEvent(
                            packageName = pkgName,
                            appName = appName,
                            type = EventType.IP_BLOCKED,
                            severity = ThreatSeverity.CRITICAL,
                            domain = domain,
                            ipAddress = ip,
                            details = "Сайт $domain ответил — IP $ip немедленно заблокирован"
                        )
                    }
                }
            }

            if (isBlacklisted || hits >= repo.monitorState.value.alertThreshold) {
                if (repo.shouldNotifyNow("dns_$pkgName", 30_000L)) {
                    NotificationHelper.sendThreatAlert(
                        context = applicationContext,
                        notificationId = (pkgName + domain).hashCode(),
                        title = "🚨 $appName → $domain",
                        body = "Обнаружено $hits обращений к заблокированному домену. ${
                            firstIp?.let { "IP $it заблокирован." } ?: ""
                        }"
                    )
                }
            }

            WidgetUpdater.refreshAll(applicationContext)
        }

        val finalDnsBytes = if (shouldSinkhole) {
            buildSinkholeDnsResponse(dnsPayload)
        } else {
            upstreamResponse
        }

        val ipResponse = buildUdpIpv4Response(
            srcIp = parsed.dstIp,
            dstIp = parsed.srcIp,
            srcPort = parsed.dstPort,
            dstPort = parsed.srcPort,
            payload = finalDnsBytes
        )
        synchronized(tunOutput) {
            runCatching { tunOutput.write(ipResponse) }
        }
    }

    private fun resolveCallingPackage(parsed: ParsedIpPacket): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val uid = runCatching {
                cm.getConnectionOwnerUid(
                    parsed.protocol,
                    InetSocketAddress(parsed.srcIp, parsed.srcPort),
                    InetSocketAddress(parsed.dstIp, parsed.dstPort)
                )
            }.getOrDefault(-1)

            if (uid > 0) {
                val pkgs = packageManager.getPackagesForUid(uid)
                if (!pkgs.isNullOrEmpty()) return pkgs[0]
            }
        }
        return repo.monitorState.value.currentForegroundApp?.packageName ?: "unknown.app"
    }

    private fun forwardDnsQuery(query: ByteArray): ByteArray? {
        return runCatching {
            val socket = DatagramSocket()
            protect(socket)
            socket.soTimeout = 3000
            val upstream = InetAddress.getByName("1.1.1.1")
            socket.send(DatagramPacket(query, query.size, upstream, 53))
            val respBuf = ByteArray(2048)
            val respPacket = DatagramPacket(respBuf, respBuf.size)
            socket.receive(respPacket)
            socket.close()
            respBuf.copyOf(respPacket.length)
        }.getOrNull()
    }

    private fun extractARecordIps(dnsResponse: ByteArray): List<String> {
        if (dnsResponse.size < 12) return emptyList()
        val anCount = ((dnsResponse[6].toInt() and 0xFF) shl 8) or (dnsResponse[7].toInt() and 0xFF)
        if (anCount <= 0) return emptyList()

        val ips = mutableListOf<String>()
        var pos = 12
        // Skip question section
        while (pos < dnsResponse.size) {
            val len = dnsResponse[pos].toInt() and 0xFF
            if (len == 0) {
                pos++
                break
            }
            if ((len and 0xC0) == 0xC0) {
                pos += 2
                break
            }
            pos += 1 + len
        }
        pos += 4 // QTYPE + QCLASS

        for (i in 0 until anCount) {
            if (pos + 12 > dnsResponse.size) break
            // Name
            if ((dnsResponse[pos].toInt() and 0xC0) == 0xC0) {
                pos += 2
            } else {
                while (pos < dnsResponse.size && dnsResponse[pos].toInt() != 0) {
                    pos += 1 + (dnsResponse[pos].toInt() and 0xFF)
                }
                pos++
            }
            if (pos + 10 > dnsResponse.size) break
            val type = ((dnsResponse[pos].toInt() and 0xFF) shl 8) or (dnsResponse[pos + 1].toInt() and 0xFF)
            val rdLen = ((dnsResponse[pos + 8].toInt() and 0xFF) shl 8) or (dnsResponse[pos + 9].toInt() and 0xFF)
            pos += 10
            if (type == 1 && rdLen == 4 && pos + 4 <= dnsResponse.size) {
                val ip = "${dnsResponse[pos].toInt() and 0xFF}.${dnsResponse[pos + 1].toInt() and 0xFF}.${dnsResponse[pos + 2].toInt() and 0xFF}.${dnsResponse[pos + 3].toInt() and 0xFF}"
                ips.add(ip)
            }
            pos += rdLen
        }
        return ips
    }

    private fun buildSinkholeDnsResponse(query: ByteArray): ByteArray {
        val resp = query.copyOf()
        if (resp.size >= 4) {
            resp[2] = (resp[2].toInt() or 0x80).toByte() // QR = 1 (Response)
            resp[3] = ((resp[3].toInt() and 0xF0) or 0x03).toByte() // RCODE = 3 (NXDOMAIN)
        }
        return resp
    }

    private fun buildUdpIpv4Response(
        srcIp: String,
        dstIp: String,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val pkt = ByteArray(totalLen)
        val srcBytes = InetAddress.getByName(srcIp).address
        val dstBytes = InetAddress.getByName(dstIp).address

        // IPv4 Header
        pkt[0] = 0x45
        pkt[1] = 0x00
        pkt[2] = (totalLen ushr 8).toByte()
        pkt[3] = totalLen.toByte()
        pkt[4] = 0x00
        pkt[5] = 0x01
        pkt[6] = 0x40
        pkt[7] = 0x00
        pkt[8] = 64
        pkt[9] = PacketParser.PROTO_UDP.toByte()
        System.arraycopy(srcBytes, 0, pkt, 12, 4)
        System.arraycopy(dstBytes, 0, pkt, 16, 4)

        val ipChecksum = calcChecksum(pkt, 0, 20)
        pkt[10] = (ipChecksum ushr 8).toByte()
        pkt[11] = ipChecksum.toByte()

        // UDP Header
        val udpLen = 8 + payload.size
        pkt[20] = (srcPort ushr 8).toByte()
        pkt[21] = srcPort.toByte()
        pkt[22] = (dstPort ushr 8).toByte()
        pkt[23] = dstPort.toByte()
        pkt[24] = (udpLen ushr 8).toByte()
        pkt[25] = udpLen.toByte()
        pkt[26] = 0x00
        pkt[27] = 0x00
        System.arraycopy(payload, 0, pkt, 28, payload.size)

        return pkt
    }

    private fun calcChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        while (i < offset + length - 1) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (length % 2 == 1) {
            sum += (data[offset + length - 1].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun stopVpn() {
        tunJob?.cancel()
        tunJob = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        repo.setVpnInspectorRunning(false)
        WidgetUpdater.refreshAll(applicationContext)
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.vpnsentinel.app.STOP_VPN"
        private const val TUN_ADDRESS = "10.88.0.2"
        private const val VIRTUAL_DNS = "10.88.0.1"
    }
}
