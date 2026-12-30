package com.rocolocal.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class GameSocketPolicyTest {
    @Test
    fun allowsOnlyOfficialRocoSocketTargetsOn443() {
        assertTrue(GameSocketPolicy.isAllowed(SocketTarget("dir.17roco.qq.com", 443)))
        assertTrue(GameSocketPolicy.isAllowed(SocketTarget("stat.17roco.qq.com", 443)))
        assertTrue(GameSocketPolicy.isAllowed(SocketTarget("zone1.17roco.qq.com", 443)))
        assertTrue(GameSocketPolicy.isAllowed(SocketTarget("zone65535.17roco.qq.com", 443)))

        assertFalse(GameSocketPolicy.isAllowed(SocketTarget("dir.17roco.qq.com", 80)))
        assertFalse(GameSocketPolicy.isAllowed(SocketTarget("zone0.17roco.qq.com", 443)))
        assertFalse(GameSocketPolicy.isAllowed(SocketTarget("zone01.17roco.qq.com", 443)))
        assertFalse(GameSocketPolicy.isAllowed(SocketTarget("zone65536.17roco.qq.com", 443)))
        assertFalse(GameSocketPolicy.isAllowed(SocketTarget("dir.17roco.qq.com.evil.test", 443)))
        assertFalse(GameSocketPolicy.isAllowed(SocketTarget("17roco.qq.com", 443)))
    }

    @Test
    fun zoneConfigurationIsBounded() {
        val zones = GameSocketPolicy.zoneHosts(128)
        assertTrue(zones.first() == "zone1.17roco.qq.com")
        assertTrue(zones.last() == "zone128.17roco.qq.com")
        assertTrue(zones.size == 128)
    }

    @Test
    fun rejectsPrivateAndSpecialIpAddresses() {
        listOf("127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.2", "100.64.0.1", "169.254.1.1")
            .forEach { assertFalse(it, GameSocketPolicy.isPublicAddress(InetAddress.getByName(it))) }
        assertTrue(GameSocketPolicy.isPublicAddress(InetAddress.getByName("8.8.8.8")))
        assertTrue(GameSocketPolicy.isPublicAddress(InetAddress.getByName("1.1.1.1")))
    }
}
