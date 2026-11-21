package com.jwp.app.feature.datacheck

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import uniffi.jwp_core.DataIssue
import uniffi.jwp_core.IssueKind
import uniffi.jwp_core.Transaction

private const val STOP_TIMEOUT_MS = 5_000L

/** Số giao dịch mẫu hiện ra cho mỗi nhóm vấn đề (xem hết ở màn Giao dịch). */
private const val SAMPLE_SIZE = 8

/** Một nhóm vấn đề kèm vài giao dịch mẫu. */
@Immutable
data class IssueGroup(
    val issue: DataIssue,
    val samples: List<Transaction>,
) {
    val kind: IssueKind get() = issue.kind
    val count: Int get() = issue.ids.size
}

/** Trạng thái màn Kiểm tra dữ liệu. */
sealed interface DataCheckUiState {
    data object Loading : DataCheckUiState

    @Immutable
    data class Ready(val groups: List<IssueGroup>, val lookups: Lookups) : DataCheckUiState

    data class Failure(@StringRes val messageRes: Int) : DataCheckUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class DataCheckViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<DataCheckUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DataCheckUiState.Loading)

    fun retry() = changes.notifyChanged()

    private suspend fun load(): DataCheckUiState = try {
        gateway.query { core ->
            val groups = core.checkData().map { issue ->
                val samples = if (issue.kind == IssueKind.UNUSED_TAG) {
                    emptyList()
                } else {
                    // Giao dịch có thể đã bị xoá giữa hai lần đọc: bỏ qua dòng lỗi thay vì hỏng cả màn
                    issue.ids.take(SAMPLE_SIZE).mapNotNull { id -> runCatching { core.getTransaction(id) }.getOrNull() }
                }
                IssueGroup(issue, samples)
            }
            DataCheckUiState.Ready(groups, core.loadLookups())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        DataCheckUiState.Failure(e.errorMessageRes())
    }
}
