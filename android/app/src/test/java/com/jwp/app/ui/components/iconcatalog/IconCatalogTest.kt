package com.jwp.app.ui.components.iconcatalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.AccountKind
import uniffi.jwp_core.Flow

class IconCatalogTest {
    /** Khớp quy tắc `check_icon` của lõi Rust: chữ thường, số, `-`, `_`, `:`; tối đa 40 ký tự. */
    private val validKey = Regex("^[a-z0-9_:-]{1,40}$")

    @Test
    fun `khoa bieu tuong la duy nhat va hop le voi loi Rust`() {
        val keys = ICON_CATALOG.map { it.key }
        assertEquals("trùng khoá: ${keys.groupBy { it }.filter { it.value.size > 1 }.keys}", keys.size, keys.toSet().size)
        keys.forEach { assertTrue("khoá không hợp lệ: $it", validKey.matches(it)) }
    }

    @Test
    fun `moi bieu tuong mac dinh deu co trong bang`() {
        val keys = ICON_CATALOG.map { it.key }.toSet()
        DEFAULT_CATEGORY_ICON_KEYS.values.forEach { assertTrue("thiếu $it", it in keys) }
        AccountKind.entries.forEach { assertTrue(defaultAccountIconKey(it) in keys) }
        assertTrue(FALLBACK_ICON_KEY in keys)
        assertTrue(defaultCategoryIconKey(null, Flow.INCOME) in keys)
        assertTrue(defaultCategoryIconKey("khong-co", Flow.EXPENSE) in keys)
    }

    @Test
    fun `moi nhom deu co it nhat mot bieu tuong`() {
        IconGroup.entries.forEach { group ->
            assertTrue("nhóm trống: $group", ICON_CATALOG.any { it.group == group })
        }
    }

    @Test
    fun `khoa la hoac rong thi dung bieu tuong mac dinh`() {
        val fallback = iconVector(FALLBACK_ICON_KEY)
        assertEquals(fallback, iconVector(null))
        assertEquals(fallback, iconVector("restaurant-outline-khong-co"))
    }

    @Test
    fun `tim bieu tuong khong phan biet dau va hoa thuong`() {
        assertTrue(searchIcons("Cà Phê").any { it.key == "cafe" })
        assertTrue(searchIcons("ca phe").any { it.key == "cafe" })
        assertTrue(searchIcons("XANG").any { it.key == "gas" })
        assertTrue(searchIcons("nhà").any { it.key == "home" })
    }

    @Test
    fun `tim nhieu tu thi moi tu phai khop`() {
        val hits = searchIcons("tra sua")
        assertTrue(hits.any { it.key == "drink" })
        assertTrue(searchIcons("tra sua zzzz").isEmpty())
    }

    @Test
    fun `cau tim rong tra ve ca bang`() {
        assertEquals(ICON_CATALOG.size, searchIcons("   ").size)
    }

    @Test
    fun `chu d co dau duoc chuan hoa`() {
        assertEquals("do an", normalizeForSearch("Đồ Ăn"))
    }
}
