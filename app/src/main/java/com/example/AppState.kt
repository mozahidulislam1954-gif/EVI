package com.example

import com.example.live.ZoyaState
import kotlinx.coroutines.flow.MutableStateFlow

object AppState {
    val zoyaState = MutableStateFlow(ZoyaState.IDLE)
    val amplitude = MutableStateFlow(0f)
    val errorMessage = MutableStateFlow<String?>(null)
    val isMicMuted = MutableStateFlow(false)
}
