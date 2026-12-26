package id.lapis.vpn.data

import id.lapis.vpn.model.ImportResult
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class LinkParserTest {

    private fun success(result: ImportResult): XrayProfile {
        assertTrue("Diharapkan Success, dapat: $result", result is ImportResult.Success)
        return (result as ImportResult.Success).profile
    }

    private fun failure(result: ImportResult): ImportResult.Failure {
        assertTrue("Diharapkan Failure, dapat: $result", result is ImportResult.Failure)
        val f = result as ImportResult.Failure
        assertTrue("Pesan failure harus jelas", f.message.isNotBlank())
        return f
    }

    @Test
    fun parseMockupVlessLink() {
        val link = "vless://8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01@sg01.lapis.net:443" +
            "?encryption=none&security=tls&sni=www.cloudflare.com&type=ws" +
            "&host=sg01.lapis.net&path=%2Fws#SG%20Xray"
        val p = success(LinkParser.parse(link))
        assertEquals("SG Xray", p.name)
        assertEquals("sg01.lapis.net", p.address)
        assertEquals(443, p.port)
        assertEquals(XrayProtocol.VLESS, p.protocol)
        assertEquals("8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01", p.uuid)
        assertEquals("none", p.encryption)
        assertEquals(XrayNetwork.WS, p.network)
        assertEquals(XraySecurity.TLS, p.security)
        assertEquals("www.cloudflare.com", p.sni)
        assertEquals("sg01.lapis.net", p.host)
        assertEquals("/ws", p.path)
    }

    @Test
    fun parseVlessRealityGrpcAndFallbackName() {
        val link = "vless://11111111-2222-3333-4444-555555555555@r.example.com:8443" +
            "?security=reality&sni=www.example.com&fp=firefox&pbk=PUBKEY123&sid=abcd&spx=%2Fspider" +
            "&type=grpc&serviceName=svc&mode=multi&flow=xtls-rprx-vision&allowInsecure=1" +
            "&mux=1&muxMaxInnerConns=4&muxMaxReuseTimes=7"
        val p = success(LinkParser.parse(link, fallbackName = "Fallback"))
        assertEquals("Fallback", p.name)
        assertEquals(XraySecurity.REALITY, p.security)
        assertEquals(XrayNetwork.GRPC, p.network)
        assertEquals("multi", p.grpcMode)
        assertEquals("svc", p.serviceName)
        assertEquals("firefox", p.fingerprint)
        assertEquals("PUBKEY123", p.publicKey)
        assertEquals("abcd", p.shortId)
        assertEquals("/spider", p.spiderX)
        assertEquals("xtls-rprx-vision", p.flow)
        assertTrue(p.allowInsecure)
        assertTrue(p.muxEnabled)
        assertEquals(4, p.muxMaxInnerConns)
        assertEquals(7, p.muxMaxReuseTimes)
    }

    @Test
    fun parseVmessBase64WithoutPaddingUrlSafe() {
        val json = """{"v":"2","ps":"VMess SG","add":"sg.example.com","port":"443","id":"11111111-2222-3333-4444-555555555555","aid":"0","scy":"aes-128-gcm","net":"ws","type":"none","host":"cdn.example.com","path":"/vm","tls":"tls","sni":"cdn.example.com","alpn":"h2,http/1.1","fp":"firefox"}"""
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(json.toByteArray(Charsets.UTF_8))
        val p = success(LinkParser.parse("vmess://$encoded"))
        assertEquals("VMess SG", p.name)
        assertEquals("sg.example.com", p.address)
        assertEquals(443, p.port)
        assertEquals(XrayProtocol.VMESS, p.protocol)
        assertEquals("11111111-2222-3333-4444-555555555555", p.uuid)
        assertEquals("aes-128-gcm", p.vmessSecurity)
        assertEquals(XrayNetwork.WS, p.network)
        assertEquals("cdn.example.com", p.host)
        assertEquals("/vm", p.path)
        assertEquals(XraySecurity.TLS, p.security)
        assertEquals("cdn.example.com", p.sni)
        assertEquals("h2,http/1.1", p.alpn)
        assertEquals("firefox", p.fingerprint)
    }

    @Test
    fun parseVmessWithoutNameUsesFallback() {
        val json = """{"add":"a.example.com","port":8080,"id":"abc","net":"tcp","type":"http","tls":""}"""
        val encoded = Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
        val p = success(LinkParser.parse("vmess://$encoded", fallbackName = "Cadangan"))
        assertEquals("Cadangan", p.name)
        assertEquals(8080, p.port)
        assertEquals(XrayNetwork.TCP, p.network)
        assertEquals("http", p.headerType)
        assertEquals(XraySecurity.NONE, p.security)
    }

    @Test
    fun parseTrojanWithEncodedPassword() {
        val link = "trojan://p%40ss%3Aw%40rd@id.example.com:443" +
            "?security=tls&sni=id.example.com&type=ws&host=id.example.com&path=%2Ftr" +
            "&allowInsecure=1&fp=chrome#Trojan%20ID"
        val p = success(LinkParser.parse(link))
        assertEquals("Trojan ID", p.name)
        assertEquals(XrayProtocol.TROJAN, p.protocol)
        assertEquals("p@ss:w@rd", p.password)
        assertEquals("", p.uuid)
        assertEquals("id.example.com", p.address)
        assertEquals(443, p.port)
        assertEquals(XraySecurity.TLS, p.security)
        assertEquals(XrayNetwork.WS, p.network)
        assertEquals("/tr", p.path)
        assertTrue(p.allowInsecure)
    }

    @Test
    fun parseTrojanWithRawAtInPassword() {
        val p = success(LinkParser.parse("trojan://p@ss@host.example.com:8443#Raw"))
        assertEquals("p@ss", p.password)
        assertEquals("host.example.com", p.address)
        assertEquals(8443, p.port)
        assertEquals(XraySecurity.TLS, p.security)
    }

    @Test
    fun parseXrayJsonVlessOutbound() {
        val json = """
            {
              "outbounds": [{
                "tag": "proxy",
                "protocol": "vless",
                "settings": {
                  "vnext": [{
                    "address": "json.example.com",
                    "port": 8443,
                    "users": [{
                      "id": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
                      "encryption": "none",
                      "flow": "xtls-rprx-vision"
                    }]
                  }]
                },
                "streamSettings": {
                  "network": "ws",
                  "security": "tls",
                  "tlsSettings": {
                    "serverName": "sni.example.com",
                    "fingerprint": "chrome",
                    "alpn": ["h2", "http/1.1"],
                    "allowInsecure": true
                  },
                  "wsSettings": {
                    "path": "/jsonws",
                    "headers": { "Host": "json.example.com" }
                  }
                },
                "mux": {
                  "enabled": true,
                  "concurrency": 4,
                  "xudpConcurrency": 6,
                  "xudpProxyUDP443": "allow"
                }
              }]
            }
        """.trimIndent()
        val p = success(LinkParser.parse(json, fallbackName = "JSON Fallback"))
        assertEquals("JSON Fallback", p.name)
        assertEquals("json.example.com", p.address)
        assertEquals(8443, p.port)
        assertEquals(XrayProtocol.VLESS, p.protocol)
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", p.uuid)
        assertEquals("xtls-rprx-vision", p.flow)
        assertEquals(XrayNetwork.WS, p.network)
        assertEquals(XraySecurity.TLS, p.security)
        assertEquals("sni.example.com", p.sni)
        assertEquals("chrome", p.fingerprint)
        assertEquals("h2,http/1.1", p.alpn)
        assertTrue(p.allowInsecure)
        assertEquals("json.example.com", p.host)
        assertEquals("/jsonws", p.path)
        assertTrue(p.muxEnabled)
        assertEquals(4, p.muxMaxInnerConns)
        assertEquals(6, p.muxXudpMaxInnerConns)
        assertEquals("allow", p.muxXudpProxyUdp443)
    }

    @Test
    fun parseXrayJsonTrojanReality() {
        val json = """
            {
              "outbounds": [{
                "tag": "trojan-out",
                "protocol": "trojan",
                "settings": {
                  "servers": [{ "address": "t.example.com", "port": 443, "password": "secret" }]
                },
                "streamSettings": {
                  "network": "grpc",
                  "security": "reality",
                  "realitySettings": {
                    "serverName": "www.example.com",
                    "publicKey": "PUB",
                    "shortId": "12ab",
                    "spiderX": "/",
                    "fingerprint": "safari"
                  },
                  "grpcSettings": { "serviceName": "grpcsvc", "multiMode": true }
                }
              }]
            }
        """.trimIndent()
        val p = success(LinkParser.parse(json))
        assertEquals("trojan-out", p.name)
        assertEquals(XrayProtocol.TROJAN, p.protocol)
        assertEquals("secret", p.password)
        assertEquals(XraySecurity.REALITY, p.security)
        assertEquals("PUB", p.publicKey)
        assertEquals("12ab", p.shortId)
        assertEquals("/", p.spiderX)
        assertEquals("safari", p.fingerprint)
        assertEquals(XrayNetwork.GRPC, p.network)
        assertEquals("grpcsvc", p.serviceName)
        assertEquals("multi", p.grpcMode)
    }

    @Test
    fun invalidInputsReturnFailureNotCrash() {
        val inputs = listOf(
            "",
            "   ",
            "halo dunia ini sampah",
            "vless://",
            "vless://uuid@host",
            "vless://uuid@host:99999",
            "vless://@host:443",
            "vmess://!!!bukanbase64!!!",
            "vmess://",
            "vmess://aGVsbG8=",
            "trojan://@host:443",
            "trojan://pass@host:abc",
            "{bukan json",
            """{"outbounds":[]}""",
            """{"outbounds":[{"protocol":"socks","settings":{}}]}""",
        )
        for (input in inputs) {
            val f = failure(LinkParser.parse(input))
            assertFalse("Pesan tidak boleh kosong untuk input: $input", f.message.isBlank())
        }
    }

    @Test
    fun failureMessageIsIndonesian() {
        val f = failure(LinkParser.parse("sampah"))
        assertTrue(f.message.contains("tidak", ignoreCase = true) || f.message.contains("Format", ignoreCase = true))
    }
}
