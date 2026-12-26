package id.lapis.vpn.data

import id.lapis.vpn.model.ProxyType
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class FakeSecretCipher : SecretCipher {
    override fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return Base64.getEncoder().encodeToString(("enc:" + plain).toByteArray(Charsets.UTF_8))
    }

    override fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        val raw = String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
        return raw.removePrefix("enc:")
    }
}

class ProfileMappingTest {

    private val cipher = FakeSecretCipher()

    @Test
    fun xrayRoundTripEncryptsSecrets() {
        val profile = XrayProfile(
            id = "x1",
            name = "Xray Full",
            address = "x.example.com",
            port = 8443,
            protocol = XrayProtocol.TROJAN,
            uuid = "uuid-rahasia",
            password = "password-rahasia",
            encryption = "none",
            vmessSecurity = "aes-128-gcm",
            flow = "xtls-rprx-vision",
            network = XrayNetwork.GRPC,
            host = "h.example.com",
            path = "/p",
            headerType = "http",
            grpcMode = "multi",
            serviceName = "svc",
            authority = "auth.example.com",
            xhttpMode = "stream-up",
            security = XraySecurity.REALITY,
            sni = "sni.example.com",
            fingerprint = "firefox",
            alpn = "h2,http/1.1",
            allowInsecure = true,
            publicKey = "pubkey",
            shortId = "abcd",
            spiderX = "/spider",
            mldsa65Verify = "verify",
            muxEnabled = true,
            muxMaxInnerConns = 4,
            muxMaxReuseTimes = 5,
            muxXudpMaxInnerConns = 6,
            muxXudpMaxReuseTimes = 7,
            muxXudpProxyUdp443 = "allow",
            latencyMs = 33,
        )
        val entity = profile.toEntity(cipher, sortOrder = 2, isActive = true)
        assertEquals("XRAY", entity.type)
        assertEquals(2, entity.sortOrder)
        assertTrue(entity.isActive)
        assertFalse(entity.uuidEnc.contains(profile.uuid))
        assertFalse(entity.passwordEnc.contains(profile.password))
        assertEquals(profile, entity.toProfile(cipher))
    }

    @Test
    fun sshRoundTripEncryptsPassword() {
        val profile = SshProfile(
            id = "s1",
            name = "SSH Full",
            host = "s.example.com",
            port = 2222,
            username = "user",
            password = "rahasia123",
            mode = SshMode.PROXY,
            payload = "GET / HTTP/1.1\r\nHost: [host]\r\n\r\n",
            sni = "sni.example.com",
            verifyCertificate = true,
            proxyType = ProxyType.SOCKS5,
            proxy = "bug.example.com:1080",
            latencyMs = 45,
        )
        val entity = profile.toEntity(cipher, sortOrder = 0, isActive = false)
        assertEquals("SSH", entity.type)
        assertEquals("s.example.com", entity.address)
        assertEquals("user", entity.sshUsername)
        assertFalse(entity.passwordEnc.contains(profile.password))
        assertEquals(profile, entity.toProfile(cipher))
    }

    @Test
    fun emptySecretsStayEmpty() {
        val profile = XrayProfile(id = "e1", name = "Empty", address = "a", port = 443)
        val entity = profile.toEntity(cipher, 0, false)
        assertEquals("", entity.uuidEnc)
        assertEquals("", entity.passwordEnc)
        assertEquals(profile, entity.toProfile(cipher))
    }
}
