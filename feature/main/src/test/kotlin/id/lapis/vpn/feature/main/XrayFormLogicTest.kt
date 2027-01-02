package id.lapis.vpn.feature.main

import id.lapis.vpn.model.ConnectionState
import id.lapis.vpn.model.ImportResult
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayImporter
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XrayFormLogicTest {

    private val sampleVless = XrayProfile(
        id = "sg-xray",
        name = "SG Xray",
        address = "sg01.lapis.net",
        port = 443,
        protocol = XrayProtocol.VLESS,
        uuid = "8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01",
        encryption = "none",
        flow = "xtls-rprx-vision",
        network = XrayNetwork.WS,
        host = "sg01.lapis.net",
        path = "/ws",
        security = XraySecurity.TLS,
        sni = "www.cloudflare.com",
        fingerprint = "chrome",
        alpn = "h2",
        allowInsecure = false,
        latencyMs = 28,
    )

    private class FakeImporter(private val result: ImportResult) : XrayImporter {
        override fun parse(input: String, fallbackName: String): ImportResult = result
    }

    // ---- Visibilitas field per protokol ----

    @Test fun protocolVisibility_vless() {
        val p = XrayProtocol.VLESS
        assertTrue(XrayFormLogic.showEncryption(p))
        assertTrue(XrayFormLogic.showUuid(p))
        assertFalse(XrayFormLogic.showPassword(p))
        assertTrue(XrayFormLogic.showFlow(p))
        assertFalse(XrayFormLogic.showVmessSecurity(p))
        assertTrue(XrayFormLogic.showMux(p))
    }

    @Test fun protocolVisibility_vmess() {
        val p = XrayProtocol.VMESS
        assertFalse(XrayFormLogic.showEncryption(p))
        assertTrue(XrayFormLogic.showUuid(p))
        assertFalse(XrayFormLogic.showPassword(p))
        assertFalse(XrayFormLogic.showFlow(p))
        assertTrue(XrayFormLogic.showVmessSecurity(p))
        assertTrue(XrayFormLogic.showMux(p))
    }

    @Test fun protocolVisibility_trojan() {
        val p = XrayProtocol.TROJAN
        assertFalse(XrayFormLogic.showEncryption(p))
        assertFalse(XrayFormLogic.showUuid(p))
        assertTrue(XrayFormLogic.showPassword(p))
        assertFalse(XrayFormLogic.showFlow(p))
        assertFalse(XrayFormLogic.showVmessSecurity(p))
        assertFalse(XrayFormLogic.showMux(p))
    }

    // ---- Visibilitas field per network ----

    @Test fun networkVisibility_wsHttpUpgradeH2() {
        listOf(XrayNetwork.WS, XrayNetwork.HTTPUPGRADE, XrayNetwork.H2).forEach { net ->
            assertTrue(XrayFormLogic.showHost(net))
            assertTrue(XrayFormLogic.showPath(net))
            assertFalse(XrayFormLogic.showHeaderType(net))
            assertFalse(XrayFormLogic.showGrpcFields(net))
            assertFalse(XrayFormLogic.showXhttpMode(net))
        }
    }

    @Test fun networkVisibility_tcp() {
        val net = XrayNetwork.TCP
        assertTrue(XrayFormLogic.showHost(net))
        assertTrue(XrayFormLogic.showPath(net))
        assertTrue(XrayFormLogic.showHeaderType(net))
        assertFalse(XrayFormLogic.showGrpcFields(net))
        assertFalse(XrayFormLogic.showXhttpMode(net))
    }

    @Test fun networkVisibility_grpc() {
        val net = XrayNetwork.GRPC
        assertFalse(XrayFormLogic.showHost(net))
        assertFalse(XrayFormLogic.showPath(net))
        assertFalse(XrayFormLogic.showHeaderType(net))
        assertTrue(XrayFormLogic.showGrpcFields(net))
        assertTrue(XrayFormLogic.showGrpcMode(net))
        assertTrue(XrayFormLogic.showAuthority(net))
        assertTrue(XrayFormLogic.showServiceName(net))
        assertFalse(XrayFormLogic.showXhttpMode(net))
    }

    @Test fun networkVisibility_xhttp() {
        val net = XrayNetwork.XHTTP
        assertTrue(XrayFormLogic.showHost(net))
        assertTrue(XrayFormLogic.showPath(net))
        assertFalse(XrayFormLogic.showHeaderType(net))
        assertFalse(XrayFormLogic.showGrpcFields(net))
        assertTrue(XrayFormLogic.showXhttpMode(net))
    }

    // ---- Visibilitas field per security ----

    @Test fun securityVisibility_none() {
        val s = XraySecurity.NONE
        assertFalse(XrayFormLogic.showSni(s))
        assertFalse(XrayFormLogic.showFingerprint(s))
        assertFalse(XrayFormLogic.showAlpn(s))
        assertFalse(XrayFormLogic.showAllowInsecure(s))
        assertFalse(XrayFormLogic.showRealityFields(s))
    }

    @Test fun securityVisibility_tls() {
        val s = XraySecurity.TLS
        assertTrue(XrayFormLogic.showSni(s))
        assertTrue(XrayFormLogic.showFingerprint(s))
        assertTrue(XrayFormLogic.showAlpn(s))
        assertFalse(XrayFormLogic.showAllowInsecure(s))
        assertFalse(XrayFormLogic.showRealityFields(s))
    }

    @Test fun securityVisibility_reality() {
        val s = XraySecurity.REALITY
        assertTrue(XrayFormLogic.showSni(s))
        assertTrue(XrayFormLogic.showFingerprint(s))
        assertFalse(XrayFormLogic.showAlpn(s))
        assertFalse(XrayFormLogic.showAllowInsecure(s))
        assertTrue(XrayFormLogic.showRealityFields(s))
    }

    // ---- Validasi form ----

    @Test fun validate_validVless() {
        val form = XrayFormLogic.fromProfile(sampleVless)
        val errors = XrayFormLogic.validate(form)
        assertTrue(errors.isValid)
        assertNull(errors.name)
        assertNull(errors.port)
        assertNull(errors.credential)
    }

    @Test fun validate_requiredFields() {
        val errors = XrayFormLogic.validate(XrayFormLogic.XrayForm())
        assertEquals("Nama profil wajib diisi", errors.name)
        assertEquals("Alamat wajib diisi", errors.address)
        assertEquals("UUID wajib diisi", errors.credential)
        assertTrue(errors.hasDasarErrors)
        assertFalse(errors.isValid)
    }

    @Test fun validate_portRange() {
        val base = XrayFormLogic.fromProfile(sampleVless)
        assertEquals("Port harus 1–65535", XrayFormLogic.validate(base.copy(port = "0")).port)
        assertEquals("Port harus 1–65535", XrayFormLogic.validate(base.copy(port = "65536")).port)
        assertEquals("Port harus 1–65535", XrayFormLogic.validate(base.copy(port = "abc")).port)
        assertEquals("Port harus 1–65535", XrayFormLogic.validate(base.copy(port = "")).port)
        assertNull(XrayFormLogic.validate(base.copy(port = "1")).port)
        assertNull(XrayFormLogic.validate(base.copy(port = "65535")).port)
    }

    @Test fun validate_credentialPerProtocol() {
        val base = XrayFormLogic.fromProfile(sampleVless)
        assertNotNull(XrayFormLogic.validate(base.copy(protocol = XrayProtocol.VLESS, uuid = " ")).credential)
        assertNotNull(XrayFormLogic.validate(base.copy(protocol = XrayProtocol.VMESS, uuid = "")).credential)
        assertNull(XrayFormLogic.validate(base.copy(protocol = XrayProtocol.VMESS, uuid = "abc", flow = "")).credential)
        assertEquals(
            "Password wajib diisi",
            XrayFormLogic.validate(base.copy(protocol = XrayProtocol.TROJAN, uuid = "", password = " ")).credential,
        )
        assertNull(
            XrayFormLogic.validate(base.copy(protocol = XrayProtocol.TROJAN, uuid = "", password = "rahasia")).credential,
        )
    }

    @Test fun validate_muxNumbers() {
        val base = XrayFormLogic.fromProfile(sampleVless)
        assertTrue(XrayFormLogic.validate(base.copy(muxEnabled = false, muxMaxInnerConns = "")).isValid)
        assertEquals(
            "Max inner harus angka > 0",
            XrayFormLogic.validate(base.copy(muxEnabled = true, muxMaxInnerConns = "0")).mux,
        )
        assertEquals(
            "Max reuse harus angka ≥ 0",
            XrayFormLogic.validate(base.copy(muxEnabled = true, muxMaxReuseTimes = "x")).mux,
        )
        assertTrue(
            XrayFormLogic.validate(
                base.copy(muxEnabled = true, muxMaxInnerConns = "4", muxMaxReuseTimes = "0"),
            ).isValid,
        )
        // Trojan tidak punya Mux → angka tidak valid diabaikan
        assertTrue(
            XrayFormLogic.validate(
                base.copy(protocol = XrayProtocol.TROJAN, password = "pw", muxEnabled = true, muxMaxInnerConns = "0"),
            ).isValid,
        )
    }

    // ---- Parsing draft 04 + chip ----

    @Test fun parseImportDraft_empty() {
        val state = XrayFormLogic.parseImportDraft("   ", FakeImporter(ImportResult.Failure("x")))
        assertEquals(XrayFormLogic.ImportParseState.Empty, state)
    }

    @Test fun parseImportDraft_invalid() {
        val state = XrayFormLogic.parseImportDraft("sampah", FakeImporter(ImportResult.Failure("Link tidak valid")))
        assertTrue(state is XrayFormLogic.ImportParseState.Invalid)
        assertEquals("Link tidak valid", (state as XrayFormLogic.ImportParseState.Invalid).message)
    }

    @Test fun parseImportDraft_validWithChips() {
        val state = XrayFormLogic.parseImportDraft(
            "vless://uuid@sg01.lapis.net:443?type=ws&security=tls&sni=www.cloudflare.com#SG%20Xray",
            FakeImporter(ImportResult.Success(sampleVless)),
        )
        assertTrue(state is XrayFormLogic.ImportParseState.Valid)
        val valid = state as XrayFormLogic.ImportParseState.Valid
        assertEquals(sampleVless, valid.profile)
        assertEquals(listOf("Xray", "VLESS", "WS", "TLS", "www.cloudflare.com"), valid.chips)
    }

    @Test fun validationChips_variants() {
        assertEquals(
            listOf("Xray", "VMess", "gRPC", "None"),
            XrayFormLogic.validationChips(
                sampleVless.copy(protocol = XrayProtocol.VMESS, network = XrayNetwork.GRPC, security = XraySecurity.NONE),
            ),
        )
        assertEquals(
            listOf("Xray", "Trojan", "TCP", "Reality", "reality.example.com"),
            XrayFormLogic.validationChips(
                sampleVless.copy(
                    protocol = XrayProtocol.TROJAN,
                    network = XrayNetwork.TCP,
                    security = XraySecurity.REALITY,
                    sni = "reality.example.com",
                ),
            ),
        )
        val longSni = "a".repeat(40) + ".example.com"
        val chips = XrayFormLogic.validationChips(sampleVless.copy(sni = longSni))
        assertEquals(5, chips.size)
        assertTrue(chips[4].endsWith("…"))
        assertTrue(chips[4].length <= 28)
    }

    @Test fun buildImportedProfile_newIdAndName() {
        val built = XrayFormLogic.buildImportedProfile(sampleVless, "  SG Baru  ", nowMs = 1234L)
        assertEquals("xray-1234", built.id)
        assertEquals("SG Baru", built.name)
        assertEquals(sampleVless.address, built.address)

        val blankName = XrayFormLogic.buildImportedProfile(sampleVless, "   ", nowMs = 99L)
        assertEquals("SG Xray", blankName.name)

        val edited = XrayFormLogic.buildImportedProfile(sampleVless, "Edit", existingId = "existing-id", nowMs = 99L)
        assertEquals("existing-id", edited.id)
    }

    // ---- Mapping form → XrayProfile ----

    @Test fun toProfile_vlessWsTlsClearsIrrelevantFields() {
        val form = XrayFormLogic.XrayForm(
            id = "xray-1",
            name = "  SG Xray  ",
            address = " sg01.lapis.net ",
            port = "443",
            protocol = XrayProtocol.VLESS,
            encryption = "none",
            uuid = " 8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01 ",
            password = "harus-dihapus",
            vmessSecurity = "aes-128-gcm",
            flow = "xtls-rprx-vision",
            network = XrayNetwork.WS,
            host = " sg01.lapis.net ",
            path = " /ws ",
            headerType = "http",
            grpcMode = "multi",
            serviceName = "svc",
            authority = "auth.example.com",
            xhttpMode = "packet-up",
            security = XraySecurity.TLS,
            sni = " www.cloudflare.com ",
            fingerprint = "firefox",
            alpn = "h2",
            allowInsecure = true,
            publicKey = "pub",
            shortId = "abcd",
            spiderX = "/spider",
            mldsa65Verify = "verify",
            muxEnabled = true,
            muxMaxInnerConns = "12",
            muxMaxReuseTimes = "0",
            muxXudpMaxInnerConns = "16",
            muxXudpMaxReuseTimes = "",
            muxUdp443 = "allow",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 555L)
        assertEquals("xray-1", profile.id)
        assertEquals("SG Xray", profile.name)
        assertEquals("sg01.lapis.net", profile.address)
        assertEquals(443, profile.port)
        assertEquals(XrayProtocol.VLESS, profile.protocol)
        assertEquals("8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01", profile.uuid)
        assertEquals("", profile.password)
        assertEquals("none", profile.encryption)
        assertEquals("auto", profile.vmessSecurity)
        assertEquals("xtls-rprx-vision", profile.flow)
        assertEquals("sg01.lapis.net", profile.host)
        assertEquals("/ws", profile.path)
        assertEquals("none", profile.headerType)
        assertEquals("gun", profile.grpcMode)
        assertEquals("", profile.serviceName)
        assertEquals("", profile.authority)
        assertEquals("auto", profile.xhttpMode)
        assertEquals("www.cloudflare.com", profile.sni)
        assertEquals("firefox", profile.fingerprint)
        assertEquals("h2", profile.alpn)
        assertFalse(profile.allowInsecure)
        assertEquals("", profile.publicKey)
        assertEquals("", profile.shortId)
        assertEquals("", profile.spiderX)
        assertEquals("", profile.mldsa65Verify)
        assertTrue(profile.muxEnabled)
        assertEquals(12, profile.muxMaxInnerConns)
        assertEquals(0, profile.muxMaxReuseTimes)
        assertEquals(16, profile.muxXudpMaxInnerConns)
        assertNull(profile.muxXudpMaxReuseTimes)
        assertEquals("allow", profile.muxXudpProxyUdp443)
    }

    @Test fun toProfile_newIdFromClock() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(id = "")
        val profile = XrayFormLogic.toProfile(form, nowMs = 777L)
        assertEquals("xray-777", profile.id)
    }

    @Test fun toProfile_preservesExistingIdAndLatency() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(id = "ignored", name = "Baru")
        val profile = XrayFormLogic.toProfile(form, existing = sampleVless)
        assertEquals("sg-xray", profile.id)
        assertEquals("Baru", profile.name)
        assertEquals(28, profile.latencyMs)
    }

    @Test fun toProfile_grpcClearsHostPath() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            network = XrayNetwork.GRPC,
            host = "leftover",
            path = "/leftover",
            headerType = "http",
            grpcMode = "multi",
            authority = "auth.example.com",
            serviceName = "grpc-svc",
            xhttpMode = "packet-up",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals(XrayNetwork.GRPC, profile.network)
        assertEquals("", profile.host)
        assertEquals("", profile.path)
        assertEquals("none", profile.headerType)
        assertEquals("multi", profile.grpcMode)
        assertEquals("auth.example.com", profile.authority)
        assertEquals("grpc-svc", profile.serviceName)
        assertEquals("auto", profile.xhttpMode)
    }

    @Test fun toProfile_tcpKeepsHeaderHostPath() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            network = XrayNetwork.TCP,
            headerType = "http",
            host = "h.example.com",
            path = "/tcp",
            grpcMode = "multi",
            authority = "a",
            serviceName = "s",
            xhttpMode = "stream-up",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals("http", profile.headerType)
        assertEquals("h.example.com", profile.host)
        assertEquals("/tcp", profile.path)
        assertEquals("gun", profile.grpcMode)
        assertEquals("", profile.authority)
        assertEquals("", profile.serviceName)
        assertEquals("auto", profile.xhttpMode)
    }

    @Test fun toProfile_xhttpKeepsModeHostPath() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            network = XrayNetwork.XHTTP,
            xhttpMode = "stream-one",
            host = "x.example.com",
            path = "/x",
            headerType = "http",
            grpcMode = "multi",
            authority = "a",
            serviceName = "s",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals("stream-one", profile.xhttpMode)
        assertEquals("x.example.com", profile.host)
        assertEquals("/x", profile.path)
        assertEquals("none", profile.headerType)
        assertEquals("gun", profile.grpcMode)
        assertEquals("", profile.authority)
        assertEquals("", profile.serviceName)
    }

    @Test fun toProfile_vmessClearsFlowAndEncryption() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            protocol = XrayProtocol.VMESS,
            uuid = "vmess-uuid",
            flow = "xtls-rprx-vision",
            encryption = "aes",
            vmessSecurity = "aes-128-gcm",
            password = "leftover",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals(XrayProtocol.VMESS, profile.protocol)
        assertEquals("vmess-uuid", profile.uuid)
        assertEquals("", profile.flow)
        assertEquals("none", profile.encryption)
        assertEquals("aes-128-gcm", profile.vmessSecurity)
        assertEquals("", profile.password)
    }

    @Test fun toProfile_trojanKeepsPasswordAndDisablesMux() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            protocol = XrayProtocol.TROJAN,
            uuid = "leftover-uuid",
            password = "rahasia@123",
            flow = "xtls-rprx-vision",
            encryption = "aes",
            muxEnabled = true,
            muxMaxInnerConns = "99",
            muxMaxReuseTimes = "5",
            muxUdp443 = "allow",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals(XrayProtocol.TROJAN, profile.protocol)
        assertEquals("", profile.uuid)
        assertEquals("rahasia@123", profile.password)
        assertEquals("", profile.flow)
        assertEquals("none", profile.encryption)
        assertFalse(profile.muxEnabled)
        assertEquals(8, profile.muxMaxInnerConns)
        assertNull(profile.muxMaxReuseTimes)
        assertEquals(8, profile.muxXudpMaxInnerConns)
        assertNull(profile.muxXudpMaxReuseTimes)
        assertEquals("reject", profile.muxXudpProxyUdp443)
    }

    @Test fun toProfile_securityNoneClearsSecurityFields() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            security = XraySecurity.NONE,
            sni = "leftover.sni",
            fingerprint = "firefox",
            alpn = "h2",
            allowInsecure = true,
            publicKey = "pub",
            shortId = "abcd",
            spiderX = "/spider",
            mldsa65Verify = "verify",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals(XraySecurity.NONE, profile.security)
        assertEquals("", profile.sni)
        assertEquals("chrome", profile.fingerprint)
        assertEquals("", profile.alpn)
        assertFalse(profile.allowInsecure)
        assertEquals("", profile.publicKey)
        assertEquals("", profile.shortId)
        assertEquals("", profile.spiderX)
        assertEquals("", profile.mldsa65Verify)
    }

    @Test fun toProfile_securityRealityClearsTlsOnlyFields() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            security = XraySecurity.REALITY,
            sni = "reality.example.com",
            fingerprint = "safari",
            alpn = "h2",
            allowInsecure = true,
            publicKey = "pubkey",
            shortId = "abcd",
            spiderX = "/spider",
            mldsa65Verify = "verify",
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals("reality.example.com", profile.sni)
        assertEquals("safari", profile.fingerprint)
        assertEquals("", profile.alpn)
        assertFalse(profile.allowInsecure)
        assertEquals("pubkey", profile.publicKey)
        assertEquals("abcd", profile.shortId)
        assertEquals("/spider", profile.spiderX)
        assertEquals("verify", profile.mldsa65Verify)
    }

    @Test fun toProfile_securityTlsClearsRealityFields() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            security = XraySecurity.TLS,
            publicKey = "pubkey",
            shortId = "abcd",
            spiderX = "/spider",
            mldsa65Verify = "verify",
            alpn = "none",
            allowInsecure = true,
        )
        val profile = XrayFormLogic.toProfile(form, nowMs = 1L)
        assertEquals("", profile.alpn)
        assertFalse(profile.allowInsecure)
        assertEquals("", profile.publicKey)
        assertEquals("", profile.shortId)
        assertEquals("", profile.spiderX)
        assertEquals("", profile.mldsa65Verify)
    }

    @Test fun roundTrip_fromProfileToProfile() {
        val profiles = listOf(
            sampleVless,
            sampleVless.copy(
                id = "vmess-1",
                protocol = XrayProtocol.VMESS,
                uuid = "vmess-uuid",
                flow = "",
                vmessSecurity = "chacha20-poly1305",
                network = XrayNetwork.GRPC,
                host = "",
                path = "",
                grpcMode = "multi",
                authority = "auth.example.com",
                serviceName = "svc",
                security = XraySecurity.REALITY,
                sni = "reality.example.com",
                fingerprint = "ios",
                alpn = "",
                allowInsecure = false,
                publicKey = "pubkey",
                shortId = "1234abcd",
                spiderX = "/s",
                mldsa65Verify = "verify",
                muxEnabled = true,
                muxMaxInnerConns = 4,
                muxMaxReuseTimes = 0,
                muxXudpMaxInnerConns = 8,
                muxXudpMaxReuseTimes = 2,
                muxXudpProxyUdp443 = "skip",
            ),
            XrayProfile(
                id = "trojan-1",
                name = "Trojan",
                address = "t.example.com",
                port = 8443,
                protocol = XrayProtocol.TROJAN,
                password = "p@ss:word",
                network = XrayNetwork.TCP,
                host = "t.example.com",
                path = "/t",
                headerType = "http",
                security = XraySecurity.NONE,
                muxEnabled = false,
                latencyMs = 60,
            ),
            sampleVless.copy(
                id = "xhttp-1",
                network = XrayNetwork.XHTTP,
                host = "x.example.com",
                path = "/x",
                xhttpMode = "stream-up",
                flow = "",
                alpn = "",
            ),
        )
        profiles.forEach { original ->
            val form = XrayFormLogic.fromProfile(original)
            assertTrue(XrayFormLogic.validate(form).isValid)
            val roundTripped = XrayFormLogic.toProfile(form, existing = original)
            assertEquals(original, roundTripped)
        }
    }

    // ---- Ringkasan layar 05 ----

    @Test fun detailRows_hidesIrrelevantFields() {
        val vlessRows = XrayFormLogic.detailRows(sampleVless).toMap()
        assertEquals("sg01.lapis.net", vlessRows["Alamat"])
        assertEquals("443", vlessRows["Port"])
        assertEquals("VLESS", vlessRows["Protokol"])
        assertEquals("WebSocket", vlessRows["Transport"])
        assertEquals("TLS 1.3", vlessRows["Keamanan"])
        assertEquals("www.cloudflare.com", vlessRows["SNI"])
        assertEquals("sg01.lapis.net", vlessRows["Host"])
        assertEquals("/ws", vlessRows["Path"])
        assertEquals("8f3c…9f01", vlessRows["UUID"])
        assertEquals("xtls-rprx-vision", vlessRows["Flow"])
        assertEquals("h2", vlessRows["ALPN"])
        assertFalse(vlessRows.containsKey("Password"))
        assertFalse(vlessRows.containsKey("Public key"))
        assertFalse(vlessRows.containsKey("Mux"))

        val noneRows = XrayFormLogic.detailRows(
            sampleVless.copy(
                protocol = XrayProtocol.TROJAN,
                uuid = "",
                password = "rahasia-panjang",
                flow = "",
                security = XraySecurity.NONE,
                sni = "leftover.sni",
                alpn = "h2",
                allowInsecure = true,
            ),
        ).toMap()
        assertFalse(noneRows.containsKey("SNI"))
        assertFalse(noneRows.containsKey("UUID"))
        assertFalse(noneRows.containsKey("ALPN"))
        assertEquals("raha…jang", noneRows["Password"])
        assertEquals("None", noneRows["Keamanan"])

        val grpcRealityRows = XrayFormLogic.detailRows(
            sampleVless.copy(
                network = XrayNetwork.GRPC,
                host = "leftover",
                path = "/leftover",
                serviceName = "svc",
                authority = "auth.example.com",
                security = XraySecurity.REALITY,
                publicKey = "abcdefghijklmnop",
                shortId = "abcd",
                spiderX = "/spider",
                mldsa65Verify = "verify",
                allowInsecure = true,
                alpn = "h2",
            ),
        ).toMap()
        assertFalse(grpcRealityRows.containsKey("Path"))
        assertEquals("svc", grpcRealityRows["ServiceName"])
        assertFalse(grpcRealityRows.containsKey("ALPN"))
        assertEquals("abcd…mnop", grpcRealityRows["Public key"])
        assertEquals("abcd", grpcRealityRows["Short ID"])
        assertEquals("/spider", grpcRealityRows["SpiderX"])
        assertFalse(grpcRealityRows.containsKey("Password"))

        val clipboard = XrayFormLogic.detailClipboardText(sampleVless)
        assertTrue(clipboard.contains("Alamat: sg01.lapis.net"))
        assertTrue(clipboard.contains("UUID: 8f3c…9f01"))
    }

    // ---- Layar 01 ----

    @Test fun homeStatus_mapping() {
        assertEquals(
            XrayFormLogic.HomeStatus("Belum terhubung", connected = false, connecting = false),
            XrayFormLogic.homeStatus(ConnectionState.Disconnected),
        )
        assertEquals(
            XrayFormLogic.HomeStatus("Terlindungi", connected = true, connecting = false),
            XrayFormLogic.homeStatus(
                ConnectionState.Connected("id", "SG", "SSH", 0L),
            ),
        )
        assertEquals(
            XrayFormLogic.HomeStatus("Menghubungkan…", connected = false, connecting = true),
            XrayFormLogic.homeStatus(ConnectionState.Connecting("SG")),
        )
        assertEquals(
            XrayFormLogic.HomeStatus("Belum terhubung", connected = false, connecting = false),
            XrayFormLogic.homeStatus(ConnectionState.Failed("SG", "gagal")),
        )
    }

    // ---- Layar 02 ----

    private val sshProfile = SshProfile(
        id = "sg-inject",
        name = "SG Inject",
        host = "sg01.lapis.net",
        username = "lapis-sg",
        password = "rahasia123",
        latencyMs = 24,
    )
    private val sshNoLatency = SshProfile(
        id = "rumah-ubuntu",
        name = "Rumah Ubuntu",
        host = "192.168.1.10",
        username = "ubuntu",
        password = "pw",
        latencyMs = null,
    )
    private val xrayTokyo = sampleVless.copy(id = "tokyo-03", name = "Tokyo 03", address = "tokyo.lapis.net", latencyMs = 54)

    @Test fun filterProfiles_byTypeAndQuery() {
        val all: List<Profile> = listOf(sshProfile, sshNoLatency, sampleVless, xrayTokyo)
        assertEquals(all, XrayFormLogic.filterProfiles(all, "", XrayFormLogic.ServerFilter.ALL))
        assertEquals(listOf<Profile>(sampleVless, xrayTokyo), XrayFormLogic.filterProfiles(all, "", XrayFormLogic.ServerFilter.XRAY))
        assertEquals(listOf<Profile>(sshProfile, sshNoLatency), XrayFormLogic.filterProfiles(all, "", XrayFormLogic.ServerFilter.SSH))
        assertEquals(listOf<Profile>(sshProfile, sampleVless, xrayTokyo), XrayFormLogic.filterProfiles(all, "", XrayFormLogic.ServerFilter.FAVORIT))
        assertEquals(listOf<Profile>(xrayTokyo), XrayFormLogic.filterProfiles(all, "tokyo", XrayFormLogic.ServerFilter.ALL))
        assertEquals(listOf<Profile>(sshProfile, sampleVless), XrayFormLogic.filterProfiles(all, "SG01", XrayFormLogic.ServerFilter.ALL))
        assertEquals(listOf<Profile>(sshNoLatency), XrayFormLogic.filterProfiles(all, "192.168", XrayFormLogic.ServerFilter.ALL))
        assertTrue(XrayFormLogic.filterProfiles(all, "tidak-ada", XrayFormLogic.ServerFilter.ALL).isEmpty())
    }

    @Test fun flagCodeFor_mapping() {
        assertEquals("ID", XrayFormLogic.flagCodeFor(sampleVless))
        assertEquals("ID", XrayFormLogic.flagCodeFor(sampleVless.copy(id = "jakarta-02", name = "Jakarta 02")))
        assertEquals("ID", XrayFormLogic.flagCodeFor(sshNoLatency))
        assertEquals("JP", XrayFormLogic.flagCodeFor(xrayTokyo))
        assertEquals("DE", XrayFormLogic.flagCodeFor(sshProfile.copy(id = "frankfurt-01", name = "Frankfurt 01")))
    }

    // ---- Transport H2 & allowInsecure (dihapus xray-core v1.260327) ----
    @Test fun validate_h2RejectedWithClearMessage() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(network = XrayNetwork.H2)
        val errors = XrayFormLogic.validate(form)
        assertFalse(errors.isValid)
        assertTrue(errors.hasDasarErrors)
        assertTrue(errors.network?.contains("HTTP/2") == true)
        val ok = XrayFormLogic.validate(form.copy(network = XrayNetwork.XHTTP))
        assertNull(ok.network)
        assertTrue(ok.isValid)
    }
    @Test fun toProfile_tlsNeverSetsAllowInsecure() {
        val form = XrayFormLogic.fromProfile(sampleVless).copy(
            security = XraySecurity.TLS,
            allowInsecure = true,
        )
        assertFalse(XrayFormLogic.toProfile(form, nowMs = 1L).allowInsecure)
    }

    // ---- ImportDraft ----

    @Test fun importDraft_consumeOnce() {
        ImportDraft.text = "vless://abc"
        assertEquals("vless://abc", ImportDraft.consume())
        assertEquals("", ImportDraft.text)
        assertEquals("", ImportDraft.consume())
    }
}
