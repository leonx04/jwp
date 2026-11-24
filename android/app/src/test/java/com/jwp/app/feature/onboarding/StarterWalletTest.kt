package com.jwp.app.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.jwp_core.AccountKind

class StarterWalletTest {
    private val parse: (String) -> Long = { it.replace(".", "").toLong() }

    @Test
    fun `chi tao vi co ten va doc so du`() {
        val accounts = buildStarterAccounts(
            listOf(
                StarterChoice(StarterWallet.CASH, "Tiền mặt", "500.000"),
                StarterChoice(StarterWallet.BANK, "  ", "1.000.000"),
                StarterChoice(StarterWallet.EWALLET, " Momo ", ""),
            ),
            parse,
        )
        assertEquals(listOf("Tiền mặt", "Momo"), accounts.map { it.name })
        assertEquals(listOf(500_000L, 0L), accounts.map { it.initialBalance })
        assertEquals(listOf(AccountKind.CASH, AccountKind.EWALLET), accounts.map { it.kind })
    }

    @Test
    fun `moi vi co bieu tuong theo loai`() {
        val accounts = buildStarterAccounts(StarterWallet.entries.map { StarterChoice(it, it.name, "") }, parse)
        assertEquals(listOf("cash", "bank", "wallet"), accounts.map { it.icon })
    }

    @Test
    fun `khong chon gi thi khong tao gi`() {
        assertEquals(emptyList<Any>(), buildStarterAccounts(emptyList(), parse))
    }
}
