package com.bandnav.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.bandnav.app.core.ExternalNotificationParser
import com.bandnav.app.core.NavStatus
import com.bandnav.app.data.SettingsStore

/**
 * Optional bridge that listens for active turn-by-turn notifications from
 * Google Maps, Petal Maps, and Waze (plus optional incoming messaging calls),
 * reformats them cleanly, and forwards them to Huawei Band 8 & Band 9 via
 * Huawei Health.
 */
class NavigationListenerService : NotificationListenerService() {
    private lateinit var settingsStore: SettingsStore
    private var lastAlertTag: String = ""
    private var lastAlertTimeMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val settings = settingsStore.loadSettings()
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        // Avoid double buzzing if BandNav's own route navigation is currently running
        val navStatus = NavigationSession.snapshot.value.status
        val ownNavActive = navStatus == NavStatus.NAVIGATING || navStatus == NavStatus.SIMULATING

        if (settings.forwardExternalMaps && !ownNavActive &&
            ExternalNotificationParser.SUPPORTED_NAV_PACKAGES.containsKey(pkg)
        ) {
            val payload = ExternalNotificationParser.parseNavigation(
                packageName = pkg,
                title = title,
                text = text,
                subText = subText,
                displayMode = settings.bandDisplayMode
            ) ?: return

            if (isDuplicate(payload.alertTag, minIntervalMs = 3_500L)) return

            NavigationSession.publishBandPreview(payload)
            BandNotificationDispatcher.postBandAlert(
                context = this,
                payload = payload,
                autoDismissPrevious = settings.autoDismissPreviousCard
            )
            return
        }

        if (settings.forwardIncomingCalls &&
            ExternalNotificationParser.SUPPORTED_CALL_PACKAGES.containsKey(pkg)
        ) {
            val isCallCategory = sbn.notification.category == Notification.CATEGORY_CALL
            val payload = ExternalNotificationParser.parseIncomingCall(
                packageName = pkg,
                title = title,
                text = text,
                isCallCategory = isCallCategory
            ) ?: return

            if (isDuplicate(payload.alertTag, minIntervalMs = 8_000L)) return

            NavigationSession.publishBandPreview(payload)
            BandNotificationDispatcher.postBandAlert(
                context = this,
                payload = payload,
                autoDismissPrevious = false
            )
        }
    }

    private fun isDuplicate(tag: String, minIntervalMs: Long): Boolean {
        val now = System.currentTimeMillis()
        if (tag == lastAlertTag && (now - lastAlertTimeMs) < minIntervalMs) {
            return true
        }
        lastAlertTag = tag
        lastAlertTimeMs = now
        return false
    }
}
