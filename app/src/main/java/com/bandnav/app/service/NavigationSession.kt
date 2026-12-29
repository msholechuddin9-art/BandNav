package com.bandnav.app.service

import com.bandnav.app.core.BandNotificationPayload
import com.bandnav.app.core.NavRoute
import com.bandnav.app.core.NavigationSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared in-process state between NavigationService, NavigationListenerService,
 * and the Compose UI.
 */
object NavigationSession {
    private val _snapshot = MutableStateFlow(NavigationSnapshot())
    val snapshot: StateFlow<NavigationSnapshot> = _snapshot.asStateFlow()

    @Volatile
    var pendingRoute: NavRoute? = null

    fun update(transform: (NavigationSnapshot) -> NavigationSnapshot) {
        _snapshot.value = transform(_snapshot.value)
    }

    fun publishBandPreview(payload: BandNotificationPayload) {
        _snapshot.value = _snapshot.value.copy(latestBandPayload = payload)
    }

    fun reset() {
        _snapshot.value = NavigationSnapshot()
    }
}
