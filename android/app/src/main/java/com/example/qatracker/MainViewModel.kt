package com.example.qatracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class UiState(
    val expenses: List<Expense> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val total: Double = 0.0,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class MainViewModel : ViewModel() {
    private val api = ApiClient.service
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val expenses = api.getExpenses().body()!!
                val summary = api.getSummary().body()!!
                val tasks = api.getTasks().body()!!
                _state.update {
                    it.copy(
                        expenses = expenses,
                        tasks = tasks,
                        total = summary.total,
                        isLoading = false,
                    )
                }
            } catch (e: IOException) {
                _state.update { it.copy(error = "Network problem: ${e.message}") }
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun addExpense(request: ExpenseRequest, receiptJpeg: ByteArray?, onSaved: (Expense) -> Unit) {
        launchSafe {
            val response = api.createExpense(request)
            val created = response.body()
            if (!response.isSuccessful || created == null) {
                setError("Could not save expense (HTTP ${response.code()})")
                return@launchSafe
            }
            if (receiptJpeg != null) {
                val part = MultipartBody.Part.createFormData(
                    "file",
                    "receipt.jpg",
                    receiptJpeg.toRequestBody("image/jpeg".toMediaType()),
                )
                if (!api.uploadReceipt(created.id, part).isSuccessful) {
                    setError("Expense saved, but the receipt upload failed")
                }
            }
            onSaved(created)
            reloadQuietly()
        }
    }

    fun deleteExpense(id: Int) = launchSafe {
        val response = api.deleteExpense(id)
        if (!response.isSuccessful) setError("Could not delete expense (HTTP ${response.code()})")
        reloadQuietly()
    }

    fun addTask(title: String) = launchSafe {
        val response = api.createTask(TaskRequest(title))
        if (!response.isSuccessful) setError("Could not add task (HTTP ${response.code()})")
        reloadQuietly()
    }

    fun toggleTask(task: Task) = launchSafe {
        val response = api.patchTask(task.id, TaskPatch(!task.done))
        if (!response.isSuccessful) setError("Could not update task (HTTP ${response.code()})")
        reloadQuietly()
    }

    fun deleteTask(id: Int) = launchSafe {
        val response = api.deleteTask(id)
        if (!response.isSuccessful) setError("Could not delete task (HTTP ${response.code()})")
        reloadQuietly()
    }

    private suspend fun reloadQuietly() {
        val expenses = api.getExpenses().body() ?: return
        val summary = api.getSummary().body() ?: return
        val tasks = api.getTasks().body() ?: return
        _state.update { it.copy(expenses = expenses, tasks = tasks, total = summary.total) }
    }

    private fun setError(message: String) = _state.update { it.copy(error = message) }

    private fun launchSafe(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setError(e.message ?: "Unexpected error")
            }
        }
    }
}
