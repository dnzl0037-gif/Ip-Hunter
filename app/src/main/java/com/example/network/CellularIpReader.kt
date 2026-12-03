package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.provider.Settings
import com.example.domain.IpAddressParser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.net.Inet4Address

data class NetworkSnapshot(
    val cellularIpv4: String? = null,
    val isWifiConnected: Boolean = false,
    val isAirplaneModeOn: Boolean = false,
)

class CellularIpReader(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun readCellularIpv4(): String? {
        val candidates = mutableListOf<String?>()
        @Suppress("DEPRECATION")
        val networks = connectivityManager.allNetworks
        for (network in networks) {
            val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) continue

            val linkProps = connectivityManager.getLinkProperties(network) ?: continue
            for (linkAddress in linkProps.linkAddresses) {
                val inetAddress = linkAddress.address
                if (inetAddress is Inet4Address) {
                    candidates.add(inetAddress.hostAddress)
                }
            }
        }
        return IpAddressParser.selectBestCellularIpv4(candidates)
    }

    fun isWifiConnected(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork
        if (activeNetwork != null) {
            val activeCaps = connectivityManager.getNetworkCapabilities(activeNetwork)
            if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                return true
            }
        }
        @Suppress("DEPRECATION")
        val networks = connectivityManager.allNetworks
        return networks.any { network ->
            val caps = connectivityManager.getNetworkCapabilities(network) ?: return@any false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    fun isAirplaneModeOn(): Boolean {
        return try {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) != 0
        } catch (_: Throwable) {
            false
        }
    }

    fun snapshot(): NetworkSnapshot = NetworkSnapshot(
        cellularIpv4 = readCellularIpv4(),
        isWifiConnected = isWifiConnected(),
        isAirplaneModeOn = isAirplaneModeOn(),
    )

    fun observeNetworkSnapshot(): Flow<NetworkSnapshot> = callbackFlow {
        trySend(snapshot())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(snapshot())
            }

            override fun onLost(network: Network) {
                trySend(snapshot())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                trySend(snapshot())
            }

            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: android.net.LinkProperties
            ) {
                trySend(snapshot())
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching {
            connectivityManager.registerNetworkCallback(request, callback)
        }

        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()
}
