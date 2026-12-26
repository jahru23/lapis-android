package id.lapis.vpn.data

import id.lapis.vpn.model.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryLogRepositoryTest {

    @Test
    fun appendAndClear() {
        var now = 1000L
        val repo = InMemoryLogRepository(clock = { now++ })
        repo.append(LogLevel.INFO, "VPN", "mulai")
        repo.append(LogLevel.OK, "ENGINE", "terhubung")
        val entries = repo.entries.value
        assertEquals(2, entries.size)
        assertEquals("mulai", entries[0].message)
        assertEquals(LogLevel.OK, entries[1].level)
        assertEquals("ENGINE", entries[1].tag)
        assertEquals(1001L, entries[1].timestampMs)
        repo.clear()
        assertTrue(repo.entries.value.isEmpty())
    }

    @Test
    fun ringBufferKeepsLast500() {
        val repo = InMemoryLogRepository()
        for (i in 0 until 505) {
            repo.append(LogLevel.INFO, "T", "msg-$i")
        }
        val entries = repo.entries.value
        assertEquals(500, entries.size)
        assertEquals("msg-5", entries.first().message)
        assertEquals("msg-504", entries.last().message)
    }

    @Test
    fun customMaxEntries() {
        val repo = InMemoryLogRepository(maxEntries = 3)
        for (i in 0 until 5) repo.append(LogLevel.WARN, "T", "m$i")
        assertEquals(listOf("m2", "m3", "m4"), repo.entries.value.map { it.message })
    }
}
