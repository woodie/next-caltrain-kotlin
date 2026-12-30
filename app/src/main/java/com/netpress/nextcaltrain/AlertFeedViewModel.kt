package com.netpress.nextcaltrain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// Caltrain's current train alerts, fetched at most every 2 minutes; none if the feed can't be read.
class AlertFeedViewModel(private val httpClient: ScheduleHttpClient = JdkHttpScheduleHttpClient()) : ViewModel() {
    private val _alerts = MutableStateFlow<List<ServiceAlert>>(emptyList())
    val alerts: StateFlow<List<ServiceAlert>> = _alerts.asStateFlow()

    private var lastFetchMillis: Long? = null

    suspend fun refreshIfDue(nowMillis: Long = System.currentTimeMillis()) {
        lastFetchMillis?.let { if (nowMillis - it < REFRESH_INTERVAL_MS) return }
        lastFetchMillis = nowMillis
        // In viewModelScope, so leaving the home screen mid-fetch doesn't cancel it and lose the alerts.
        viewModelScope.launch {
            _alerts.value = try {
                ServiceAlert.fetchFromNetwork(httpClient)
            } catch (e: Exception) {
                emptyList()
            }
        }.join()
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 2 * 60 * 1000L
    }
}
