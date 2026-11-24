package com.jwp.app.core.images.bank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankLogosTest {
    @Test
    fun `khoa bank tra ve dung logo`() {
        assertEquals("TPBank", BankLogos.of("bank:tpb")?.name)
        assertEquals("Techcombank", BankLogos.of("bank:tcb")?.name)
        assertNotNull(BankLogos.of("bank:momo"))
        assertNotNull(BankLogos.of("bank:shopeepay"))
    }

    @Test
    fun `khoa khong phai logo thi tra ve null`() {
        assertNull(BankLogos.of(null))
        assertNull(BankLogos.of("img:abc12345"))
        assertNull(BankLogos.of("bank:khongco"))
        assertNull(BankLogos.of("wallet-outline"))
    }

    @Test
    fun `moi ma la duy nhat va khoa khop tien to`() {
        val all = BankLogos.all
        assertEquals(all.size, all.map { it.code }.toSet().size)
        assertTrue(all.all { it.key == "bank:" + it.code })
        assertTrue(all.any { it.isWallet } && all.any { !it.isWallet })
    }
}
