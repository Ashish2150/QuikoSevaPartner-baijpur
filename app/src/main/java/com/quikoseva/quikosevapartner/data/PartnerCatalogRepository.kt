package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.CategoryDeleteResult
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import kotlinx.coroutines.flow.StateFlow

/** Service categories and services offered by the signed-in partner. */
interface PartnerCatalogRepository {
    val categories: StateFlow<List<ServiceCategory>>
    val services: StateFlow<List<PartnerService>>

    fun newId(): String
    fun category(id: String): ServiceCategory?
    fun service(id: String): PartnerService?

    /** Creates the category, or replaces the one with the same id. */
    suspend fun saveCategory(category: ServiceCategory)

    /** A category that still has services cannot be deleted; remove or move those services first. */
    suspend fun deleteCategory(id: String): CategoryDeleteResult

    suspend fun setCategoryActive(id: String, active: Boolean)
    suspend fun pauseCategoryServices(id: String)

    suspend fun saveService(service: PartnerService)
    suspend fun deleteService(id: String): Boolean
    suspend fun setServiceActive(id: String, active: Boolean)

    /** Reloads categories and services from their source of truth. Failures are thrown as `AppException`. */
    suspend fun refresh() {}

    /** Forgets everything held for the signed-in partner (sign-out). */
    fun clear() {}
}
