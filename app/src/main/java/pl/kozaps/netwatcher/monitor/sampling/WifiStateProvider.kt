package pl.kozaps.netwatcher.monitor.sampling

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Tells whether Wi-Fi is the active network right now. Informational only. */
fun interface WifiStateProvider {
    /** `true` if the active default network uses the Wi-Fi transport. */
    fun isWifiActive(): Boolean
}

/** One-shot query of [ConnectivityManager]; no callbacks are registered. */
class ConnectivityWifiStateProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : WifiStateProvider {
    override fun isWifiActive(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
