package com.mcosta.mybooks

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Calls [onRestored] whenever the phone gets a network (again), for as long as the app runs: library sync then sends
 * the changes waiting offline at once, instead of after its retry delay. Called again once that network is validated
 * (it reaches the internet), which is when the idle sign-out can end a session.
 */
internal fun followConnectivity(context: Context, onRestored: () -> Unit) {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
    manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        private val validated = mutableSetOf<Network>()

        override fun onAvailable(network: Network) = onRestored()

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val valid = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val newly = synchronized(validated) { if (valid) validated.add(network) else validated.remove(network).let { false } }
            if (newly) onRestored()
        }

        override fun onLost(network: Network) {
            synchronized(validated) { validated.remove(network) }
        }
    })
}
