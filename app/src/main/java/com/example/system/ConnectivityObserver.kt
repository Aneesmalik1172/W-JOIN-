package com.example.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkStatus(
  val isOnline: Boolean = false,
  val transportLabel: String = "Offline",
)

class ConnectivityObserver(context: Context) {

  private val connectivityManager =
    context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  private val _networkStatus = MutableStateFlow(readCurrentNetworkStatus())
  val networkStatus: StateFlow<NetworkStatus> = _networkStatus.asStateFlow()

  private val callback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        _networkStatus.value = readCurrentNetworkStatus()
      }

      override fun onLost(network: Network) {
        _networkStatus.value = readCurrentNetworkStatus()
      }

      override fun onCapabilitiesChanged(
        network: Network,
        networkCapabilities: NetworkCapabilities,
      ) {
        _networkStatus.value = readCurrentNetworkStatus()
      }
    }

  init {
    runCatching { connectivityManager.registerDefaultNetworkCallback(callback) }
  }

  fun refresh() {
    _networkStatus.value = readCurrentNetworkStatus()
  }

  private fun readCurrentNetworkStatus(): NetworkStatus {
    val activeNetwork = connectivityManager.activeNetwork ?: return NetworkStatus(false, "Offline")
    val caps =
      connectivityManager.getNetworkCapabilities(activeNetwork)
        ?: return NetworkStatus(false, "Offline")
    val hasInternet =
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    if (!hasInternet) {
      return NetworkStatus(false, "Offline")
    }
    val transport =
      when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Online"
      }
    return NetworkStatus(true, transport)
  }
}
