package com.jwp.app.feature.tags.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Tag

/** Trạng thái màn quản lý nhãn. */
sealed interface TagsUiState {
    data object Loading : TagsUiState

    @Immutable
    data class Ready(val tags: List<Tag>) : TagsUiState

    data class Failure(@StringRes val messageRes: Int) : TagsUiState
}
