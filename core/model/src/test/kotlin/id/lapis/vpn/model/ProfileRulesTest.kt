package id.lapis.vpn.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileRulesTest {
    @Test
    fun proxyWithoutPortGetsDefault8080() {
        assertEquals("m.facebook.com:8080", ProfileRules.normalizeProxy(" m.facebook.com "))
    }

    @Test
    fun proxyWithPortIsPreserved() {
        assertEquals("bug.example:1234", ProfileRules.normalizeProxy("bug.example:1234"))
    }

    @Test
    fun emptyProxyStaysEmpty() {
        assertEquals("", ProfileRules.normalizeProxy("   "))
    }

    @Test
    fun effectiveProxyFallsBackToSettings() {
        val ssh = SshProfile(id = "a", name = "A", host = "h", username = "u", password = "p", mode = SshMode.PROXY, proxy = "")
        assertEquals("127.0.0.1:8080", ProfileRules.effectiveProxyHostPort(ssh, AppSettings()))
        assertEquals("m.facebook.com:8080", ProfileRules.effectiveProxyHostPort(ssh.copy(proxy = "m.facebook.com"), AppSettings()))
    }

    @Test
    fun modeLabels() {
        val base = SshProfile(id = "a", name = "A", host = "h", username = "u", password = "p")
        assertEquals("SSH · Direct", ProfileRules.modeLabel(base))
        assertEquals("SSH · Proxy", ProfileRules.modeLabel(base.copy(mode = SshMode.PROXY)))
        assertEquals("SSH · Proxy · Payload", ProfileRules.summary(base.copy(mode = SshMode.PROXY)))
    }

    @Test
    fun xraySummary() {
        val p = XrayProfile(id = "x", name = "SG Xray", address = "sg01.lapis.net", port = 443)
        assertEquals("Xray · VLESS · WS/TLS", ProfileRules.summary(p))
        assertEquals("8f3c…9f01", ProfileRules.maskUuid("8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01"))
    }
}
