package id.lapis.vpn.data

import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.ProxyType
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity

object SeedData {
    const val ACTIVE_ID = "sg-inject"
    const val MOCK_UUID = "8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01"

    val profiles: List<Profile> = listOf(
        SshProfile(
            id = "sg-inject",
            name = "SG Inject",
            host = "sg01.lapis.net",
            port = 443,
            username = "lapis-sg",
            password = "rahasia123",
            mode = SshMode.PROXY,
            payload = ProfileRules.DEFAULT_PAYLOAD,
            proxy = "m.facebook.com:8080",
            latencyMs = 24,
        ),
        XrayProfile(
            id = "sg-xray",
            name = "SG Xray",
            address = "sg01.lapis.net",
            port = 443,
            protocol = XrayProtocol.VLESS,
            uuid = MOCK_UUID,
            encryption = "none",
            network = XrayNetwork.WS,
            host = "sg01.lapis.net",
            path = "/ws",
            security = XraySecurity.TLS,
            sni = "www.cloudflare.com",
            latencyMs = 28,
        ),
        SshProfile(
            id = "sg-sni",
            name = "SG SNI",
            host = "sg01.lapis.net",
            port = 443,
            username = "lapis-sg",
            password = "rahasia123",
            mode = SshMode.SNI,
            sni = "m.facebook.com",
            latencyMs = 42,
        ),
        SshProfile(
            id = "rumah-ubuntu",
            name = "Rumah Ubuntu",
            host = "rumah.lapis.net",
            port = 443,
            username = "ubuntu",
            password = "rahasia123",
            mode = SshMode.DIRECT,
            latencyMs = 36,
        ),
        SshProfile(
            id = "jakarta-02",
            name = "Jakarta 02",
            host = "jkt02.lapis.net",
            port = 443,
            username = "lapis-id",
            password = "rahasia123",
            mode = SshMode.DIRECT,
            latencyMs = 12,
        ),
        XrayProfile(
            id = "tokyo-03",
            name = "Tokyo 03",
            address = "tyo03.lapis.net",
            port = 443,
            protocol = XrayProtocol.VLESS,
            uuid = MOCK_UUID,
            encryption = "none",
            network = XrayNetwork.WS,
            host = "tyo03.lapis.net",
            path = "/ws",
            security = XraySecurity.TLS,
            sni = "www.cloudflare.com",
            latencyMs = 54,
        ),
        SshProfile(
            id = "frankfurt-01",
            name = "Frankfurt 01",
            host = "fra01.lapis.net",
            port = 443,
            username = "lapis-eu",
            password = "rahasia123",
            mode = SshMode.DIRECT,
            latencyMs = 162,
        ),
    )
}
