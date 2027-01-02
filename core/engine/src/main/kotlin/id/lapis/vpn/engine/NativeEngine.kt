package id.lapis.vpn.engine

import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayProfile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.ServerSocket

/**
 * Jembatan refleksi ke AAR Go (`gomobile bind`) dengan kelas `id.lapis.engine.LapisCore`
 * dan `id.lapis.engine.Listener`.
 *
 * Kontrak Go yang diharapkan (Workstream A):
 *   Start(profileJSON: String, settingsJSON: String, socksPort: Int, listener: Listener)
 *   Stop()
 *
 * Semua panggilan defensif: jika kelas/metode tidak ada atau melempar error,
 * start() mengembalikan Result.failure dan EngineProvider memakai LoopbackEngine.
 */
class NativeEngine(
    private val knownHostsFile: String = "",
    private val allowLoopbackFallback: Boolean = false,
) : Engine, TrafficMeter {
    private val _running = MutableStateFlow(false)
    override val running: StateFlow<Boolean> = _running.asStateFlow()
    private val _logs = MutableSharedFlow<LogEntry>(extraBufferCapacity = 64)
    override val logs: SharedFlow<LogEntry> = _logs.asSharedFlow()

    @Volatile
    override var socksPort: Int = 0
        private set

    @Volatile
    private var currentProfile: Profile? = null

    @Volatile
    private var listenerProxy: Any? = null

    @Volatile
    private var fallback: LoopbackEngine? = null

    @Volatile
    private var nativeRunning = false

    override fun totalBytes(): Long = fallback?.totalBytes() ?: 0L

    override suspend fun start(profile: Profile, settings: AppSettings): Result<Unit> {
        currentProfile = profile
        return try {
            val core = coreClass()
                ?: return startFallback(profile, settings, "kelas id.lapis.engine.LapisCore tidak ditemukan")
            val listenerClass = listenerClass()
                ?: return startFallback(profile, settings, "antarmuka id.lapis.engine.Listener tidak ditemukan")
            val port = freeLoopbackPort()
            val proxy = Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass),
                ListenerHandler(),
            )
            listenerProxy = proxy
            val method = findStartMethod(core, listenerClass)
                ?: return startFallback(profile, settings, "metode Start(...) tidak ditemukan di ${core.name}")
            val profileJson = profileJson(profile)
            val settingsJson = settingsJson(settings, knownHostsFile)
            if (nativeRunning) {
                invokeNativeStop()
                nativeRunning = false
            }
            try {
                method.invoke(null, profileJson, settingsJson, port, proxy)
            } catch (e: InvocationTargetException) {
                val cause = e.targetException ?: e
                return startFallback(profile, settings, cause.message ?: cause.javaClass.simpleName)
            }
            socksPort = port
            nativeRunning = true
            _running.value = true
            emit(LogLevel.INFO, "Engine native aktif · SOCKS5 127.0.0.1:$port")
            Result.success(Unit)
        } catch (t: Throwable) {
            startFallback(profile, settings, t.message ?: t.javaClass.simpleName)
        }
    }

    /**
     * Bila engine native gagal dimuat/dijalankan:
     * - build release: gagal apa adanya (tidak boleh pura-pura "Terhubung" dengan loopback).
     * - build debug (mis. emulator x86_64 tanpa libgojni): fallback ke LoopbackEngine
     *   yang jujur menolak semua CONNECT (paket tidak diteruskan).
     */
    private suspend fun startFallback(profile: Profile, settings: AppSettings, reason: String): Result<Unit> {
        if (!allowLoopbackFallback) {
            emit(LogLevel.ERROR, "Engine native gagal: $reason")
            _running.value = false
            socksPort = 0
            return Result.failure(IllegalStateException("Engine native gagal dimuat: $reason"))
        }
        emit(LogLevel.WARN, "Engine native gagal: $reason · beralih ke loopback (debug)")
        val fb = LoopbackEngine()
        fallback = fb
        val result = fb.start(profile, settings)
        if (result.isSuccess) {
            socksPort = fb.socksPort
            _running.value = true
            emit(LogLevel.WARN, "Engine native belum tersedia · mode loopback")
            emit(LogLevel.INFO, "SOCKS5 loopback 127.0.0.1:$socksPort")
            return Result.success(Unit)
        }
        fallback = null
        _running.value = false
        socksPort = 0
        return result
    }

    override suspend fun stop() {
        val fb = fallback
        fallback = null
        try {
            fb?.stop()
        } catch (_: Throwable) {
        }
        if (nativeRunning) {
            invokeNativeStop()
        }
        nativeRunning = false
        _running.value = false
        socksPort = 0
        listenerProxy = null
        emit(LogLevel.INFO, "Engine dihentikan")
    }

    private fun invokeNativeStop() {
        try {
            val core = coreClass()
            val method = core?.methods?.firstOrNull {
                (it.name == "Stop" || it.name == "stop") && it.parameterCount == 0
            }
            method?.invoke(null)
        } catch (_: Throwable) {
        }
    }

    private fun emit(level: LogLevel, message: String) {
        _logs.tryEmit(
            LogEntry(
                System.currentTimeMillis(),
                level,
                "engine",
                LogRedactor.redact(message, currentProfile),
            ),
        )
    }

    private inner class ListenerHandler : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            if (method.declaringClass == Any::class.java) {
                return when (method.name) {
                    "toString" -> "LapisEngineListener"
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.firstOrNull()
                    else -> null
                }
            }
            val strings = args?.filterIsInstance<String>().orEmpty()
            val text = strings.lastOrNull()
            if (text != null) {
                val levelText = if (strings.size >= 3) strings[0] else ""
                val level = when (levelText.lowercase()) {
                    "ok" -> LogLevel.OK
                    "warn", "warning" -> LogLevel.WARN
                    "error" -> LogLevel.ERROR
                    "info" -> LogLevel.INFO
                    else -> when {
                        text.contains("error", ignoreCase = true) || text.contains("gagal", ignoreCase = true) -> LogLevel.ERROR
                        text.contains("warn", ignoreCase = true) || text.contains("peringatan", ignoreCase = true) -> LogLevel.WARN
                        text.contains("ok", ignoreCase = true) || text.contains("aktif", ignoreCase = true) -> LogLevel.OK
                        else -> LogLevel.INFO
                    }
                }
                emit(level, text)
            }
            return defaultValue(method.returnType)
        }
    }

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        Boolean::class.javaPrimitiveType, java.lang.Boolean::class.java -> false
        Int::class.javaPrimitiveType, java.lang.Integer::class.java -> 0
        Long::class.javaPrimitiveType, java.lang.Long::class.java -> 0L
        Float::class.javaPrimitiveType, java.lang.Float::class.java -> 0f
        Double::class.javaPrimitiveType, java.lang.Double::class.java -> 0.0
        Short::class.javaPrimitiveType, java.lang.Short::class.java -> 0.toShort()
        Byte::class.javaPrimitiveType, java.lang.Byte::class.java -> 0.toByte()
        Char::class.javaPrimitiveType, java.lang.Character::class.java -> '\u0000'
        else -> null
    }

    companion object {
        private const val CORE_CLASS = "id.lapis.engine.LapisCore"
        private const val LISTENER_CLASS = "id.lapis.engine.Listener"

        fun isAvailable(): Boolean = try {
            val loader = NativeEngine::class.java.classLoader
            Class.forName(CORE_CLASS, false, loader)
            Class.forName(LISTENER_CLASS, false, loader)
            true
        } catch (_: Throwable) {
            false
        }

        private fun coreClass(): Class<*>? = try {
            Class.forName(CORE_CLASS)
        } catch (_: Throwable) {
            null
        }

        private fun listenerClass(): Class<*>? = try {
            Class.forName(LISTENER_CLASS)
        } catch (_: Throwable) {
            null
        }

        private fun findStartMethod(core: Class<*>, listenerClass: Class<*>): Method? =
            core.methods.firstOrNull { m ->
                (m.name == "Start" || m.name == "start") &&
                    java.lang.reflect.Modifier.isStatic(m.modifiers) &&
                    m.parameterCount == 4 &&
                    m.parameterTypes[0] == String::class.java &&
                    m.parameterTypes[1] == String::class.java &&
                    (m.parameterTypes[2] == Int::class.javaPrimitiveType || m.parameterTypes[2] == Int::class.javaObjectType) &&
                    m.parameterTypes[3].isAssignableFrom(listenerClass)
            }

        private fun freeLoopbackPort(): Int =
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

        fun profileJson(profile: Profile): String {
            val o = JSONObject()
            o.put("id", profile.id)
            o.put("name", profile.name)
            o.put("type", profile.type.name)
            o.put("latencyMs", profile.latencyMs ?: JSONObject.NULL)
            when (profile) {
                is SshProfile -> {
                    o.put("host", profile.host)
                    o.put("port", profile.port)
                    o.put("username", profile.username)
                    o.put("password", profile.password)
                    o.put("mode", profile.mode.name)
                    o.put("payload", profile.payload)
                    o.put("sni", profile.sni)
                    o.put("verifyCertificate", profile.verifyCertificate)
                    o.put("proxyType", profile.proxyType.name)
                    o.put("proxy", profile.proxy)
                }
                is XrayProfile -> {
                    o.put("address", profile.address)
                    o.put("port", profile.port)
                    o.put("protocol", profile.protocol.name)
                    o.put("uuid", profile.uuid)
                    o.put("password", profile.password)
                    o.put("encryption", profile.encryption)
                    o.put("vmessSecurity", profile.vmessSecurity)
                    o.put("flow", profile.flow)
                    o.put("network", profile.network.name)
                    o.put("host", profile.host)
                    o.put("path", profile.path)
                    o.put("headerType", profile.headerType)
                    o.put("grpcMode", profile.grpcMode)
                    o.put("serviceName", profile.serviceName)
                    o.put("authority", profile.authority)
                    o.put("xhttpMode", profile.xhttpMode)
                    o.put("security", profile.security.name)
                    o.put("sni", profile.sni)
                    o.put("fingerprint", profile.fingerprint)
                    o.put("alpn", profile.alpn)
                    o.put("allowInsecure", profile.allowInsecure)
                    o.put("publicKey", profile.publicKey)
                    o.put("shortId", profile.shortId)
                    o.put("spiderX", profile.spiderX)
                    o.put("mldsa65Verify", profile.mldsa65Verify)
                    o.put("muxEnabled", profile.muxEnabled)
                    o.put("muxMaxInnerConns", profile.muxMaxInnerConns)
                    o.put("muxMaxReuseTimes", profile.muxMaxReuseTimes ?: JSONObject.NULL)
                    o.put("muxXudpMaxInnerConns", profile.muxXudpMaxInnerConns)
                    o.put("muxXudpMaxReuseTimes", profile.muxXudpMaxReuseTimes ?: JSONObject.NULL)
                    o.put("muxXudpProxyUdp443", profile.muxXudpProxyUdp443)
                }
            }
            return o.toString()
        }

        fun settingsJson(settings: AppSettings, knownHostsFile: String = ""): String {
            val o = JSONObject()
            o.put("proxyType", settings.proxyType.name)
            o.put("proxyDefault", settings.proxyDefault)
            o.put("compressionEnabled", settings.compressionEnabled)
            o.put("sshBits", settings.sshBits)
            o.put("autoReconnect", settings.autoReconnect)
            o.put("autoConnect", settings.autoConnect)
            o.put("killSwitch", settings.killSwitch)
            o.put("udpgwEnabled", settings.udpgwEnabled)
            o.put("udpgwHost", settings.udpgwHost)
            o.put("udpgwPort", settings.udpgwPort)
            // Verifikasi host key SSH (TOFU) — file di filesDir aplikasi.
            o.put("knownHostsFile", knownHostsFile)
            return o.toString()
        }
    }
}
