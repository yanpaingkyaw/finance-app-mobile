package com.ypk.financetracker.ui.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.ypk.financetracker.data.repository.TransactionRepositoryImpl
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.domain.model.TransactionInput
import com.ypk.financetracker.domain.model.TransactionPatch
import com.ypk.financetracker.domain.usecase.category.ObserveCategories
import com.ypk.financetracker.domain.usecase.transaction.CreateTransaction
import com.ypk.financetracker.domain.usecase.transaction.DeleteTransaction
import com.ypk.financetracker.domain.usecase.transaction.UpdateTransaction
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.common.UiText
import com.ypk.financetracker.ui.common.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TransactionsUiState(
    val yearMonth: YearMonth? = YearMonth.now(),
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = true,
    val editingId: String? = null,
    val deleteCandidateId: String? = null,
    val errorMessage: UiText? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val transactionRepositoryImpl: TransactionRepositoryImpl,
    private val observeCategories: ObserveCategories,
    private val createTransaction: CreateTransaction,
    private val updateTransaction: UpdateTransaction,
    private val deleteTransaction: DeleteTransaction,
) : ViewModel() {

    private val yearMonth = MutableStateFlow<YearMonth?>(YearMonth.now())
    private val editingId = MutableStateFlow<String?>(null)
    private val deleteCandidateId = MutableStateFlow<String?>(null)

    private val eventsChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val pagedTransactions: Flow<PagingData<Transaction>> = yearMonth
        .flatMapLatest { month -> transactionRepositoryImpl.observePaged(month) }
        .cachedIn(viewModelScope)

    val uiState: StateFlow<TransactionsUiState> = combine(
        yearMonth,
        observeCategories(),
        editingId,
        deleteCandidateId,
    ) { month, categories, editing, deleteId ->
        TransactionsUiState(
            yearMonth = month,
            categories = categories,
            isLoading = false,
            editingId = editing,
            deleteCandidateId = deleteId,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TransactionsUiState(),
    )

    fun setMonth(month: YearMonth?) {
        yearMonth.value = month
    }

    fun previousMonth() {
        yearMonth.update { it?.minusMonths(1) ?: YearMonth.now().minusMonths(1) }
    }

    fun nextMonth() {
        yearMonth.update { it?.plusMonths(1) ?: YearMonth.now().plusMonths(1) }
    }

    fun clearMonthFilter() {
        yearMonth.value = null
    }

    fun openEdit(id: String?) {
        editingId.value = id
    }

    fun closeEdit() {
        editingId.value = null
    }

    suspend fun loadTransaction(id: String): Transaction? =
        transactionRepositoryImpl.getById(id)

    fun requestDelete(id: String) {
        deleteCandidateId.value = id
    }

    fun cancelDelete() {
        deleteCandidateId.value = null
    }

    fun confirmDelete() {
        val id = deleteCandidateId.value ?: return
        viewModelScope.launch {
            when (val result = deleteTransaction(id)) {
                is Result.Success -> {
                    deleteCandidateId.value = null
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(com.ypk.financetracker.R.string.txn_deleted)))
                }
                is Result.Failure -> {
                    eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                }
            }
        }
    }

    fun saveNew(
        amountMinor: Long,
        categoryId: String,
        date: LocalDate,
        note: String?,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            when (
                val result = createTransaction(
                    TransactionInput(
                        amountMinor = amountMinor,
                        categoryId = categoryId,
                        date = date,
                        note = note,
                    ),
                )
            ) {
                is Result.Success -> {
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(com.ypk.financetracker.R.string.txn_saved)))
                    onDone()
                }
                is Result.Failure -> {
                    eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                }
            }
        }
    }

    fun saveEdit(
        id: String,
        amountMinor: Long,
        categoryId: String,
        date: LocalDate,
        note: String?,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            when (
                val result = updateTransaction(
                    id,
                    TransactionPatch(
                        amountMinor = amountMinor,
                        categoryId = categoryId,
                        date = date,
                        note = note ?: "",
                    ),
                )
            ) {
                is Result.Success -> {
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(com.ypk.financetracker.R.string.txn_saved)))
                    onDone()
                }
                is Result.Failure -> {
                    eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                }
            }
        }
    }
}
