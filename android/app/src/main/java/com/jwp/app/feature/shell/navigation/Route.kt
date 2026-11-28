package com.jwp.app.feature.shell.navigation

/** Màn hình phủ toàn màn (có nút Back) đẩy lên trên các tab. Tab dưới giữ nguyên trạng thái. */
sealed interface Route {
    data class AccountDetail(val accountId: Long) : Route

    data object Categories : Route

    data object Tags : Route

    data object Budgets : Route

    data object Plan : Route

    data object Debts : Route

    data object LoanCalculator : Route

    data object DataCheck : Route

    data object Backup : Route

    data object Goals : Route

    data object Salary : Route

    data object Tet : Route

    data object MonthReport : Route

    data object SalaryFlow : Route

    data object Wrapped : Route

    data object FuelStats : Route

    data object Ask : Route

    data object Categorize : Route

    data object PayCycle : Route

    data object Checkup : Route

    data object PurchasedItems : Route
}
