package id.lapis.vpn.data

import id.lapis.vpn.model.ImportResult
import id.lapis.vpn.model.XrayImporter
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID

/**
 * Parser link Xray (vless://, vmess://, trojan://) dan JSON Xray.
 * Tidak pernah melempar exception ke pemanggil; semua kegagalan jadi ImportResult.Failure.
 */
object LinkParser : XrayImporter {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun parse(input: String, fallbackName: String): ImportResult {
        val text = input.trim()
        if (text.isEmpty()) return ImportResult.Failure("Link atau JSON kosong")
        return try {
            when {
                text.startsWith("vless://", ignoreCase = true) -> parseVless(text, fallbackName)
                text.startsWith("vmess://", ignoreCase = true) -> parseVmess(text, fallbackName)
                text.startsWith("trojan://", ignoreCase = true) -> parseTrojan(text, fallbackName)
                text.startsWith("{") -> parseXrayJson(text, fallbackName)
                else -> ImportResult.Failure(
                    "Format tidak dikenali. Gunakan link vless://, vmess://, trojan://, atau JSON Xray."
                )
            }
        } catch (e: Exception) {
            ImportResult.Failure("Gagal membaca input: ${e.message ?: "format tidak valid"}")
        }
    }

    private fun parseVless(input: String, fallbackName: String): ImportResult {
        val link = splitLink(input, "vless://")
            ?: return ImportResult.Failure("Link VLESS tidak valid: host dan port wajib ada")
        val uuid = percentDecode(link.userInfo).trim()
        if (uuid.isEmpty()) return ImportResult.Failure("Link VLESS tidak memiliki UUID")
        val p = link.params
        val network = parseNetwork(p["type"] ?: p["network"])
        val security = parseSecurity(p["security"], XraySecurity.NONE)
        val mode = p["mode"]
        return ImportResult.Success(
            XrayProfile(
                id = newId(),
                name = link.name(fallbackName),
                address = link.host,
                port = link.port,
                protocol = XrayProtocol.VLESS,
                uuid = uuid,
                encryption = p["encryption"]?.ifBlank { null } ?: "none",
                flow = p["flow"] ?: "",
                network = network,
                host = p["host"] ?: "",
                path = p["path"] ?: "",
                headerType = p["headertype"] ?: "none",
                grpcMode = if (network == XrayNetwork.GRPC) mode?.ifBlank { null } ?: "gun" else "gun",
                serviceName = p["servicename"] ?: "",
                authority = p["authority"] ?: "",
                xhttpMode = if (network == XrayNetwork.XHTTP) mode?.ifBlank { null } ?: "auto" else "auto",
                security = security,
                sni = p["sni"] ?: p["peer"] ?: "",
                fingerprint = p["fp"]?.ifBlank { null } ?: "chrome",
                alpn = p["alpn"] ?: "",
                allowInsecure = isTrue(p["allowinsecure"] ?: p["insecure"] ?: p["allow_insecure"]),
                publicKey = p["pbk"] ?: p["publickey"] ?: "",
                shortId = p["sid"] ?: p["shortid"] ?: "",
                spiderX = p["spx"] ?: p["spiderx"] ?: "",
                mldsa65Verify = p["pqv"] ?: p["mldsa65verify"] ?: "",
                muxEnabled = isTrue(p["mux"] ?: p["muxenabled"] ?: p["mux.enabled"]),
                muxMaxInnerConns = parseInt(p["muxmaxinnerconns"] ?: p["mux.concurrency"] ?: p["maxinnerconns"], 8),
                muxMaxReuseTimes = parseIntOrNull(p["muxmaxreusetimes"] ?: p["mux.maxreusetimes"] ?: p["maxreusetimes"]),
                muxXudpMaxInnerConns = parseInt(p["muxxudpmaxinnerconns"] ?: p["mux.xudpconcurrency"], 8),
                muxXudpMaxReuseTimes = parseIntOrNull(p["muxxudpmaxreusetimes"] ?: p["mux.xudpmaxreusetimes"]),
                muxXudpProxyUdp443 = p["muxxudpproxyudp443"] ?: p["mux.xudpproxyudp443"] ?: "reject",
            )
        )
    }

    private fun parseTrojan(input: String, fallbackName: String): ImportResult {
        val link = splitLink(input, "trojan://")
            ?: return ImportResult.Failure("Link Trojan tidak valid: host dan port wajib ada")
        val password = percentDecode(link.userInfo)
        if (password.isBlank()) return ImportResult.Failure("Link Trojan tidak memiliki password")
        val p = link.params
        val network = parseNetwork(p["type"] ?: p["network"])
        val security = parseSecurity(p["security"], XraySecurity.TLS)
        val mode = p["mode"]
        return ImportResult.Success(
            XrayProfile(
                id = newId(),
                name = link.name(fallbackName),
                address = link.host,
                port = link.port,
                protocol = XrayProtocol.TROJAN,
                uuid = "",
                password = password,
                encryption = p["encryption"]?.ifBlank { null } ?: "none",
                flow = p["flow"] ?: "",
                network = network,
                host = p["host"] ?: "",
                path = p["path"] ?: "",
                headerType = p["headertype"] ?: "none",
                grpcMode = if (network == XrayNetwork.GRPC) mode?.ifBlank { null } ?: "gun" else "gun",
                serviceName = p["servicename"] ?: "",
                authority = p["authority"] ?: "",
                xhttpMode = if (network == XrayNetwork.XHTTP) mode?.ifBlank { null } ?: "auto" else "auto",
                security = security,
                sni = p["sni"] ?: p["peer"] ?: "",
                fingerprint = p["fp"]?.ifBlank { null } ?: "chrome",
                alpn = p["alpn"] ?: "",
                allowInsecure = isTrue(p["allowinsecure"] ?: p["insecure"] ?: p["allow_insecure"]),
                publicKey = p["pbk"] ?: p["publickey"] ?: "",
                shortId = p["sid"] ?: p["shortid"] ?: "",
                spiderX = p["spx"] ?: p["spiderx"] ?: "",
                mldsa65Verify = p["pqv"] ?: p["mldsa65verify"] ?: "",
                muxEnabled = isTrue(p["mux"] ?: p["muxenabled"] ?: p["mux.enabled"]),
                muxMaxInnerConns = parseInt(p["muxmaxinnerconns"] ?: p["mux.concurrency"] ?: p["maxinnerconns"], 8),
                muxMaxReuseTimes = parseIntOrNull(p["muxmaxreusetimes"] ?: p["mux.maxreusetimes"] ?: p["maxreusetimes"]),
                muxXudpMaxInnerConns = parseInt(p["muxxudpmaxinnerconns"] ?: p["mux.xudpconcurrency"], 8),
                muxXudpMaxReuseTimes = parseIntOrNull(p["muxxudpmaxreusetimes"] ?: p["mux.xudpmaxreusetimes"]),
                muxXudpProxyUdp443 = p["muxxudpproxyudp443"] ?: p["mux.xudpproxyudp443"] ?: "reject",
            )
        )
    }

    private fun parseVmess(input: String, fallbackName: String): ImportResult {
        val payload = input.substring("vmess://".length).trim()
        if (payload.isEmpty()) return ImportResult.Failure("Link VMess kosong")
        val decoded = decodeBase64(payload)
            ?: return ImportResult.Failure("Link VMess tidak valid: base64 rusak")
        val obj = try {
            json.parseToJsonElement(decoded) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return ImportResult.Failure("Link VMess tidak valid: isi bukan JSON objek")
        val address = obj.str("add")
            ?: return ImportResult.Failure("Link VMess tidak memiliki alamat server")
        val port = obj.int("port")
            ?: return ImportResult.Failure("Port VMess tidak valid")
        if (port !in 1..65535) return ImportResult.Failure("Port VMess tidak valid (1-65535)")
        val uuid = obj.str("id")
            ?: return ImportResult.Failure("Link VMess tidak memiliki UUID")
        val network = parseNetwork(obj.str("net"))
        val mode = obj.str("mode")
        val tls = obj.str("tls")?.lowercase()
        val security = when (tls) {
            "tls" -> XraySecurity.TLS
            "reality" -> XraySecurity.REALITY
            else -> XraySecurity.NONE
        }
        val path = obj.str("path") ?: ""
        val rawType = obj.str("type")
        val headerType = if (network == XrayNetwork.TCP || rawType == "none" || rawType == "http") {
            rawType ?: "none"
        } else {
            "none"
        }
        return ImportResult.Success(
            XrayProfile(
                id = newId(),
                name = obj.str("ps") ?: fallbackName,
                address = address,
                port = port,
                protocol = XrayProtocol.VMESS,
                uuid = uuid,
                encryption = "none",
                vmessSecurity = obj.str("scy") ?: obj.str("security") ?: "auto",
                network = network,
                host = obj.str("host") ?: "",
                path = if (network == XrayNetwork.GRPC) "" else path,
                headerType = headerType,
                grpcMode = if (network == XrayNetwork.GRPC) mode?.ifBlank { null } ?: "gun" else "gun",
                serviceName = if (network == XrayNetwork.GRPC) obj.str("serviceName") ?: path else obj.str("serviceName") ?: "",
                authority = obj.str("authority") ?: "",
                xhttpMode = if (network == XrayNetwork.XHTTP) mode?.ifBlank { null } ?: "auto" else "auto",
                security = security,
                sni = obj.str("sni") ?: obj.str("peer") ?: "",
                fingerprint = obj.str("fp")?.ifBlank { null } ?: "chrome",
                alpn = obj.strOrArray("alpn") ?: "",
                allowInsecure = obj.bool("allowInsecure") ?: obj.bool("allowinsecure")
                    ?: obj.bool("skip-cert-verify") ?: false,
                publicKey = obj.str("pbk") ?: obj.str("publicKey") ?: "",
                shortId = obj.str("sid") ?: obj.str("shortId") ?: "",
                spiderX = obj.str("spx") ?: obj.str("spiderX") ?: "",
                mldsa65Verify = obj.str("pqv") ?: obj.str("mldsa65Verify") ?: "",
            )
        )
    }

    private fun parseXrayJson(text: String, fallbackName: String): ImportResult {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return ImportResult.Failure("JSON Xray tidak valid")
        val outbounds = (root["outbounds"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            ?: return ImportResult.Failure("JSON Xray tidak memiliki outbounds")
        val supported = setOf("vless", "vmess", "trojan")
        val outbound = outbounds.firstOrNull { it.str("protocol")?.lowercase() in supported }
            ?: return ImportResult.Failure("JSON Xray tidak memiliki outbound VLESS, VMess, atau Trojan")
        val protocolName = outbound.str("protocol")!!.lowercase()
        val protocol = when (protocolName) {
            "vless" -> XrayProtocol.VLESS
            "vmess" -> XrayProtocol.VMESS
            else -> XrayProtocol.TROJAN
        }
        val settings = outbound["settings"] as? JsonObject
            ?: return ImportResult.Failure("Outbound Xray tidak memiliki settings")
        val stream = outbound["streamSettings"] as? JsonObject

        val address: String
        val port: Int
        var uuid = ""
        var password = ""
        var flow = ""
        var encryption = "none"
        var vmessSecurity = "auto"

        if (protocol == XrayProtocol.TROJAN) {
            val server = (settings["servers"] as? JsonArray)?.firstOrNull() as? JsonObject
                ?: return ImportResult.Failure("Outbound Trojan tidak memiliki servers")
            address = server.str("address") ?: return ImportResult.Failure("Alamat server Trojan kosong")
            port = server.int("port") ?: return ImportResult.Failure("Port server Trojan tidak valid")
            password = server.str("password") ?: ""
            if (password.isBlank()) return ImportResult.Failure("Password Trojan kosong")
        } else {
            val vnext = (settings["vnext"] as? JsonArray)?.firstOrNull() as? JsonObject
                ?: return ImportResult.Failure("Outbound ${protocol.label} tidak memiliki vnext")
            address = vnext.str("address") ?: return ImportResult.Failure("Alamat server kosong")
            port = vnext.int("port") ?: return ImportResult.Failure("Port server tidak valid")
            val user = (vnext["users"] as? JsonArray)?.firstOrNull() as? JsonObject
                ?: return ImportResult.Failure("Outbound ${protocol.label} tidak memiliki users")
            uuid = user.str("id") ?: ""
            password = user.str("password") ?: ""
            if (uuid.isBlank()) return ImportResult.Failure("UUID ${protocol.label} kosong")
            if (protocol == XrayProtocol.VLESS) {
                encryption = user.str("encryption") ?: "none"
                flow = user.str("flow") ?: ""
            } else {
                vmessSecurity = user.str("security") ?: "auto"
            }
        }
        if (port !in 1..65535) return ImportResult.Failure("Port server tidak valid (1-65535)")

        val network = parseNetwork(stream?.str("network"))
        val security = parseSecurity(stream?.str("security"), XraySecurity.NONE)
        val tls = stream?.get("tlsSettings") as? JsonObject
        val reality = stream?.get("realitySettings") as? JsonObject
        val ws = stream?.get("wsSettings") as? JsonObject
        val grpc = stream?.get("grpcSettings") as? JsonObject
        val httpupgrade = stream?.get("httpupgradeSettings") as? JsonObject
        val xhttp = (stream?.get("xhttpSettings") ?: stream?.get("splithttpSettings")) as? JsonObject
        val http = stream?.get("httpSettings") as? JsonObject
        val tcp = stream?.get("tcpSettings") as? JsonObject
        val tcpHeader = tcp?.get("header") as? JsonObject
        val tcpRequest = tcpHeader?.get("request") as? JsonObject

        var host = ""
        var path = ""
        var headerType = "none"
        var grpcMode = "gun"
        var serviceName = ""
        var authority = ""
        var xhttpMode = "auto"

        when (network) {
            XrayNetwork.WS -> {
                host = headerHost(ws) ?: ws?.str("host") ?: ""
                path = ws?.str("path") ?: ""
            }
            XrayNetwork.GRPC -> {
                serviceName = grpc?.str("serviceName") ?: ""
                authority = grpc?.str("authority") ?: ""
                grpcMode = when {
                    grpc?.bool("multiMode") == true -> "multi"
                    else -> grpc?.str("mode") ?: "gun"
                }
            }
            XrayNetwork.HTTPUPGRADE -> {
                host = headerHost(httpupgrade) ?: httpupgrade?.str("host") ?: ""
                path = httpupgrade?.str("path") ?: ""
            }
            XrayNetwork.XHTTP -> {
                xhttpMode = xhttp?.str("mode") ?: "auto"
                host = headerHost(xhttp) ?: xhttp?.str("host") ?: ""
                path = xhttp?.str("path") ?: ""
            }
            XrayNetwork.H2 -> {
                host = http?.strOrArray("host") ?: ""
                path = http?.str("path") ?: ""
            }
            XrayNetwork.TCP -> {
                headerType = tcpHeader?.str("type") ?: "none"
                host = headerHost(tcpRequest) ?: ""
                path = tcpRequest?.str("path") ?: ""
            }
        }

        val mux = (outbound["mux"] as? JsonObject) ?: (root["mux"] as? JsonObject)
        val name = outbound.str("remarks") ?: root.str("remarks")
            ?: outbound.str("tag")?.takeIf {
                !it.equals("proxy", ignoreCase = true) && !it.equals("out", ignoreCase = true)
            }
            ?: fallbackName

        return ImportResult.Success(
            XrayProfile(
                id = newId(),
                name = name,
                address = address,
                port = port,
                protocol = protocol,
                uuid = uuid,
                password = password,
                encryption = encryption,
                vmessSecurity = vmessSecurity,
                flow = flow,
                network = network,
                host = host,
                path = path,
                headerType = headerType,
                grpcMode = grpcMode,
                serviceName = serviceName,
                authority = authority,
                xhttpMode = xhttpMode,
                security = security,
                sni = reality?.str("serverName") ?: tls?.str("serverName")
                    ?: reality?.str("sni") ?: tls?.str("sni") ?: "",
                fingerprint = reality?.str("fingerprint") ?: tls?.str("fingerprint") ?: "chrome",
                alpn = reality?.strOrArray("alpn") ?: tls?.strOrArray("alpn") ?: "",
                allowInsecure = reality?.bool("allowInsecure") ?: tls?.bool("allowInsecure") ?: false,
                publicKey = reality?.str("publicKey") ?: "",
                shortId = reality?.str("shortId") ?: "",
                spiderX = reality?.str("spiderX") ?: "",
                mldsa65Verify = reality?.str("mldsa65Verify") ?: "",
                muxEnabled = mux?.bool("enabled") ?: false,
                muxMaxInnerConns = mux?.int("maxConcurrency") ?: mux?.int("concurrency")
                    ?: mux?.int("maxInnerConns") ?: 8,
                muxMaxReuseTimes = mux?.int("maxReuseTimes") ?: mux?.int("maxReuseTimes"),
                muxXudpMaxInnerConns = mux?.int("xudpConcurrency") ?: 8,
                muxXudpMaxReuseTimes = mux?.int("xudpMaxReuseTimes"),
                muxXudpProxyUdp443 = mux?.str("xudpProxyUDP443") ?: "reject",
            )
        )
    }

    private fun headerHost(obj: JsonObject?): String? {
        val headers = obj?.get("headers") as? JsonObject ?: return null
        return headers.strOrArray("Host") ?: headers.strOrArray("host")
    }

    private data class RawLink(
        val userInfo: String,
        val host: String,
        val port: Int,
        val params: Map<String, String>,
        val fragment: String,
    ) {
        fun name(fallback: String): String = fragment.trim().ifEmpty { fallback }
    }

    private fun splitLink(input: String, prefix: String): RawLink? {
        val rest = input.substring(prefix.length)
        val hashIdx = rest.indexOf('#')
        val beforeHash = if (hashIdx >= 0) rest.substring(0, hashIdx) else rest
        val fragment = if (hashIdx >= 0) percentDecode(rest.substring(hashIdx + 1)) else ""
        val qIdx = beforeHash.indexOf('?')
        val authorityPart = if (qIdx >= 0) beforeHash.substring(0, qIdx) else beforeHash
        val queryPart = if (qIdx >= 0) beforeHash.substring(qIdx + 1) else ""
        val params = parseQuery(queryPart)

        val at = authorityPart.lastIndexOf('@')
        if (at <= 0) return null
        val userInfo = authorityPart.substring(0, at)
        val hostPort = authorityPart.substring(at + 1).trim().trimEnd('/')
        if (hostPort.isEmpty()) return null

        val host: String
        val portStr: String
        if (hostPort.startsWith("[")) {
            val end = hostPort.indexOf(']')
            if (end <= 1 || end + 1 >= hostPort.length || hostPort[end + 1] != ':') return null
            host = hostPort.substring(1, end)
            portStr = hostPort.substring(end + 2)
        } else {
            val colon = hostPort.lastIndexOf(':')
            if (colon <= 0 || colon >= hostPort.length - 1) return null
            host = hostPort.substring(0, colon)
            portStr = hostPort.substring(colon + 1)
        }
        val port = portStr.toIntOrNull() ?: return null
        if (host.isBlank() || port !in 1..65535) return null
        return RawLink(userInfo, host, port, params, fragment)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (part in query.split('&')) {
            if (part.isEmpty()) continue
            val idx = part.indexOf('=')
            val key = percentDecode(if (idx < 0) part else part.substring(0, idx)).lowercase()
            val value = if (idx < 0) "" else percentDecode(part.substring(idx + 1))
            result[key] = value
        }
        return result
    }

    private fun parseNetwork(value: String?): XrayNetwork = when (value?.trim()?.lowercase()) {
        "ws" -> XrayNetwork.WS
        "grpc" -> XrayNetwork.GRPC
        "httpupgrade" -> XrayNetwork.HTTPUPGRADE
        "xhttp", "splithttp" -> XrayNetwork.XHTTP
        "h2", "http" -> XrayNetwork.H2
        else -> XrayNetwork.TCP
    }

    private fun parseSecurity(value: String?, default: XraySecurity): XraySecurity =
        when (value?.trim()?.lowercase()) {
            "tls" -> XraySecurity.TLS
            "reality" -> XraySecurity.REALITY
            "none", "" -> if (value.isNullOrEmpty()) default else XraySecurity.NONE
            null -> default
            else -> XraySecurity.NONE
        }

    private fun isTrue(value: String?): Boolean {
        val v = value?.trim()?.lowercase() ?: return false
        return v == "1" || v == "true" || v == "yes" || v == "on"
    }

    private fun parseInt(value: String?, default: Int): Int =
        value?.trim()?.toIntOrNull() ?: default

    private fun parseIntOrNull(value: String?): Int? = value?.trim()?.toIntOrNull()

    private fun percentDecode(value: String): String {
        if ('%' !in value) return value
        val bytes = value.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream(bytes.size)
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            if (b == '%'.code && i + 2 < bytes.size) {
                val hi = hexValue(bytes[i + 1].toInt() and 0xFF)
                val lo = hexValue(bytes[i + 2].toInt() and 0xFF)
                if (hi >= 0 && lo >= 0) {
                    out.write(hi * 16 + lo)
                    i += 3
                    continue
                }
            }
            out.write(b)
            i++
        }
        return out.toString("UTF-8")
    }

    private fun hexValue(c: Int): Int = when (c) {
        in '0'.code..'9'.code -> c - '0'.code
        in 'a'.code..'f'.code -> c - 'a'.code + 10
        in 'A'.code..'F'.code -> c - 'A'.code + 10
        else -> -1
    }

    private fun decodeBase64(input: String): String? {
        val compact = input.filterNot { it.isWhitespace() }
        if (compact.isEmpty()) return null
        val normalized = compact.replace('-', '+').replace('_', '/').trimEnd('=')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        return try {
            val bytes = Base64.getDecoder().decode(padded)
            String(bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun newId(): String = UUID.randomUUID().toString()

    private fun JsonObject.str(key: String): String? {
        val el = get(key) ?: return null
        if (el !is JsonPrimitive || el is JsonNull) return null
        return el.content.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.int(key: String): Int? = str(key)?.trim()?.toIntOrNull()

    private fun JsonObject.bool(key: String): Boolean? {
        val el = get(key) ?: return null
        if (el !is JsonPrimitive || el is JsonNull) return null
        return if (el.isString) {
            val v = el.content.trim().lowercase()
            v == "1" || v == "true" || v == "yes" || v == "on"
        } else {
            el.content.trim().lowercase() == "true" || el.content.trim() == "1"
        }
    }

    private fun JsonObject.strOrArray(key: String): String? {
        val el = get(key) ?: return null
        return when (el) {
            is JsonArray -> el.mapNotNull { item ->
                (item as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }
            }.joinToString(",").takeIf { it.isNotBlank() }
            is JsonPrimitive -> if (el is JsonNull) null else el.content.takeIf { it.isNotBlank() }
            else -> null
        }
    }
}
