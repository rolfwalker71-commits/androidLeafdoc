package ch.rolfwalker.leafdoc.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.rolfwalker.leafdoc.api.ApiJson
import ch.rolfwalker.leafdoc.core.Prefs
import kotlinx.serialization.Serializable

/** Connection state. `simulateOffline` is for testing (demo, conflict resolution) without airplane mode. */
class NetworkMonitor(ctx: Context) {
    var pathSatisfied by mutableStateOf(true)
        private set
    var simulateOffline by mutableStateOf(Prefs.bool("simulateOffline"))
        private set
    var onReconnect: (() -> Unit)? = null

    val isOnline: Boolean get() = pathSatisfied && !simulateOffline

    private val cm = ctx.getSystemService(ConnectivityManager::class.java)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    init {
        pathSatisfied = current()
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { main.post { update(true) } }
            override fun onLost(network: Network) { main.post { update(current()) } }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                main.post { update(ok) }
            }
        })
    }

    private fun current(): Boolean = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    private fun update(ok: Boolean) {
        val before = isOnline
        pathSatisfied = ok
        if (!before && isOnline) onReconnect?.invoke()
    }

    fun setSimulate(v: Boolean) {
        val before = isOnline
        simulateOffline = v
        Prefs.set("simulateOffline", v)
        if (!before && isOnline) onReconnect?.invoke()
    }
}

@Serializable
data class SyncSettings(
    /** Keep all PDFs on the device (thumbnails included). The cache limit does not apply then. */
    val pinAll: Boolean = false,
    val pinInbox: Boolean = true,
    val pinFavorites: Boolean = true,
    val recentDays: Int = 90,
    val pinTagIds: List<Int> = emptyList(),
    val maxCacheMB: Int = 2000,
    val syncOnForeground: Boolean = true,
    /** Report new documents in the inbox (local notification after the background sync) */
    val notifyInbox: Boolean = false,
) {
    fun save(account: String) = Prefs.set("syncSettings.$account", ApiJson.encodeToString(serializer(), this))

    companion object {
        fun load(account: String): SyncSettings =
            Prefs.string("syncSettings.$account")?.let { runCatching { ApiJson.decodeFromString(serializer(), it) }.getOrNull() } ?: SyncSettings()
    }
}
