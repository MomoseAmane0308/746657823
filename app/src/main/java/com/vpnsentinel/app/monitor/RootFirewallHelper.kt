package com.vpnsentinel.app.monitor

import java.io.BufferedReader
import java.io.InputStreamReader

object RootFirewallHelper {

    fun isRootAvailable(): Boolean {
        return runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val code = process.waitFor()
            code == 0
        }.getOrDefault(false)
    }

    fun blockIpWithIptables(ip: String): Boolean {
        if (!ip.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) return false
        return runCatching {
            val cmd = "iptables -C OUTPUT -d $ip -j DROP 2>/dev/null || iptables -I OUTPUT 1 -d $ip -j DROP"
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            process.waitFor() == 0
        }.getOrDefault(false)
    }

    fun unblockIpWithIptables(ip: String): Boolean {
        if (!ip.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) return false
        return runCatching {
            val cmd = "iptables -D OUTPUT -d $ip -j DROP 2>/dev/null"
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            process.waitFor() == 0
        }.getOrDefault(false)
    }

    fun inspectVpnCheckSignals(): List<String> {
        return runCatching {
            val process = Runtime.getRuntime().exec(
                arrayOf("su", "-c", "logcat -d -t 80 | grep -iE 'TRANSPORT_VPN|NetworkCapabilities|ConnectivityService' | tail -n 15")
            )
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val lines = reader.readLines()
            process.waitFor()
            lines
        }.getOrDefault(emptyList())
    }
}
