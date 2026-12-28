package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.data.InMemoryPartnerCatalogRepository
import kotlinx.coroutines.runBlocking
import com.quikoseva.quikosevapartner.domain.BookingModel
import com.quikoseva.quikosevapartner.domain.CategoryDeleteResult
import com.quikoseva.quikosevapartner.domain.CategoryDraft
import com.quikoseva.quikosevapartner.domain.FormKeys
import com.quikoseva.quikosevapartner.domain.ServiceDraft
import com.quikoseva.quikosevapartner.domain.ServicePackage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceCatalogTest {
    private fun validCategory() = CategoryDraft(name = "Electrician", shortName = "Electric", imageUri = "content://img/1")

    private fun validService(categoryId: String = "cat-1") = ServiceDraft(
        name = "Fan installation",
        categoryId = categoryId,
        shortDescription = "Ceiling fan fitted and tested",
        description = "A certified electrician installs and tests your ceiling fan.",
        images = listOf("content://img/1"),
        startingPrice = "299",
    )

    @Test
    fun `valid category draft has no errors`() = runBlocking<Unit> {
        assertTrue(validCategory().validate().isEmpty())
    }

    @Test
    fun `category draft requires name short name and image`() = runBlocking<Unit> {
        val errors = CategoryDraft().validate()

        assertTrue(FormKeys.NAME in errors)
        assertTrue(FormKeys.SHORT_NAME in errors)
        assertTrue(FormKeys.IMAGES in errors)
    }

    @Test
    fun `category draft trims values into the category`() = runBlocking<Unit> {
        val category = validCategory().copy(name = "  Electrician ").toCategory("c1")

        assertEquals("Electrician", category.name)
        assertEquals("c1", category.id)
    }

    @Test
    fun `valid service draft has no errors`() = runBlocking<Unit> {
        assertTrue(validService().validate().isEmpty())
    }

    @Test
    fun `service draft reports every missing required field`() = runBlocking<Unit> {
        val errors = ServiceDraft().validate()

        listOf(
            FormKeys.NAME, FormKeys.CATEGORY, FormKeys.SHORT_DESCRIPTION,
            FormKeys.DESCRIPTION, FormKeys.IMAGES, FormKeys.PRICE,
        ).forEach { assertTrue("missing error for $it", it in errors) }
    }

    @Test
    fun `service draft rejects zero price and bad optional amounts`() = runBlocking<Unit> {
        val errors = validService().copy(startingPrice = "0", visitingCharge = "abc", experienceYears = "99").validate()

        assertTrue(FormKeys.PRICE !in errors)
        assertTrue(FormKeys.VISITING_CHARGE in errors)
        assertTrue(FormKeys.EXPERIENCE in errors)
    }

    @Test
    fun `package model needs at least one package`() = runBlocking<Unit> {
        val draft = validService().copy(bookingModel = BookingModel.PACKAGE)
        assertTrue(FormKeys.PACKAGES in draft.validate())

        val withPackage = draft.copy(packages = listOf(ServicePackage("p1", "Basic", 499, "")))
        assertFalse(FormKeys.PACKAGES in withPackage.validate())
    }

    @Test
    fun `time slot models need a slot but day based models do not`() = runBlocking<Unit> {
        assertTrue(FormKeys.SLOTS in validService().copy(timeSlots = emptySet()).validate())
        assertFalse(
            FormKeys.SLOTS in validService().copy(bookingModel = BookingModel.RENTAL, timeSlots = emptySet()).validate(),
        )
    }

    @Test
    fun `day based service is saved without time slots`() = runBlocking<Unit> {
        val service = validService().copy(bookingModel = BookingModel.MULTI_DAY).toService("s1")

        assertTrue(service.timeSlots.isEmpty())
    }

    @Test
    fun `draft round trips through a service`() = runBlocking<Unit> {
        val service = validService().copy(inclusions = "Wiring\n\n Testing ", materialCharge = "50").toService("s1")
        val back = ServiceDraft.from(service)

        assertEquals(listOf("Wiring", "Testing"), service.inclusions)
        assertEquals(50, service.materialCharge)
        assertEquals("299", back.startingPrice)
        assertEquals("50", back.materialCharge)
    }

    @Test
    fun `repository creates updates and deletes categories and services`() = runBlocking<Unit> {
        val repository = InMemoryPartnerCatalogRepository()
        val categoryId = repository.newId()
        repository.saveCategory(validCategory().toCategory(categoryId))
        val serviceId = repository.newId()
        repository.saveService(validService(categoryId).toService(serviceId))

        assertEquals(1, repository.categories.value.size)
        assertEquals("Fan installation", repository.service(serviceId)?.name)

        repository.saveService(validService(categoryId).copy(name = "Fan repair").toService(serviceId))
        assertEquals(1, repository.services.value.size)
        assertEquals("Fan repair", repository.service(serviceId)?.name)

        repository.setServiceActive(serviceId, false)
        assertFalse(repository.service(serviceId)!!.active)

        assertTrue(repository.deleteService(serviceId))
        assertFalse(repository.deleteService(serviceId))
        assertNull(repository.service(serviceId))
    }

    @Test
    fun `category with services cannot be deleted`() = runBlocking<Unit> {
        val repository = InMemoryPartnerCatalogRepository()
        repository.saveCategory(validCategory().toCategory("cat-1"))
        repository.saveService(validService("cat-1").toService("s1"))

        assertEquals(CategoryDeleteResult.HAS_SERVICES, repository.deleteCategory("cat-1"))

        repository.deleteService("s1")
        assertEquals(CategoryDeleteResult.DELETED, repository.deleteCategory("cat-1"))
        assertEquals(CategoryDeleteResult.NOT_FOUND, repository.deleteCategory("cat-1"))
    }
}
