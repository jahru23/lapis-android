package id.lapis.vpn.data

import id.lapis.vpn.model.ImportResult
import id.lapis.vpn.model.ProfileType
import id.lapis.vpn.model.SshMode
import id.lapis.vpn.model.SshProfile
import id.lapis.vpn.model.XrayProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeProfileDao : ProfileDao {
    private val items = MutableStateFlow<List<ProfileEntity>>(emptyList())

    override fun observeAll(): Flow<List<ProfileEntity>> =
        items.map { list -> list.sortedWith(compareBy({ it.sortOrder }, { it.name })) }

    override suspend fun getAll(): List<ProfileEntity> =
        items.value.sortedWith(compareBy({ it.sortOrder }, { it.name }))

    override suspend fun getById(id: String): ProfileEntity? = items.value.firstOrNull { it.id == id }

    override suspend fun count(): Int = items.value.size

    override suspend fun maxSortOrder(): Int = items.value.maxOfOrNull { it.sortOrder } ?: -1

    override suspend fun upsert(entity: ProfileEntity) {
        items.update { list ->
            if (list.any { it.id == entity.id }) list.map { if (it.id == entity.id) entity else it }
            else list + entity
        }
    }

    override suspend fun upsertAll(entities: List<ProfileEntity>) {
        entities.forEach { upsert(it) }
    }

    override suspend fun delete(id: String) {
        items.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun clearActive() {
        items.update { list -> list.map { it.copy(isActive = false) } }
    }

    override suspend fun markActive(id: String) {
        items.update { list -> list.map { if (it.id == id) it.copy(isActive = true) else it } }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SeedAndRepositoryTest {

    @Test
    fun seedListMatchesSpec() {
        val list = SeedData.profiles
        assertEquals(7, list.size)
        assertEquals(
            listOf("sg-inject", "sg-xray", "sg-sni", "rumah-ubuntu", "jakarta-02", "tokyo-03", "frankfurt-01"),
            list.map { it.id },
        )
        val inject = list.first { it.id == "sg-inject" } as SshProfile
        assertEquals("SG Inject", inject.name)
        assertEquals("sg01.lapis.net", inject.host)
        assertEquals(443, inject.port)
        assertEquals("lapis-sg", inject.username)
        assertEquals("rahasia123", inject.password)
        assertEquals(SshMode.PROXY, inject.mode)
        assertEquals("m.facebook.com:8080", inject.proxy)
        assertEquals(24, inject.latencyMs)

        val xray = list.first { it.id == "sg-xray" } as XrayProfile
        val parsed = (LinkParser.parse(
            "vless://8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01@sg01.lapis.net:443" +
                "?encryption=none&security=tls&sni=www.cloudflare.com&type=ws" +
                "&host=sg01.lapis.net&path=%2Fws#SG%20Xray"
        ) as ImportResult.Success).profile
        assertEquals(parsed.copy(id = xray.id, latencyMs = xray.latencyMs), xray)
        assertEquals(28, xray.latencyMs)

        val sni = list.first { it.id == "sg-sni" } as SshProfile
        assertEquals(SshMode.SNI, sni.mode)
        assertEquals("m.facebook.com", sni.sni)
        assertEquals(42, sni.latencyMs)

        val rumah = list.first { it.id == "rumah-ubuntu" } as SshProfile
        assertEquals(SshMode.DIRECT, rumah.mode)
        assertEquals("rumah.lapis.net", rumah.host)
        assertEquals("ubuntu", rumah.username)
        assertEquals("rahasia123", rumah.password)
        assertEquals(36, rumah.latencyMs)

        assertEquals(12, list.first { it.id == "jakarta-02" }.latencyMs)
        val tokyo = list.first { it.id == "tokyo-03" } as XrayProfile
        assertEquals(54, tokyo.latencyMs)
        assertEquals(162, list.first { it.id == "frankfurt-01" }.latencyMs)
        assertEquals(ProfileType.SSH, list.first { it.id == "frankfurt-01" }.type)
    }

    @Test
    fun repositorySeedIsIdempotentAndActiveFollowsList() = runTest {
        val dao = FakeProfileDao()
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val repo = RoomProfileRepository(dao, FakeSecretCipher(), scope)

        repo.seedIfEmpty()
        assertEquals(7, repo.profiles.value.size)
        assertEquals("sg-inject", repo.activeProfile.value?.id)

        // Seed kedua tidak menambah data.
        repo.seedIfEmpty()
        assertEquals(7, repo.profiles.value.size)
        assertEquals(7, dao.count())

        // Data seed tersimpan terenkripsi.
        val rawInject = dao.getById("sg-inject")
        assertNotNull(rawInject)
        assertFalse(rawInject!!.passwordEnc.contains("rahasia123"))
        val rawXray = dao.getById("sg-xray")
        assertFalse(rawXray!!.uuidEnc.contains("8f3c2a1e"))

        repo.setActive("sg-xray")
        assertEquals("sg-xray", repo.activeProfile.value?.id)

        // Upsert profil baru: masuk daftar, active tetap.
        repo.upsert(SshProfile(id = "baru", name = "Baru", host = "b.example.com", username = "u", password = "p"))
        assertEquals(8, repo.profiles.value.size)
        assertEquals("sg-xray", repo.activeProfile.value?.id)

        // Hapus profil aktif: active pindah ke profil lain yang tersisa.
        repo.setActive("baru")
        assertEquals("baru", repo.activeProfile.value?.id)
        repo.delete("baru")
        assertEquals(7, repo.profiles.value.size)
        assertNotNull(repo.activeProfile.value)
        assertEquals("sg-inject", repo.activeProfile.value?.id)

        // get mengembalikan profil terdekripsi.
        val got = repo.get("sg-xray") as XrayProfile
        assertEquals("8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01", got.uuid)

        // setActive untuk id yang tidak ada tidak mengubah apa pun.
        repo.setActive("tidak-ada")
        assertEquals("sg-inject", repo.activeProfile.value?.id)
    }

    @Test
    fun emptyRepositoryHasNullActive() = runTest {
        val dao = FakeProfileDao()
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val repo = RoomProfileRepository(dao, FakeSecretCipher(), scope)
        assertTrue(repo.profiles.value.isEmpty())
        assertNull(repo.activeProfile.value)
        assertNull(repo.get("nope"))
    }
}
