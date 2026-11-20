package com.jwp.app.feature.tags.form

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.AppException
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.TagInput

/** Trạng thái form tạo / sửa nhãn. */
@Immutable
data class TagFormState(
    val editing: Boolean,
    val name: String = "",
    val color: String? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    /** Đã bấm xoá một lần; lần hai mới xoá thật. */
    val confirmingDelete: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
)

/** Tạo nhãn mới (`tagId == null`) hoặc sửa nhãn có sẵn. */
class TagFormViewModel(
    private val gateway: CoreGateway,
    private val tagId: Long?,
) : ViewModel() {

    private val _state = MutableStateFlow(TagFormState(editing = tagId != null))
    val state: StateFlow<TagFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            if (tagId == null) {
                _state.update { it.copy(loading = false) }
                return@launch
            }
            try {
                val tag = gateway.query { core -> core.listTags().first { it.id == tagId } }
                _state.update { it.copy(loading = false, name = tag.name, color = tag.color) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setName(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun setColor(value: String) = _state.update { it.copy(color = value) }

    fun save() {
        val current = _state.value
        write(current) { core ->
            val input = TagInput(name = current.name, color = current.color)
            if (tagId == null) core.createTag(input) else core.updateTag(tagId, input)
        }
    }

    /** Lần bấm đầu chỉ hỏi lại; lần hai mới xoá (chống bấm nhầm). */
    fun delete() {
        val id = tagId ?: return
        val current = _state.value
        if (current.saving) return
        if (!current.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        write(current) { it.deleteTag(id) }
    }

    private fun write(current: TagFormState, block: (JwpCore) -> Unit) {
        if (current.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate(block = block)
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = R.string.tags_duplicate) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
