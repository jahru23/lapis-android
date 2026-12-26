package id.lapis.vpn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.lapis.vpn.model.AppSettings
import id.lapis.vpn.model.ProxyType
import id.lapis.vpn.model.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

internal val Context.lapisSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lapis_settings")

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : SettingsRepository {

    override val settings: StateFlow<AppSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { it.toAppSettings() }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val next = transform(prefs.toAppSettings())
            prefs.write(next)
        }
    }

    override suspend fun resetTunnelDefaults() {
        val defaults = AppSettings()
        update { current ->
            current.copy(
                proxyType = defaults.proxyType,
                proxyDefault = defaults.proxyDefault,
                compressionEnabled = defaults.compressionEnabled,
                sshBits = defaults.sshBits,
                autoReconnect = defaults.autoReconnect,
            )
        }
    }

    private fun Preferences.toAppSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            proxyType = this[Keys.PROXY_TYPE]?.let { name ->
                ProxyType.entries.firstOrNull { it.name == name } ?: d.proxyType
            } ?: d.proxyType,
            proxyDefault = this[Keys.PROXY_DEFAULT] ?: d.proxyDefault,
            compressionEnabled = this[Keys.COMPRESSION_ENABLED] ?: d.compressionEnabled,
            sshBits = this[Keys.SSH_BITS] ?: d.sshBits,
            autoReconnect = this[Keys.AUTO_RECONNECT] ?: d.autoReconnect,
            autoConnect = this[Keys.AUTO_CONNECT] ?: d.autoConnect,
            killSwitch = this[Keys.KILL_SWITCH] ?: d.killSwitch,
            udpgwEnabled = this[Keys.UDPGW_ENABLED] ?: d.udpgwEnabled,
            udpgwHost = this[Keys.UDPGW_HOST] ?: d.udpgwHost,
            udpgwPort = this[Keys.UDPGW_PORT] ?: d.udpgwPort,
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: AppSettings) {
        this[Keys.PROXY_TYPE] = s.proxyType.name
        this[Keys.PROXY_DEFAULT] = s.proxyDefault
        this[Keys.COMPRESSION_ENABLED] = s.compressionEnabled
        this[Keys.SSH_BITS] = s.sshBits
        this[Keys.AUTO_RECONNECT] = s.autoReconnect
        this[Keys.AUTO_CONNECT] = s.autoConnect
        this[Keys.KILL_SWITCH] = s.killSwitch
        this[Keys.UDPGW_ENABLED] = s.udpgwEnabled
        this[Keys.UDPGW_HOST] = s.udpgwHost
        this[Keys.UDPGW_PORT] = s.udpgwPort
    }

    private object Keys {
        val PROXY_TYPE = stringPreferencesKey("proxyType")
        val PROXY_DEFAULT = stringPreferencesKey("proxyDefault")
        val COMPRESSION_ENABLED = booleanPreferencesKey("compressionEnabled")
        val SSH_BITS = intPreferencesKey("sshBits")
        val AUTO_RECONNECT = booleanPreferencesKey("autoReconnect")
        val AUTO_CONNECT = booleanPreferencesKey("autoConnect")
        val KILL_SWITCH = booleanPreferencesKey("killSwitch")
        val UDPGW_ENABLED = booleanPreferencesKey("udpgwEnabled")
        val UDPGW_HOST = stringPreferencesKey("udpgwHost")
        val UDPGW_PORT = intPreferencesKey("udpgwPort")
    }
}
