package id.lapis.vpn.engine

import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.ProfileRules
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayProfile
import id.lapis.vpn.model.XrayProtocol
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

class LoopbackEngineTest {
    private val ssh = SshProfile(
        id = "sg-inject",
        name = "SG Inject",
        host = "sg01.lapis.net",
        port = 443,
        username = "lapis-sg",
        password = "rahasia123",
        mode = SshMode.PROXY,
        proxy = "m.facebook.com:8080",
        latencyMs = 24,
    )

    @Test
    fun startOpensLoopbackSocksAndRejectsConnect() = runBlocking {
        val engine = LoopbackEngine()
        val logDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(3_000) { engine.logs.take(4).toList() }
        }
        val result = engine.start(ssh, AppSettings())
        assertTrue(result.isSuccess)
        assertTrue(engine.running.value)
        val port = engine.socksPort
        assertTrue(port in 1..65535)

        Socket().use { socket ->
            socket.connect(InetSocketAddress("127.0.0.1", port), 2_000)
            socket.soTimeout = 2_000
            val out = socket.getOutputStream()
            val input = DataInputStream(socket.getInputStream())
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            assertEquals(0x05, input.readUnsignedByte())
            assertEquals(0x00, input.readUnsignedByte())
            // CONNECT 127.0.0.1:80
            out.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 127, 0, 0, 1, 0, 80))
            out.flush()
            val reply = ByteArray(10)
            input.readFully(reply)
            assertEquals(0x05, reply[0].toInt())
            assertEquals(0x01, reply[1].toInt()) // general failure
        }

        val logs = logDeferred.await()
        assertEquals(4, logs.size)
        assertTrue(logs.any { it.level == LogLevel.WARN && it.message.contains("loopback") })
        assertFalse(logs.any { it.message.contains("rahasia123") })

        engine.stop()
        assertFalse(engine.running.value)
        assertEquals(0, engine.socksPort)
        var closed = false
        try {
            Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 500) }
        } catch (_: ConnectException) {
            closed = true
        } catch (_: IOException) {
            closed = true
        }
        assertTrue("port loopback harus tertutup setelah stop()", closed)
    }

    @Test
    fun startIsRestartable() = runBlocking {
        val engine = LoopbackEngine()
        assertTrue(engine.start(ssh, AppSettings()).isSuccess)
        val firstPort = engine.socksPort
        assertTrue(engine.start(ssh, AppSettings()).isSuccess)
        assertTrue(engine.socksPort > 0)
        assertTrue(engine.running.value)
        engine.stop()
        assertFalse(engine.running.value)
    }

    @Test
    fun redactorMasksSecretsUuidAndPayload() {
        val uuid = "8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01"
        val xray = XrayProfile(
            id = "sg-xray",
            name = "SG Xray",
            address = "sg01.lapis.net",
            port = 443,
            protocol = XrayProtocol.VLESS,
            uuid = uuid,
        )
        val raw = "Dial SSH user=lapis-sg password=rahasia123 uuid=$uuid payload=${ProfileRules.DEFAULT_PAYLOAD}"
        val redacted = LogRedactor.redact(raw, ssh)
        assertFalse(redacted.contains("rahasia123"))
        assertFalse(redacted.contains(uuid))
        assertFalse(redacted.contains("CONNECT [host_port]"))
        assertTrue(redacted.contains("***"))

        val redactedXray = LogRedactor.redact("uuid $uuid vless://$uuid@sg01.lapis.net:443", xray)
        assertFalse(redactedXray.contains(uuid))
        assertTrue(redactedXray.contains("vless://***"))

        val profileLog = LogRedactor.describeProfile(ssh).joinToString("\n")
        assertFalse(profileLog.contains("rahasia123"))
        assertTrue(profileLog.contains("Tipe koneksi: SSH Proxy"))
        assertTrue(profileLog.contains("SSH sg01.lapis.net:443"))

        val entry = LogEntry(0L, LogLevel.INFO, "engine", redacted)
        assertEquals("engine", entry.tag)
    }
}
