package id.lapis.vpn.data

import id.lapis.vpn.model.Profile
import id.lapis.vpn.model.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class RoomProfileRepository(
    private val dao: ProfileDao,
    private val cipher: SecretCipher,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : ProfileRepository {

    private val entities: StateFlow<List<ProfileEntity>> = dao.observeAll()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val profiles: StateFlow<List<Profile>> = entities
        .map { list -> list.map { it.toProfile(cipher) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val activeProfile: StateFlow<Profile?> = combine(entities, profiles) { ents, list ->
        val activeId = ents.firstOrNull { it.isActive }?.id
        list.firstOrNull { it.id == activeId } ?: list.firstOrNull()
    }.stateIn(scope, SharingStarted.Eagerly, null)

    override suspend fun seedIfEmpty() {
        if (dao.count() > 0) return
        val seed = SeedData.profiles.mapIndexed { index, profile ->
            profile.toEntity(cipher, sortOrder = index, isActive = profile.id == SeedData.ACTIVE_ID)
        }
        dao.upsertAll(seed)
    }

    override suspend fun get(id: String): Profile? = dao.getById(id)?.toProfile(cipher)

    override suspend fun upsert(profile: Profile) {
        val existing = dao.getById(profile.id)
        val sortOrder = existing?.sortOrder ?: (dao.maxSortOrder() + 1)
        val isActive = existing?.isActive ?: (dao.count() == 0)
        dao.upsert(profile.toEntity(cipher, sortOrder = sortOrder, isActive = isActive))
    }

    override suspend fun delete(id: String) {
        val existing = dao.getById(id)
        dao.delete(id)
        if (existing?.isActive == true) {
            val next = dao.getAll().firstOrNull()
            if (next != null) dao.setActive(next.id)
        }
    }

    override suspend fun setActive(id: String) {
        dao.setActive(id)
    }
}
