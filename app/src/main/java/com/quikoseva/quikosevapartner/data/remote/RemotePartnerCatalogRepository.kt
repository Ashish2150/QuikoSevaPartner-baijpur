package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.data.PartnerCatalogRepository
import com.quikoseva.quikosevapartner.data.remote.dto.ActiveRequest
import com.quikoseva.quikosevapartner.domain.CategoryDeleteResult
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Categories and services stored in PostgreSQL through the backend. State only changes after the server confirmed
 * the change, using the record the server returned (the server assigns ids, validates and applies ownership).
 */
@Singleton
class RemotePartnerCatalogRepository @Inject constructor(
    private val api: PartnerApi,
    private val images: ImageUploader,
) : PartnerCatalogRepository {
    private val mutableCategories = MutableStateFlow<List<ServiceCategory>>(emptyList())
    private val mutableServices = MutableStateFlow<List<PartnerService>>(emptyList())
    override val categories: StateFlow<List<ServiceCategory>> = mutableCategories.asStateFlow()
    override val services: StateFlow<List<PartnerService>> = mutableServices.asStateFlow()

    private val refreshLock = Mutex()
    @Volatile private var generation = 0

    /** A placeholder id for a not-yet-saved record; the server assigns the real one. */
    override fun newId(): String = "new-${UUID.randomUUID()}"

    override fun category(id: String): ServiceCategory? = mutableCategories.value.firstOrNull { it.id == id }
    override fun service(id: String): PartnerService? = mutableServices.value.firstOrNull { it.id == id }

    override suspend fun refresh() {
        refreshLock.withLock {
            val gen = generation
            val cats = request(retries = 1) { api.categories() }.map { it.toDomain() }
            val svcs = request(retries = 1) { api.services() }.map { it.toDomain() }
            if (gen == generation) {
                mutableCategories.value = cats
                mutableServices.value = svcs
            }
        }
    }

    override fun clear() {
        generation++
        mutableCategories.value = emptyList()
        mutableServices.value = emptyList()
    }

    override suspend fun saveCategory(category: ServiceCategory) {
        val image = images.ensureUploaded(category.imageUri)
        val body = category.toRequest(image)
        val saved = if (!category.id.startsWith("new-")) {
            request { api.updateCategory(category.id, body) }
        } else {
            request { api.createCategory(body) }
        }.toDomain()
        mutableCategories.update { list ->
            if (list.any { it.id == saved.id }) list.map { if (it.id == saved.id) saved else it } else list + saved
        }
    }

    override suspend fun setCategoryActive(id: String, active: Boolean) {
        refreshLock.withLock {
            val gen = generation
            val saved = request { api.setCategoryActive(id, ActiveRequest(active)) }.toDomain()
            if (gen == generation) mutableCategories.update { list -> list.map { if (it.id == id) saved else it } }
        }
    }

    override suspend fun pauseCategoryServices(id: String) {
        refreshLock.withLock {
            val gen = generation
            request { api.pauseCategoryServices(id) }
            if (gen == generation) mutableServices.update { list ->
                list.map { if (it.categoryId == id) it.copy(active = false) else it }
            }
        }
    }

    override suspend fun deleteCategory(id: String): CategoryDeleteResult {
        if (category(id) == null) return CategoryDeleteResult.NOT_FOUND
        try {
            request { api.deleteCategory(id) }
        } catch (e: AppException.Conflict) {
            if (e.code == "HAS_SERVICES") return CategoryDeleteResult.HAS_SERVICES
            throw e
        } catch (e: AppException.NotFound) {
            mutableCategories.update { list -> list.filterNot { it.id == id } }
            return CategoryDeleteResult.NOT_FOUND
        }
        mutableCategories.update { list -> list.filterNot { it.id == id } }
        return CategoryDeleteResult.DELETED
    }

    override suspend fun saveService(service: PartnerService) {
        val urls = service.images.map { images.ensureUploaded(it) }
        val body = service.toRequest(urls)
        val saved = if (this.service(service.id) != null) {
            request { api.updateService(service.id, body) }
        } else {
            request { api.createService(body) }
        }.toDomain()
        mutableServices.update { list ->
            if (list.any { it.id == saved.id }) list.map { if (it.id == saved.id) saved else it } else listOf(saved) + list
        }
    }

    override suspend fun deleteService(id: String): Boolean {
        val existed = service(id) != null
        try {
            request { api.deleteService(id) }
        } catch (e: AppException.NotFound) {
            // Already gone on the server: make the app agree.
        }
        mutableServices.update { list -> list.filterNot { it.id == id } }
        return existed
    }

    override suspend fun setServiceActive(id: String, active: Boolean) {
        val saved = request { api.setServiceActive(id, ActiveRequest(active)) }.toDomain()
        mutableServices.update { list -> list.map { if (it.id == saved.id) saved else it } }
    }
}
