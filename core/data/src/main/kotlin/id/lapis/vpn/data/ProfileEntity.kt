package id.lapis.vpn.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Satu tabel untuk semua profil (Xray + SSH). Field rahasia (uuidEnc, passwordEnc)
 * selalu dalam bentuk terenkripsi SecretCipher.
 */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val address: String,
    val port: Int,
    val protocol: String = "VLESS",
    val uuidEnc: String = "",
    val passwordEnc: String = "",
    val encryption: String = "none",
    val vmessSecurity: String = "auto",
    val flow: String = "",
    val network: String = "TCP",
    val host: String = "",
    val path: String = "",
    val headerType: String = "none",
    val grpcMode: String = "gun",
    val serviceName: String = "",
    val authority: String = "",
    val xhttpMode: String = "auto",
    val security: String = "NONE",
    val sni: String = "",
    val fingerprint: String = "chrome",
    val alpn: String = "",
    val allowInsecure: Boolean = false,
    val publicKey: String = "",
    val shortId: String = "",
    val spiderX: String = "",
    val mldsa65Verify: String = "",
    val muxEnabled: Boolean = false,
    val muxMaxInnerConns: Int = 8,
    val muxMaxReuseTimes: Int? = null,
    val muxXudpMaxInnerConns: Int = 8,
    val muxXudpMaxReuseTimes: Int? = null,
    val muxXudpProxyUdp443: String = "reject",
    val latencyMs: Int? = null,
    val sshUsername: String = "",
    val sshMode: String = "DIRECT",
    val sshPayload: String = "",
    val sshVerifyCertificate: Boolean = false,
    val sshProxyType: String = "HTTP",
    val sshProxy: String = "",
    val sortOrder: Int = 0,
    val isActive: Boolean = false,
)
