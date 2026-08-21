package com.ypk.financetracker.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.usecase.category.CreateCategory
import com.ypk.financetracker.domain.usecase.category.DeleteCategory
import com.ypk.financetracker.domain.usecase.category.ObserveCategories
import com.ypk.financetracker.domain.usecase.category.UpdateCategory
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.common.UiText
import com.ypk.financetracker.ui.common.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoriesUiState(
    val expense: List<Category> = emptyList(),
    val income: List<Category> = emptyList(),
    val isLoading: Boolean = true,
    val editing: Category? = null,
    val showAdd: Boolean = false,
    val deleteCandidate: Category? = null,
    val categoryInUse: Boolean = false,
    val errorMessage: UiText? = null,
)

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    observeCategories: ObserveCategories,
    private val createCategory: CreateCategory,
    private val updateCategory: UpdateCategory,
    private val deleteCategory: DeleteCategory,
) : ViewModel() {

    private val editing = MutableStateFlow<Category?>(null)
    private val showAdd = MutableStateFlow(false)
    private val deleteCandidate = MutableStateFlow<Category?>(null)
    private val categoryInUse = MutableStateFlow(false)

    private val eventsChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val uiState: StateFlow<CategoriesUiState> = combine(
        observeCategories(),
        editing,
        showAdd,
        deleteCandidate,
        categoryInUse,
    ) { categories, edit, add, delete, inUse ->
        CategoriesUiState(
            expense = categories.filter { it.type == CategoryType.EXPENSE },
            income = categories.filter { it.type == CategoryType.INCOME },
            isLoading = false,
            editing = edit,
            showAdd = add,
            deleteCandidate = delete,
            categoryInUse = inUse,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoriesUiState(),
    )

    fun openAdd() {
        showAdd.value = true
        editing.value = null
    }

    fun openEdit(category: Category) {
        editing.value = category
        showAdd.value = false
    }

    fun closeSheet() {
        editing.value = null
        showAdd.value = false
    }

    fun requestDelete(category: Category) {
        deleteCandidate.value = category
    }

    fun cancelDelete() {
        deleteCandidate.value = null
    }

    fun dismissInUse() {
        categoryInUse.value = false
    }

    fun confirmDelete() {
        val category = deleteCandidate.value ?: return
        viewModelScope.launch {
            when (val result = deleteCategory(category.id)) {
                is Result.Success -> {
                    deleteCandidate.value = null
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.category_deleted)))
                }
                is Result.Failure -> {
                    deleteCandidate.value = null
                    if (result.error is DomainError.CategoryInUse) {
                        categoryInUse.value = true
                    } else {
                        eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                    }
                }
            }
        }
    }

    fun save(name: String, type: CategoryType, id: String?) {
        viewModelScope.launch {
            val result = if (id == null) {
                createCategory(name, type)
            } else {
                updateCategory(id, name = name, type = type)
            }
            when (result) {
                is Result.Success -> {
                    closeSheet()
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.category_saved)))
                }
                is Result.Failure -> {
                    eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                }
            }
        }
    }
}
