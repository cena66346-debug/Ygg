package com.minimal.countdown.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.minimal.countdown.data.CountdownStorage
import com.minimal.countdown.notification.NotificationHelper
import com.minimal.countdown.worker.MidnightUpdateWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class InputMode {
    DAYS,
    DATE
}

data class CountdownUiState(
    val eventName: String = "",
    val inputMode: InputMode = InputMode.DAYS,
    val daysInput: String = "30",
    val selectedDate: LocalDate = LocalDate.now().plusDays(30),
    val activeEventName: String? = null,
    val activeTargetDate: LocalDate? = null,
    val daysLeft: Long? = null,
    val isActive: Boolean = false,
    val isFinished: Boolean = false,
    val validationError: String? = null,
    val permissionDeniedMessage: String? = null
)

class CountdownViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = CountdownStorage(application)
    private val _uiState = MutableStateFlow(CountdownUiState())
    val uiState: StateFlow<CountdownUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            storage.countdownFlow.collect { stored ->
                val target = stored.targetDate
                val remaining = if (target != null) {
                    ChronoUnit.DAYS.between(LocalDate.now(), target)
                } else {
                    null
                }
                _uiState.update { state ->
                    state.copy(
                        eventName = if (state.eventName.isEmpty() && stored.eventName.isNotEmpty()) {
                            stored.eventName
                        } else {
                            state.eventName
                        },
                        activeEventName = stored.eventName.takeIf { it.isNotBlank() },
                        activeTargetDate = target,
                        daysLeft = remaining,
                        isActive = stored.isActive,
                        isFinished = stored.isFinished
                    )
                }
            }
        }
    }

    fun onEventNameChange(value: String) {
        _uiState.update { it.copy(eventName = value, validationError = null) }
    }

    fun onInputModeChange(mode: InputMode) {
        _uiState.update { it.copy(inputMode = mode, validationError = null) }
    }

    fun onDaysInputChange(value: String) {
        val digitsOnly = value.filter(Char::isDigit).take(4)
        _uiState.update { it.copy(daysInput = digitsOnly, validationError = null) }
    }

    fun onDateSelected(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date, validationError = null) }
    }

    fun onPermissionResult(granted: Boolean) {
        if (!granted) {
            _uiState.update {
                it.copy(
                    permissionDeniedMessage = "Notification permission is required to keep the countdown pinned in your status bar."
                )
            }
        } else {
            _uiState.update { it.copy(permissionDeniedMessage = null) }
        }
    }

    fun saveAndStart() {
        val current = _uiState.value
        val trimmedName = current.eventName.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(validationError = "Enter an event name") }
            return
        }

        val today = LocalDate.now()
        val targetDate = when (current.inputMode) {
            InputMode.DAYS -> {
                val days = current.daysInput.toLongOrNull()
                if (days == null || days <= 0L) {
                    _uiState.update { it.copy(validationError = "Enter at least 1 day remaining") }
                    return
                }
                today.plusDays(days)
            }
            InputMode.DATE -> {
                if (!current.selectedDate.isAfter(today)) {
                    _uiState.update { it.copy(validationError = "Pick a future target date") }
                    return
                }
                current.selectedDate
            }
        }

        val daysLeft = ChronoUnit.DAYS.between(today, targetDate)
        val context = getApplication<Application>()

        viewModelScope.launch {
            storage.saveCountdown(trimmedName, targetDate)
            NotificationHelper.showOrUpdateNotification(
                context = context,
                eventName = trimmedName,
                daysLeft = daysLeft,
                targetDate = targetDate
            )
            MidnightUpdateWorker.scheduleNextMidnight(context)
        }
    }

    fun stopAndReset() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            MidnightUpdateWorker.cancelMidnightSchedule(context)
            NotificationHelper.cancelNotification(context)
            storage.clearCountdown()
            _uiState.update {
                CountdownUiState(
                    eventName = "",
                    inputMode = it.inputMode,
                    daysInput = "30",
                    selectedDate = LocalDate.now().plusDays(30)
                )
            }
        }
    }

    fun refreshOnResume() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val stored = storage.countdownFlow.first()
            val targetDate = stored.targetDate
            if (!stored.isActive || targetDate == null) return@launch

            val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), targetDate)
            if (daysLeft <= 0L) {
                NotificationHelper.cancelNotification(context)
                MidnightUpdateWorker.cancelMidnightSchedule(context)
                storage.markFinished()
            } else {
                NotificationHelper.showOrUpdateNotification(
                    context = context,
                    eventName = stored.eventName,
                    daysLeft = daysLeft,
                    targetDate = targetDate
                )
                MidnightUpdateWorker.scheduleNextMidnight(context)
            }
        }
    }
}
