package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.CategoryDeleteResult
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** Service categories and services offered by the signed-in partner. */
interface PartnerCatalogRepository {
    val categories: StateFlow<List<ServiceCategory>>
    val services: StateFlow<List<PartnerService>>

    fun newId(): String
    fun category(id: String): ServiceCategory?
    fun service(id: String): PartnerService?

    /** Creates the category, or replaces the one with the same id. */
    fun saveCategory(category: ServiceCategory)

    /** A category that still has services cannot be deleted; remove or move those services first. */
    fun deleteCategory(id: String): CategoryDeleteResult

    fun saveService(service: PartnerService)
    fun deleteService(id: String): Boolean
    fun setServiceActive(id: String, active: Boolean)
}

/** Keeps the catalog in memory until the partner backend is connected. */
class InMemoryPartnerCatalogRepository(
    initialCategories: List<ServiceCategory> = emptyList(),
    initialServices: List<PartnerService> = emptyList(),
) : PartnerCatalogRepository {
    private val mutableCategories = MutableStateFlow(initialCategories)
    private val mutableServices = MutableStateFlow(initialServices)

    override val categories: StateFlow<List<ServiceCategory>> = mutableCategories.asStateFlow()
    override val services: StateFlow<List<PartnerService>> = mutableServices.asStateFlow()

    override fun newId(): String = UUID.randomUUID().toString()

    override fun category(id: String): ServiceCategory? = mutableCategories.value.firstOrNull { it.id == id }

    override fun service(id: String): PartnerService? = mutableServices.value.firstOrNull { it.id == id }

    override fun saveCategory(category: ServiceCategory) {
        mutableCategories.update { list ->
            if (list.any { it.id == category.id }) list.map { if (it.id == category.id) category else it }
            else list + category
        }
    }

    override fun deleteCategory(id: String): CategoryDeleteResult {
        if (category(id) == null) return CategoryDeleteResult.NOT_FOUND
        if (mutableServices.value.any { it.categoryId == id }) return CategoryDeleteResult.HAS_SERVICES
        mutableCategories.update { list -> list.filterNot { it.id == id } }
        return CategoryDeleteResult.DELETED
    }

    override fun saveService(service: PartnerService) {
        mutableServices.update { list ->
            if (list.any { it.id == service.id }) list.map { if (it.id == service.id) service else it }
            else list + service
        }
    }

    override fun deleteService(id: String): Boolean {
        val existed = service(id) != null
        mutableServices.update { list -> list.filterNot { it.id == id } }
        return existed
    }

    override fun setServiceActive(id: String, active: Boolean) {
        mutableServices.update { list -> list.map { if (it.id == id) it.copy(active = active) else it } }
    }
}
