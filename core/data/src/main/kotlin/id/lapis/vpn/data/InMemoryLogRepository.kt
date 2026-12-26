package id.lapis.vpn.data

import id.lapis.vpn.model.LogEntry
import id.lapis.vpn.model.LogLevel
import id.lapis.vpn.model.LogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Log sesi di memori (ring buffer maks 500 entri). Tidak ditulis ke disk di MVP.
 */
class InMemoryLogRepository(
    private val maxEntries: Int = MAX_ENTRIES,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : LogRepository {

    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>()
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())

    override val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    override fun append(level: LogLevel, tag: String, message: String) {
        synchronized(lock) {
            if (buffer.size >= maxEntries) {
                while (buffer.size >= maxEntries) buffer.removeFirst()
            }
            buffer.addLast(LogEntry(clock(), level, tag, message))
            _entries.value = buffer.toList()
        }
    }

    override fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }

    companion object {
        const val MAX_ENTRIES = 500
    }
}
