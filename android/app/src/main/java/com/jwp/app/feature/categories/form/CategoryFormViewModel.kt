package com.jwp.app.feature.categories.form

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Category
import uniffi.jwp_core.CategoryInput
import uniffi.jwp_core.Flow

/** Trạng thái form tạo / sửa danh mục. */
@Immutable
data class CategoryFormState(
    val editing: Boolean,
    val kind: Flow,
    val name: String = "",
    val color: String? = null,
    /** Khoá biểu tượng; `null` dùng biểu tượng mặc định. */
    val icon: String? = null,
    /** Danh mục mặc định (có `key`): không đổi tên được, chỉ ẩn/hiện. */
    val builtIn: Boolean = false,
    /** Tên hiển thị của danh mục mặc định (đã dịch), chỉ để xem. */
    val category: Category? = null,
    val archived: Boolean = false,
    val loading: Boolean = true,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
)

/** Tạo danh mục mới (`categoryId == null`) hoặc sửa danh mục có sẵn. */
class CategoryFormViewModel(
    private val gateway: CoreGateway,
    private val categoryId: Long?,
    kind: Flow,
) : ViewModel() {

    private val _state = MutableStateFlow(CategoryFormState(editing = categoryId != null, kind = kind))
    val state: StateFlow<CategoryFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            if (categoryId == null) {
                _state.update { it.copy(loading = false) }
                return@launch
            }
            try {
                val category = gateway.query { core ->
                    core.listCategories(includeArchived = true).first { it.id == categoryId }
                }
                _state.update {
                    it.copy(
                        loading = false,
                        category = category,
                        kind = category.kind,
                        name = category.name.orEmpty(),
                        color = category.color,
                        icon = category.icon,
                        builtIn = category.key != null,
                        archived = category.archived,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setName(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun setColor(value: String) = _state.update { it.copy(color = value) }

    fun setIcon(value: String?) = _state.update { it.copy(icon = value) }

    fun save() {
        val current = _state.value
        launchWrite { core ->
            // Danh mục mặc định không đổi tên được: tên rỗng để Rust chỉ đổi màu và biểu tượng
            val input = CategoryInput(
                name = if (current.builtIn) "" else current.name,
                kind = current.kind,
                color = current.color,
                icon = current.icon,
            )
            if (categoryId == null) core.createCategory(input) else core.updateCategory(categoryId, input)
        }
    }

    fun toggleArchive() {
        val id = categoryId ?: return
        val archived = _state.value.archived
        launchWrite { it.archiveCategory(id, !archived) }
    }

    private fun launchWrite(block: (uniffi.jwp_core.JwpCore) -> Unit) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate(block = block)
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
