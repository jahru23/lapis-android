package id.lapis.vpn.data

import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProxyType
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayNetwork
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import id.lapis.vpn.model.XraySecurity

internal fun Profile.toEntity(
    cipher: SecretCipher,
    sortOrder: Int,
    isActive: Boolean,
): ProfileEntity = when (this) {
    is XrayProfile -> ProfileEntity(
        id = id,
        name = name,
        type = "XRAY",
        address = address,
        port = port,
        protocol = protocol.name,
        uuidEnc = cipher.encrypt(uuid),
        passwordEnc = cipher.encrypt(password),
        encryption = encryption,
        vmessSecurity = vmessSecurity,
        flow = flow,
        network = network.name,
        host = host,
        path = path,
        headerType = headerType,
        grpcMode = grpcMode,
        serviceName = serviceName,
        authority = authority,
        xhttpMode = xhttpMode,
        security = security.name,
        sni = sni,
        fingerprint = fingerprint,
        alpn = alpn,
        allowInsecure = allowInsecure,
        publicKey = publicKey,
        shortId = shortId,
        spiderX = spiderX,
        mldsa65Verify = mldsa65Verify,
        muxEnabled = muxEnabled,
        muxMaxInnerConns = muxMaxInnerConns,
        muxMaxReuseTimes = muxMaxReuseTimes,
        muxXudpMaxInnerConns = muxXudpMaxInnerConns,
        muxXudpMaxReuseTimes = muxXudpMaxReuseTimes,
        muxXudpProxyUdp443 = muxXudpProxyUdp443,
        latencyMs = latencyMs,
        sortOrder = sortOrder,
        isActive = isActive,
    )

    is SshProfile -> ProfileEntity(
        id = id,
        name = name,
        type = "SSH",
        address = host,
        port = port,
        uuidEnc = "",
        passwordEnc = cipher.encrypt(password),
        sni = sni,
        latencyMs = latencyMs,
        sshUsername = username,
        sshMode = mode.name,
        sshPayload = payload,
        sshVerifyCertificate = verifyCertificate,
        sshProxyType = proxyType.name,
        sshProxy = proxy,
        sortOrder = sortOrder,
        isActive = isActive,
    )
}

internal fun ProfileEntity.toProfile(cipher: SecretCipher): Profile = when (type) {
    "SSH" -> SshProfile(
        id = id,
        name = name,
        host = address,
        port = port,
        username = sshUsername,
        password = cipher.decrypt(passwordEnc),
        mode = enumOrDefault(sshMode, SshMode.DIRECT),
        payload = sshPayload,
        sni = sni,
        verifyCertificate = sshVerifyCertificate,
        proxyType = enumOrDefault(sshProxyType, ProxyType.HTTP),
        proxy = sshProxy,
        latencyMs = latencyMs,
    )

    else -> XrayProfile(
        id = id,
        name = name,
        address = address,
        port = port,
        protocol = enumOrDefault(protocol, XrayProtocol.VLESS),
        uuid = cipher.decrypt(uuidEnc),
        password = cipher.decrypt(passwordEnc),
        encryption = encryption,
        vmessSecurity = vmessSecurity,
        flow = flow,
        network = enumOrDefault(network, XrayNetwork.TCP),
        host = host,
        path = path,
        headerType = headerType,
        grpcMode = grpcMode,
        serviceName = serviceName,
        authority = authority,
        xhttpMode = xhttpMode,
        security = enumOrDefault(security, XraySecurity.NONE),
        sni = sni,
        fingerprint = fingerprint,
        alpn = alpn,
        allowInsecure = allowInsecure,
        publicKey = publicKey,
        shortId = shortId,
        spiderX = spiderX,
        mldsa65Verify = mldsa65Verify,
        muxEnabled = muxEnabled,
        muxMaxInnerConns = muxMaxInnerConns,
        muxMaxReuseTimes = muxMaxReuseTimes,
        muxXudpMaxInnerConns = muxXudpMaxInnerConns,
        muxXudpMaxReuseTimes = muxXudpMaxReuseTimes,
        muxXudpProxyUdp443 = muxXudpProxyUdp443,
        latencyMs = latencyMs,
    )
}

private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
