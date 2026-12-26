package id.lapis.vpn.feature.session

import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.ProxyType
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class SessionLogicTest {

    private val baseInput = SshFormInput(
        name = "SG Inject",
        host = "sg01.lapis.net",
        portText = "443",
        username = "lapis-sg",
        password = "rahasia123",
        mode = SshMode.DIRECT,
    )

    @Test
    fun directModeValidWithoutExtraFields() {
        val result = validateSshForm(baseInput)
        assertTrue(result.isValid)
        val profile = buildSshProfile(baseInput, id = "id-1")
        assertEquals(SshMode.DIRECT, profile.mode)
        assertEquals("sg01.lapis.net", profile.host)
        assertEquals(443, profile.port)
        assertEquals("", profile.sni)
        assertEquals("", profile.proxy)
        assertFalse(profile.verifyCertificate)
        assertEquals(ProfileRules.DEFAULT_PAYLOAD, profile.payload)
    }

    @Test
    fun requiredFieldsAndPortRange() {
        val empty = validateSshForm(SshFormInput(mode = SshMode.DIRECT, portText = ""))
        assertNotNull(empty.nameError)
        assertNotNull(empty.hostError)
        assertNotNull(empty.portError)
        assertNotNull(empty.usernameError)
        assertNotNull(empty.passwordError)
        assertFalse(empty.isValid)

        assertNotNull(validateSshForm(baseInput.copy(portText = "0")).portError)
        assertNotNull(validateSshForm(baseInput.copy(portText = "65536")).portError)
        assertNotNull(validateSshForm(baseInput.copy(portText = "abc")).portError)
        assertNull(validateSshForm(baseInput.copy(portText = "1")).portError)
        assertNull(validateSshForm(baseInput.copy(portText = "65535")).portError)
    }

    @Test
    fun payloadModeFallsBackToDefaultPayloadWhenEmpty() {
        val input = baseInput.copy(mode = SshMode.PAYLOAD, payload = "   ")
        assertTrue(validateSshForm(input).isValid)
        val profile = buildSshProfile(input, id = "id-2")
        assertEquals(ProfileRules.DEFAULT_PAYLOAD, profile.payload)

        val custom = buildSshProfile(
            input.copy(payload = "CONNECT [host_port] HTTP/1.1\r\n"),
            id = "id-3",
        )
        assertEquals("CONNECT [host_port] HTTP/1.1\r\n", custom.payload)
    }

    @Test
    fun sniModeRequiresSniAndKeepsVerifyToggle() {
        val missing = baseInput.copy(mode = SshMode.SNI, sni = "  ")
        val result = validateSshForm(missing)
        assertNotNull(result.sniError)
        assertFalse(result.isValid)

        val input = baseInput.copy(mode = SshMode.SNI, sni = " m.facebook.com ", verifyCertificate = true)
        assertTrue(validateSshForm(input).isValid)
        val profile = buildSshProfile(input, id = "id-4")
        assertEquals("m.facebook.com", profile.sni)
        assertTrue(profile.verifyCertificate)
        assertEquals(ProfileRules.DEFAULT_PAYLOAD, profile.payload)
    }

    @Test
    fun proxyModeRequiresProxyAndNormalizes() {
        val missing = baseInput.copy(mode = SshMode.PROXY, proxy = "   ")
        assertNotNull(validateSshForm(missing).proxyError)

        val bare = baseInput.copy(
            mode = SshMode.PROXY,
            proxy = " m.facebook.com ",
            proxyType = ProxyType.SOCKS5,
            sni = "cdn.example.com",
        )
        assertTrue(validateSshForm(bare).isValid)
        val profile = buildSshProfile(bare, id = "id-5")
        assertEquals("m.facebook.com:8080", profile.proxy)
        assertEquals(ProxyType.SOCKS5, profile.proxyType)
        assertEquals(ProfileRules.DEFAULT_PAYLOAD, profile.payload)
        assertEquals("cdn.example.com", profile.sni)
        assertFalse(profile.verifyCertificate)

        val withPort = buildSshProfile(bare.copy(proxy = "bug:1234"), id = "id-6")
        assertEquals("bug:1234", withPort.proxy)
    }

    @Test
    fun invalidProxyPortRejected() {
        val input = baseInput.copy(mode = SshMode.PROXY, proxy = "bug:99999")
        assertNotNull(validateSshForm(input).proxyError)
        assertNotNull(validateSshForm(baseInput.copy(mode = SshMode.PROXY, proxy = "bug:abc")).proxyError)
    }

    @Test
    fun parseProxyOrNullForSettings() {
        assertNull(parseProxyOrNull(""))
        assertNull(parseProxyOrNull("   "))
        assertEquals("m.facebook.com:8080", parseProxyOrNull(" m.facebook.com "))
        assertEquals("bug:1234", parseProxyOrNull("bug:1234"))
        assertEquals("127.0.0.1:8080", parseProxyOrNull("127.0.0.1"))
        assertNull(parseProxyOrNull("bug:0"))
        assertNull(parseProxyOrNull("bug:65536"))
        assertNull(parseProxyOrNull("bug:abc"))
        assertNull(parseProxyOrNull(":8080"))
    }

    @Test
    fun udpgwHostAndPortRules() {
        assertEquals("127.0.0.1", validUdpgwHost(" 127.0.0.1 "))
        assertNull(validUdpgwHost(""))
        assertNull(validUdpgwHost("   "))

        assertEquals(7300, validUdpgwPort("7300"))
        assertEquals(1, validUdpgwPort("1"))
        assertEquals(65535, validUdpgwPort("65535"))
        assertNull(validUdpgwPort("0"))
        assertNull(validUdpgwPort("65536"))
        assertNull(validUdpgwPort("abc"))
        assertNull(validUdpgwPort(""))
    }

    @Test
    fun durationFormatting() {
        assertEquals("00:00:00", formatDuration(0))
        assertEquals("00:00:05", formatDuration(5))
        assertEquals("01:01:01", formatDuration(3661))
        assertEquals("25:01:01", formatDuration(90061))
        assertEquals("00:00:00", formatDuration(-10))
    }

    @Test
    fun mbpsFormatting() {
        assertEquals("0,0 Mbps", formatMbps(0))
        assertEquals("1,0 Mbps", formatMbps(1_000_000))
        assertEquals("12,3 Mbps", formatMbps(12_340_000))
        assertEquals("0,5 Mbps", formatMbps(500_000))
        assertEquals("0,0 Mbps", formatMbps(-5))
    }

    @Test
    fun logTimestampAndLineFormatting() {
        val utc = ZoneId.of("UTC")
        assertEquals("00:00:00.000", formatLogTimestamp(0L, utc))
        assertEquals("01:02:03.456", formatLogTimestamp(3_723_456L, utc))
        assertEquals("01:02:03", formatShortTimestamp(3_723_456L, utc))

        val entry = LogEntry(
            timestampMs = 3_723_456L,
            level = LogLevel.WARN,
            tag = "UDPGW",
            message = "UDPGW tidak aktif",
        )
        assertEquals("01:02:03.456 WARN UDPGW UDPGW tidak aktif", formatLogLine(entry, utc))
        assertEquals(
            "01:02:03.456 WARN UDPGW UDPGW tidak aktif\n01:02:03.456 INFO TUNNEL siap",
            formatLogsForCopy(
                listOf(
                    entry,
                    LogEntry(3_723_456L, LogLevel.INFO, "TUNNEL", "siap"),
                ),
                utc,
            ),
        )
    }

    @Test
    fun udpgwWarningDetection() {
        assertTrue(isUdpgwWarning(LogEntry(0, LogLevel.WARN, "UDPGW", "UDPGW nonaktif, paket UDP dibuang")))
        assertTrue(isUdpgwWarning(LogEntry(0, LogLevel.WARN, "TUNNEL", "udpgw gagal")))
        assertFalse(isUdpgwWarning(LogEntry(0, LogLevel.INFO, "UDPGW", "UDPGW aktif")))
        assertFalse(isUdpgwWarning(LogEntry(0, LogLevel.WARN, "TUNNEL", "reconnect")))
    }

    @Test
    fun lastLogEntriesKeepsLastFour() {
        val entries = (1..6).map { LogEntry(it.toLong(), LogLevel.INFO, "T", "m$it") }
        val last = lastLogEntries(entries, 4)
        assertEquals(listOf("m3", "m4", "m5", "m6"), last.map { it.message })
        assertTrue(lastLogEntries(emptyList()).isEmpty())
    }

    @Test
    fun connectionStatusLabels() {
        assertEquals("Tunnel aktif", stateStatusLabel(ConnectionState.Connected("1", "SG", "SSH · Proxy", 0L)))
        assertEquals("Belum terhubung", stateStatusLabel(ConnectionState.Disconnected))
        assertEquals("Menghubungkan…", stateStatusLabel(ConnectionState.Connecting("SG")))
        assertEquals("Memutuskan…", stateStatusLabel(ConnectionState.Disconnecting("SG")))
        assertEquals("Gagal terhubung", stateStatusLabel(ConnectionState.Failed("SG", "timeout")))
    }

    @Test
    fun udpgwSubtitleAndModeLabels() {
        assertEquals("Nonaktif · 127.0.0.1:7300", udpgwStatusSubtitle(false, "127.0.0.1", 7300))
        assertEquals("Aktif · 10.0.0.1:7300", udpgwStatusSubtitle(true, "10.0.0.1", 7300))
        assertEquals("Direct", SshMode.DIRECT.label)
        assertEquals(SshMode.PROXY, sshModeFromLabel("Proxy"))
        assertEquals(SshMode.SNI, sshModeFromLabel("SNI"))
        assertEquals(SshMode.DIRECT, sshModeFromLabel("tidak-dikenal"))

        val profile: SshProfile = buildSshProfile(
            baseInput.copy(mode = SshMode.PROXY, proxy = "m.facebook.com"),
            id = "id-7",
        )
        assertEquals("SSH · Proxy · Payload", ProfileRules.summary(profile))
    }
}
