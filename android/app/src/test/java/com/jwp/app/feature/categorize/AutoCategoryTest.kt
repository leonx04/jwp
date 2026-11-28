package com.jwp.app.feature.categorize

import com.jwp.app.feature.categorize.list.suggestedAssignments
import com.jwp.app.feature.categorize.list.suggestedCount
import com.jwp.app.feature.entry.form.EntryFormState
import com.jwp.app.feature.entry.model.EntryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.Category
import uniffi.jwp_core.CategoryBasis
import uniffi.jwp_core.CategorySuggestion
import uniffi.jwp_core.Flow
import uniffi.jwp_core.UncategorizedGroup

private const val FOOD = 1L
private const val BILL = 2L

class AutoCategoryTest {
    private fun category(id: Long, kind: Flow = Flow.EXPENSE) =
        Category(id = id, key = null, name = "C$id", kind = kind, color = null, archived = false, icon = null)

    private val form = EntryFormState(kind = EntryKind.EXPENSE, categories = listOf(category(FOOD), category(BILL)))

    @Test
    fun `tao moi chua chon thi nhan de xuat`() {
        val next = form.withAutoCategory(FOOD)
        assertEquals(FOOD, next.categoryId)
        assertTrue(next.autoCategory)
    }

    @Test
    fun `nguoi dung da chon thi khong bi de ke ca khi chon khong danh muc`() {
        val picked = form.copy(categoryId = BILL, categoryPicked = true)
        assertEquals(BILL, picked.withAutoCategory(FOOD).categoryId)
        val none = form.copy(categoryPicked = true)
        assertNull(none.withAutoCategory(FOOD).categoryId)
    }

    @Test
    fun `dang sua giao dich cu thi giu nguyen`() {
        val editing = form.copy(editing = true, categoryId = BILL)
        assertEquals(BILL, editing.withAutoCategory(FOOD).categoryId)
    }

    @Test
    fun `het de xuat thi go danh muc app da tu chon`() {
        val next = form.withAutoCategory(FOOD).withAutoCategory(null)
        assertNull(next.categoryId)
        assertFalse(next.autoCategory)
    }

    @Test
    fun `de xuat khac chieu thu chi bi bo qua`() {
        assertNull(form.withAutoCategory(99L).categoryId)
    }

    @Test
    fun `ap dung tat ca chi gom nhom co de xuat va chi gan khoan chua co danh muc`() {
        val groups = listOf(
            UncategorizedGroup("A", "a", Flow.EXPENSE, 3u, 30L, CategorySuggestion(FOOD, CategoryBasis.SAME_TITLE)),
            UncategorizedGroup("B", "b", Flow.EXPENSE, 5u, 50L, null),
        )
        val items = suggestedAssignments(groups)
        assertEquals(listOf("a"), items.map { it.titleKey })
        assertTrue(items.all { it.onlyUncategorized })
        assertEquals(3, suggestedCount(groups))
    }
}
