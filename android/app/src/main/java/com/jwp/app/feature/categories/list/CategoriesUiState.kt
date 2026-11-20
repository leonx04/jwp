package com.jwp.app.feature.categories.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Category

/** Trạng thái màn quản lý danh mục. */
sealed interface CategoriesUiState {
    data object Loading : CategoriesUiState

    @Immutable
    data class Ready(
        val expense: List<Category>,
        val income: List<Category>,
    ) : CategoriesUiState

    data class Failure(@StringRes val messageRes: Int) : CategoriesUiState
}
