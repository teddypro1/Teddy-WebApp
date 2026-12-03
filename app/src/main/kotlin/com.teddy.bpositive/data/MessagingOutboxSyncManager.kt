package com.teddy.bpositive.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.teddy.bpositive.utils.hasValidatedInternet

/** App-lifetime network observer that resumes the durable chat outbox on connectivity. */
object MessagingOutboxSyncManager {
    private const val TAG = "TeddyMessageOutbox"

    @Volatile
    private var activeSession: SupabaseSessionManager.Session? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var appContext: Context? = null

    @Synchronized
    fun start(context: Context, session: SupabaseSessionManager.Session) {
        if (activeSession?.userId == session.userId &&
            activeSession?.accessToken == session.accessToken &&
            networkCallback != null
        ) {
            syncNow()
            return
        }

        stopInternal()
        val app = context.applicationContext
        val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        activeSession = session
        appContext = app
        connectivityManager = manager
        MessagingOutboxJobScheduler.schedule(app)

        if (manager != null) {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    syncIfValidated()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                        syncNow()
                    }
                }
            }
            networkCallback = callback
            try {
                manager.registerDefaultNetworkCallback(callback)
            } catch (error: Exception) {
                networkCallback = null
                Log.w(TAG, "Could not register connectivity callback; app-resume retry remains available.", error)
            }
        }

        syncNow()
    }

    @Synchronized
    fun stop(userId: String?) {
        if (userId.isNullOrBlank() || activeSession?.userId != userId) return
        stopInternal()
    }

    @Synchronized
    private fun stopInternal() {
        val callback = networkCallback
        val manager = connectivityManager
        if (callback != null && manager != null) {
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        connectivityManager = null
        appContext = null
        activeSession = null
    }

    private fun syncIfValidated() {
        val context = appContext ?: return
        if (hasValidatedInternet(context)) syncNow()
    }

    private fun syncNow() {
        val context = appContext ?: return
        val session = activeSession ?: return
        if (!hasValidatedInternet(context)) return
        MessagingRepository.syncPendingMessages(context, session)
    }
}
