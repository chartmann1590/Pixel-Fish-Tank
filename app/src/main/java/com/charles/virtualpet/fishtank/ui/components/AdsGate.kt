package com.charles.virtualpet.fishtank.ui.components

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** True once Google consent allows ads and the Mobile Ads SDK has started. */
object AdsGate {
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    fun markReady() {
        _ready.value = true
    }
}
