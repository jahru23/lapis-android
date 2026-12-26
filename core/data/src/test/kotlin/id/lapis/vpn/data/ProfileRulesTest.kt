package id.lapis.vpn.data

import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SshProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileRulesTest {

    @Test
    fun normalizeProxyAddsDefaultPort() {
        assertEquals("m.facebook.com:8080", ProfileRules.normalizeProxy(" m.facebook.com "))
        assertEquals("bug:1234", ProfileRules.normalizeProxy("bug:1234"))
        assertEquals("", ProfileRules.normalizeProxy(""))
        assertEquals("", ProfileRules.normalizeProxy("   "))
        assertEquals("host.example.com:8080", ProfileRules.normalizeProxy("host.example.com"))
    }

    @Test
    fun effectiveProxyUsesProfileOrSettingsDefault() {
        val settings = AppSettings(proxyDefault = "127.0.0.1:8080")
        val withoutOwn = SshProfile(id = "a", name = "A", host = "h", username = "u", password = "p")
        assertEquals("127.0.0.1:8080", ProfileRules.effectiveProxyHostPort(withoutOwn, settings))
        val withOwn = withoutOwn.copy(proxy = "m.facebook.com")
        assertEquals("m.facebook.com:8080", ProfileRules.effectiveProxyHostPort(withOwn, settings))
    }
}
