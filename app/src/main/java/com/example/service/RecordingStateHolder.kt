package com.example.service

import com.example.model.RecordingEvent
import com.example.model.RecordingStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

object RecordingStateHolder {
    private val _status = MutableStateFlow<RecordingStatus>(RecordingStatus.Idle)
    val status: StateFlow<RecordingStatus> = _status.asStateFlow()

    private val _events = MutableSharedFlow<RecordingEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<RecordingEvent> = _events.asSharedFlow()

    fun updateStatus(newStatus: RecordingStatus) {
        _status.value = newStatus
    }

    fun emitEvent(event: RecordingEvent) {
        _events.tryEmit(event)
    }
}
