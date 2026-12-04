package com.vpnsentinel.app

import android.app.Application
import com.vpnsentinel.app.data.SentinelRepository
import com.vpnsentinel.app.monitor.NotificationHelper

class VpnSentinelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        SentinelRepository.getInstance(this)
    }
}
