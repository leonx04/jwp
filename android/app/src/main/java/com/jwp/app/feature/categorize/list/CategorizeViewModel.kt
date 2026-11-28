package com.jwp.app.feature.categorize.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Category
import uniffi.jwp_core.CategoryAssignment
import uniffi.jwp_core.CategoryChange
import uniffi.jwp_core.MixedGroup
import uniffi.jwp_core.UncategorizedGroup

private const val STOP_TIMEOUT_MS = 5_000L

/** Trạng thái màn Phân loại giao dịch. */
sealed interface CategorizeUiState {
    data object Loading : CategorizeUiState

    @Immutable
    data class Ready(
        val uncategorized: List<UncategorizedGroup>,
        val mixed: List<MixedGroup>,
        val categories: List<Category>,
    ) : CategorizeUiState

    data class Failure(@StringRes val messageRes: Int) : CategorizeUiState
}

/** Thao tác vừa làm: các lần gán còn hoàn tác được, và lỗi nếu có. */
@Immutable
data class CategorizeAction(
    /** Danh mục cũ của các giao dịch vừa đổi; rỗng thì không có gì để hoàn tác. */
    val undo: List<CategoryChange> = emptyList(),
    val busy: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

/** Các nhóm app đoán được, biến thành lệnh gán cho nút "Áp dụng tất cả gợi ý". */
fun suggestedAssignments(groups: List<UncategorizedGroup>): List<CategoryAssignment> = groups.mapNotNull { group ->
    group.suggestion?.let {
        CategoryAssignment(group.titleKey, group.kind, it.categoryId, onlyUncategorized = true)
    }
}

/** Số giao dịch sẽ đổi khi áp dụng tất cả gợi ý. */
fun suggestedCount(groups: List<UncategorizedGroup>): Int = groups.filter { it.suggestion != null }.sumOf { it.count.toInt() }

@OptIn(ExperimentalCoroutinesApi::class)
class CategorizeViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<CategorizeUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CategorizeUiState.Loading)

    private val _action = MutableStateFlow(CategorizeAction())
    val action: StateFlow<CategorizeAction> = _action.asStateFlow()

    fun retry() = changes.notifyChanged()

    fun assign(items: List<CategoryAssignment>) {
        if (items.isEmpty() || _action.value.busy) return
        run { core ->
            val changed = core.assignCategories(items)
            _action.update { it.copy(undo = changed) }
        }
    }

    fun undo() {
        val previous = _action.value.undo
        if (previous.isEmpty() || _action.value.busy) return
        run { core ->
            core.restoreCategories(previous)
            _action.update { it.copy(undo = emptyList()) }
        }
    }

    private fun run(work: (uniffi.jwp_core.JwpCore) -> Unit) {
        _action.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { work(it) }
                _action.update { it.copy(busy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _action.update { it.copy(busy = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    private suspend fun load(): CategorizeUiState = try {
        gateway.query { core ->
            CategorizeUiState.Ready(
                uncategorized = core.uncategorizedGroups(),
                mixed = core.mixedCategoryGroups(),
                categories = core.listCategories(includeArchived = false),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CategorizeUiState.Failure(e.errorMessageRes())
    }
}
