package id.lapis.vpn.data

import android.content.Context
import id.lapis.vpn.model.LogRepository
import id.lapis.vpn.model.ProfileRepository
import id.lapis.vpn.model.SettingsRepository
import id.lapis.vpn.model.XrayImporter

class LapisData(context: Context) {
    private val appContext = context.applicationContext
    private val database: LapisDatabase by lazy { LapisDatabase.getInstance(appContext) }
    private val cipher: SecretCipher by lazy { KeystoreSecretCipher() }

    val logs: LogRepository = InMemoryLogRepository()

    val settings: SettingsRepository by lazy {
        DataStoreSettingsRepository(appContext.lapisSettingsDataStore)
    }

    val importer: XrayImporter = LinkParser

    val profiles: ProfileRepository by lazy {
        RoomProfileRepository(database.profileDao(), cipher)
    }

    /**
     * Seed 7 profil contoh hanya untuk build debug (data demo berisi kredensial palsu).
     * Build release mulai kosong; pengguna mengimpor profil sendiri.
     */
    suspend fun seedIfNeeded(demo: Boolean = false) {
        if (demo) profiles.seedIfEmpty()
    }
}
