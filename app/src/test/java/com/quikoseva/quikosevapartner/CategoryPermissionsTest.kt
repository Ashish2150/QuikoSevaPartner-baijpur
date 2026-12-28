package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.data.remote.dto.PartnerCategoryDto
import com.quikoseva.quikosevapartner.data.remote.toDomain
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryPermissionsTest {
    @Test
    fun `pending partner categories can be edited`() {
        assertTrue(PartnerCategoryDto(id = "pending-id", status = "pending").toDomain().canManage)
    }

    @Test
    fun `shared and unknown categories are read only`() {
        for (status in listOf("active", "disabled", "", "unknown")) {
            assertFalse(PartnerCategoryDto(id = "category-id", status = status).toDomain().canManage)
        }
    }
}
