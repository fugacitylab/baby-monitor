package com.babymonitor.app.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.babymonitor.app.model.DiscoveredUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.util.concurrent.Executors

class NsdDiscoveryManager(private val context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val resolveExecutor = Executors.newSingleThreadExecutor()

    private val _discoveredUnits = MutableStateFlow<List<DiscoveredUnit>>(emptyList())
    val discoveredUnits: StateFlow<List<DiscoveredUnit>> = _discoveredUnits.asStateFlow()

    fun registerBabyUnit(serviceName: String, streamPort: Int, webPort: Int) {
        unregisterBabyUnit()
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName.take(48)
            this.serviceType = SERVICE_TYPE
            this.port = streamPort
            setAttribute("webPort", webPort.toString())
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        runCatching {
            nsdManager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun unregisterBabyUnit() {
        registrationListener?.let { listener ->
            runCatching { nsdManager.unregisterService(listener) }
        }
        registrationListener = null
    }

    fun startDiscovery() {
        stopDiscovery()
        _discoveredUnits.value = emptyList()

        runCatching {
            multicastLock = wifiManager?.createMulticastLock("BabyMonitorNsdLock")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("_babymonitor")) {
                    resolveService(service)
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _discoveredUnits.value = _discoveredUnits.value.filterNot {
                    it.name == service.serviceName
                }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }
        }

        discoveryListener = listener
        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveService(service: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                nsdManager.registerServiceInfoCallback(
                    service,
                    resolveExecutor,
                    object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit
                        override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                            val ipv4 = serviceInfo.hostAddresses.firstOrNull { it is Inet4Address }
                                ?: serviceInfo.hostAddresses.firstOrNull()
                            val hostStr = ipv4?.hostAddress ?: return
                            val webPortAttr = serviceInfo.attributes["webPort"]?.decodeToString()?.toIntOrNull()
                                ?: NetworkUtils.DEFAULT_WEB_PORT
                            upsertUnit(
                                DiscoveredUnit(
                                    name = serviceInfo.serviceName,
                                    host = hostStr,
                                    streamPort = serviceInfo.port,
                                    webPort = webPortAttr
                                )
                            )
                            runCatching { nsdManager.unregisterServiceInfoCallback(this) }
                        }

                        override fun onServiceLost() = Unit
                        override fun onServiceInfoCallbackUnregistered() = Unit
                    }
                )
            }
        } else {
            runCatching {
                nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val hostStr = serviceInfo.host?.hostAddress ?: return
                        val webPortAttr = serviceInfo.attributes["webPort"]?.decodeToString()?.toIntOrNull()
                            ?: NetworkUtils.DEFAULT_WEB_PORT
                        upsertUnit(
                            DiscoveredUnit(
                                name = serviceInfo.serviceName,
                                host = hostStr,
                                streamPort = serviceInfo.port,
                                webPort = webPortAttr
                            )
                        )
                    }
                })
            }
        }
    }

    private fun upsertUnit(unit: DiscoveredUnit) {
        val current = _discoveredUnits.value.toMutableList()
        val idx = current.indexOfFirst { it.host == unit.host && it.streamPort == unit.streamPort }
        if (idx >= 0) {
            current[idx] = unit
        } else {
            current.add(unit)
        }
        _discoveredUnits.value = current
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    companion object {
        const val SERVICE_TYPE = "_babymonitor._tcp."
    }
}
