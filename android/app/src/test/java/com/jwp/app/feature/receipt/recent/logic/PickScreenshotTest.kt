package com.jwp.app.feature.receipt.recent.logic

import com.jwp.app.feature.receipt.recent.model.ScreenshotCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val NOW = 1_800_000_000_000L
private const val OWN = "com.jwp.app"

class PickScreenshotTest {
    private fun shot(
        id: Long,
        agoMs: Long = 5_000,
        name: String = "Screenshot_20261128_112548_com_mservice_momotransfer_MainActivity.jpg",
        folder: String = "Pictures/Screenshots/",
    ) = ScreenshotCandidate(id = id, name = name, folder = folder, addedAtMs = NOW - agoMs)

    private fun pick(vararg candidates: ScreenshotCandidate, handled: Long = 0) =
        pickSuggestion(candidates.toList(), NOW, handled, OWN)?.id

    @Test
    fun `goi y anh chup man hinh moi nhat`() {
        assertEquals(2L, pick(shot(1, agoMs = 90_000), shot(2, agoMs = 10_000)))
    }

    @Test
    fun `bo qua anh thuong va anh qua cu`() {
        assertNull(pick(shot(3, name = "IMG_0001.jpg", folder = "DCIM/Camera/")))
        assertNull(pick(shot(4, agoMs = SUGGESTION_WINDOW_MS + 1)))
    }

    @Test
    fun `nhan ra anh chup theo ten thu muc`() {
        assertEquals(5L, pick(shot(5, name = "IMG_0002.png", folder = "DCIM/Screenshots/")))
    }

    @Test
    fun `da dung hoac bo qua thi khong goi y lai va khong lui ve anh cu`() {
        assertNull(pick(shot(1, agoMs = 90_000), shot(2, agoMs = 10_000), handled = 2))
        assertEquals(3L, pick(shot(2, agoMs = 90_000), shot(3, agoMs = 10_000), handled = 2))
    }

    @Test
    fun `khong goi y anh chup chinh app nay nhung van goi y app khac co ten gan giong`() {
        assertNull(pick(shot(6, name = "Screenshot_20261128_1_com_jwp_app_MainActivity.jpg")))
        assertEquals(7L, pick(shot(7, name = "Screenshot_20261128_1_com_jwp_apple_MainActivity.jpg")))
    }

    @Test
    fun `thoi diem o tuong lai xa thi bo`() {
        assertNull(pick(shot(8, agoMs = -3_600_000)))
    }
}
