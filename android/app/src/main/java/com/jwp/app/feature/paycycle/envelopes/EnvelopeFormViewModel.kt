package com.jwp.app.feature.paycycle.envelopes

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
import uniffi.jwp_core.Category
import uniffi.jwp_core.EnvelopeInput
import uniffi.jwp_core.Flow
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.parseAmount

@Immutable
data class EnvelopeFormState(
    val name: String = "",
    val amountText: String = "",
    val categoryId: Long? = null,
    /** Danh mục chi còn chọn được: chưa thuộc phong bì khác. */
    val categories: List<Category> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val confirmingDelete: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
) {
    val canSave: Boolean get() = !loading && !saving && name.isNotBlank() && amountText.isNotBlank()
}

/** `envelopeId == null` là tạo mới; các giá trị `initial*` là gợi ý điền sẵn. */
class EnvelopeFormViewModel(
    private val gateway: CoreGateway,
    private val envelopeId: Long?,
    initialName: String,
    initialAmount: Long?,
    initialCategoryId: Long?,
) : ViewModel() {

    private val _state = MutableStateFlow(
        EnvelopeFormState(name = initialName, amountText = initialAmount?.toString().orEmpty(), categoryId = initialCategoryId),
    )
    val state: StateFlow<EnvelopeFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        try {
            val (envelopes, categories) = gateway.query { core ->
                core.listEnvelopes() to core.listCategories(includeArchived = false)
            }
            val editing = envelopes.firstOrNull { it.id == envelopeId }
            val taken = envelopes.filter { it.id != envelopeId }.mapNotNull { it.categoryId }.toSet()
            _state.update {
                it.copy(
                    name = editing?.name ?: it.name,
                    amountText = editing?.amount?.toString() ?: it.amountText,
                    categoryId = if (editing != null) editing.categoryId else it.categoryId,
                    categories = categories.filter { c -> c.kind == Flow.EXPENSE && c.id !in taken },
                    loading = false,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
        }
    }

    fun setName(value: String) = _state.update { it.copy(name = value, errorRes = null) }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }

    fun setCategory(id: Long?) = _state.update { it.copy(categoryId = id, errorRes = null) }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        write { core ->
            val input = EnvelopeInput(current.name.trim(), parseAmount(current.amountText), current.categoryId)
            if (envelopeId == null) core.createEnvelope(input) else core.updateEnvelope(envelopeId, input)
        }
    }

    /** Lần bấm đầu chỉ hỏi lại; lần hai mới xoá. */
    fun delete() {
        val id = envelopeId ?: return
        if (_state.value.saving) return
        if (!_state.value.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        write { it.deleteEnvelope(id) }
    }

    private fun write(work: (JwpCore) -> Unit) {
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { work(it) }
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(saving = false, errorRes = R.string.envelope_invalid) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
