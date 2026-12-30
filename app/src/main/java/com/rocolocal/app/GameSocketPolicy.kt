package com.rocolocal.app

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

data class SocketTarget(val host: String, val port: Int)

object GameSocketPolicy {
    private val zonePattern = Regex("^zone([1-9][0-9]{0,4})\\.17roco\\.qq\\.com$")
    private val exactHosts = setOf("dir.17roco.qq.com", "stat.17roco.qq.com")

    fun isAllowed(target: SocketTarget): Boolean {
        if (target.port != 443) return false
        if (target.host in exactHosts) return true
        val zone = zonePattern.matchEntire(target.host) ?: return false
        return zone.groupValues[1].toIntOrNull() in 1..65535
    }

    fun zoneHosts(zoneLimit: Int): List<String> =
        (1..zoneLimit.coerceIn(1, 65535)).map { "zone$it.17roco.qq.com" }

    fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return false
        }

        val bytes = address.address
        if (address is Inet4Address) {
            val first = bytes[0].toInt() and 0xff
            val second = bytes[1].toInt() and 0xff
            if (first == 0 || first == 10 || first == 127 || first >= 224) return false
            if (first == 100 && second in 64..127) return false
            if (first == 169 && second == 254) return false
            if (first == 172 && second in 16..31) return false
            if (first == 192 && second == 168) return false
            if (first == 198 && second in 18..19) return false
        }

        if (address is Inet6Address) {
            val first = bytes[0].toInt() and 0xff
            if ((first and 0xfe) == 0xfc) return false
            if (first == 0xfe && (bytes[1].toInt() and 0xc0) == 0x80) return false
        }
        return true
    }
}
