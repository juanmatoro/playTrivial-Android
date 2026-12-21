package com.juanmatoro.playtrivial.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Anuncio y búsqueda de partidas en la red local con NSD (Bonjour / mDNS).
 * El tipo de servicio es "_playtrivial._tcp" y el nombre "Trivial-<código>".
 * Todos los avisos llegan en el hilo principal.
 */
class TrivialNsd(context: Context) {

    companion object {
        // Con el punto final, como pide NsdManager
        const val SERVICE_TYPE = "_playtrivial._tcp."
        const val SERVICE_PREFIX = "Trivial-"
    }

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var isResolving = false

    // MARK: - Anfitrión

    /** Anuncia la partida. `onRegistered` recibe el nombre con el que ha quedado anunciada. */
    fun register(serviceName: String, port: Int, onRegistered: (String) -> Unit, onFailed: (Int) -> Unit) {
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName
            serviceType = SERVICE_TYPE
            this.port = port
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(registered: NsdServiceInfo) {
                mainHandler.post { onRegistered(registered.serviceName) }
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                mainHandler.post { onFailed(errorCode) }
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        nsdManager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    fun unregister() {
        registrationListener?.let { listener ->
            runCatching { nsdManager.unregisterService(listener) }
        }
        registrationListener = null
    }

    // MARK: - Invitado

    /**
     * Busca la partida con ese nombre y la resuelve a dirección y puerto.
     * La búsqueda sigue hasta `stopDiscovery()`; el tiempo máximo lo pone quien llama.
     */
    fun discover(serviceName: String, onResolved: (InetAddress, Int) -> Unit, onFailed: (String) -> Unit) {
        acquireMulticastLock()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                // Android puede añadir sufijos como " (2)" si hay nombres repetidos: solo vale el exacto
                if (service.serviceName != serviceName) return
                mainHandler.post { resolve(service, onResolved, onFailed) }
            }

            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                mainHandler.post { onFailed("No se ha podido buscar la partida (error $errorCode).") }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    @Suppress("DEPRECATION")
    private fun resolve(service: NsdServiceInfo, onResolved: (InetAddress, Int) -> Unit, onFailed: (String) -> Unit) {
        // Solo se puede resolver un servicio a la vez
        if (isResolving || discoveryListener == null) return
        isResolving = true
        nsdManager.resolveService(service, object : NsdManager.ResolveListener {
            override fun onServiceResolved(resolved: NsdServiceInfo) {
                mainHandler.post {
                    isResolving = false
                    if (discoveryListener == null) return@post
                    val address = hostAddress(resolved)
                    if (address == null) {
                        onFailed("No se ha podido conectar con la partida.")
                        return@post
                    }
                    stopDiscovery()
                    onResolved(address, resolved.port)
                }
            }

            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                // Se seguirá intentando con el siguiente anuncio que llegue
                mainHandler.post { isResolving = false }
            }
        })
    }

    @Suppress("DEPRECATION")
    private fun hostAddress(info: NsdServiceInfo): InetAddress? {
        if (Build.VERSION.SDK_INT >= 34) {
            val addresses = info.hostAddresses
            return addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull()
        }
        return info.host
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        isResolving = false
        releaseMulticastLock()
    }

    // MARK: - Multicast

    private fun acquireMulticastLock() {
        if (multicastLock != null) return
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        multicastLock = wifi.createMulticastLock("playTrivial").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseMulticastLock() {
        multicastLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
        multicastLock = null
    }

    fun release() {
        unregister()
        stopDiscovery()
    }
}
