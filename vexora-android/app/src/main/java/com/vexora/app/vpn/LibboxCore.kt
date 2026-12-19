package com.vexora.app.vpn

import android.net.ConnectivityManager
import android.net.VpnService
import com.vexora.app.data.TraceLog
import com.vexora.app.data.VpnPrefs
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.RoutePrefix
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface

/** sing-box core (libbox 1.13.14). Runs the proxy and asks the VPN service for the TUN device. */
class LibboxCore(service: VpnService) : TunnelCore {

    init {
        LibboxRuntime.service = service
    }

    override fun start(config: String): Boolean = LibboxRuntime.start(config)

    override fun stop() = LibboxRuntime.stop()
}

/**
 * Lives for the whole app process. The native command server is created once and reused,
 * so reconnecting does not rebuild it. Every callback reads the VPN service that is running now.
 */
private object LibboxRuntime {

    @Volatile
    var service: VpnService? = null

    @Volatile
    private var server: CommandServer? = null

    @Volatile
    private var setupDone = false

    @Volatile
    private var defaultListener: InterfaceUpdateListener? = null

    private fun svc(): VpnService = service ?: throw IllegalStateException("VPN service is not running")

    private fun log(message: String) {}

    private fun event(message: String) {
        service?.let { TraceLog.log(it, message) }
    }

    fun start(config: String): Boolean {
        event("core: start")
        ensureSetup()
        val cs = server ?: createServer().also { server = it }
        event("core: startOrReloadService begin")
        cs.startOrReloadService(config, OverrideOptions())
        event("core: startOrReloadService done")
        return true
    }

    fun stop() {
        event("core: stop begin")
        defaultListener = null
        server?.let { runCatching { it.closeService() } }
        event("core: stop done")
    }

    private fun createServer(): CommandServer {
        val handler = object : CommandServerHandler {
            override fun getSystemProxyStatus(): SystemProxyStatus = SystemProxyStatus()
            override fun serviceReload() {}
            override fun serviceStop() {}
            override fun setSystemProxyEnabled(enabled: Boolean) {}
            override fun writeDebugMessage(message: String) {}
        }
        event("core: newCommandServer begin")
        val created = Libbox.newCommandServer(handler, platform)
        created.start()
        event("core: command server started")
        return created
    }

    private fun ensureSetup() {
        if (setupDone) return
        event("core: setup begin")
        val s = svc()
        val options = SetupOptions()
        options.setBasePath(s.filesDir.path)
        options.setWorkingPath(s.filesDir.path)
        options.setTempPath(s.cacheDir.path)
        options.setDebug(false)
        options.setCommandServerListenPort(Libbox.availablePort(10000))
        options.setCommandServerSecret(Libbox.randomHex(16).value)
        Libbox.setup(options)
        setupDone = true
        event("core: setup done")
    }

    private fun buildTun(options: TunOptions): Int {
        val s = svc()
        val builder = s.Builder()
        builder.setSession("VEXORA")
        builder.setMtu(options.getMTU())
        options.getInet4Address()?.forEachPrefix { builder.addAddress(it.address(), it.prefix()) }
        options.getInet6Address()?.forEachPrefix { builder.addAddress(it.address(), it.prefix()) }
        options.getInet4RouteAddress()?.forEachPrefix { builder.addRoute(it.address(), it.prefix()) }
        options.getInet6RouteAddress()?.forEachPrefix { builder.addRoute(it.address(), it.prefix()) }
        options.getDNSServerAddress()?.value?.let { dns -> runCatching { builder.addDnsServer(dns) } }

        val include = options.getIncludePackage()
        val exclude = options.getExcludePackage()
        if (VpnPrefs.splitOn(s)) {
            VpnPrefs.apps(s).forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
        } else if (include != null && include.len() > 0) {
            while (include.hasNext()) runCatching { builder.addAllowedApplication(include.next()) }
        } else if (exclude != null) {
            while (exclude.hasNext()) runCatching { builder.addDisallowedApplication(exclude.next()) }
        }

        event("tun: establish begin")
        val pfd = builder.establish() ?: throw IllegalStateException("VPN establish returned null")
        event("tun: establish ok")
        return pfd.detachFd()
    }

    private fun notifyDefaultInterface(listener: InterfaceUpdateListener) {
        val cm = svc().getSystemService(ConnectivityManager::class.java) ?: return
        val network = cm.activeNetwork ?: return
        val name = cm.getLinkProperties(network)?.interfaceName ?: return
        val index = runCatching { java.net.NetworkInterface.getByName(name)?.index ?: 0 }.getOrDefault(0)
        listener.updateDefaultInterface(name, index, cm.isActiveNetworkMetered, false)
    }

    private fun activeInterfaces(): NetworkInterfaceIterator {
        val items = mutableListOf<LibboxNetworkInterface>()
        val cm = svc().getSystemService(ConnectivityManager::class.java)
        val name = cm?.activeNetwork?.let { cm.getLinkProperties(it)?.interfaceName }
        if (cm != null && name != null) {
            val ni = java.net.NetworkInterface.getByName(name)
            if (ni != null) {
                val addresses = ni.interfaceAddresses.mapNotNull { a ->
                    a.address?.hostAddress?.let { "$it/${a.networkPrefixLength}" }
                }
                items.add(LibboxNetworkInterface().apply {
                    setName(ni.name ?: name)
                    setIndex(ni.index)
                    setMTU(ni.mtu)
                    setFlags(IFF_UP or IFF_RUNNING or IFF_MULTICAST)
                    setAddresses(ListStringIterator(addresses))
                    setDNSServer(ListStringIterator(emptyList()))
                    setMetered(cm.isActiveNetworkMetered)
                })
            }
        }
        return iteratorOf(items)
    }

    private fun iteratorOf(items: List<LibboxNetworkInterface>): NetworkInterfaceIterator =
        object : NetworkInterfaceIterator {
            private val iterator = items.iterator()
            override fun hasNext(): Boolean = iterator.hasNext()
            override fun next(): LibboxNetworkInterface = iterator.next()
        }

    private val platform = object : PlatformInterface {
        override fun autoDetectInterfaceControl(fd: Int) {
            log("tun: protect fd=$fd")
            runCatching { svc().protect(fd) }.onFailure { log("protect error: $it") }
        }

        override fun usePlatformAutoDetectInterfaceControl(): Boolean = true
        override fun useProcFS(): Boolean = false
        override fun clearDNSCache() {}
        override fun underNetworkExtension(): Boolean = false
        override fun includeAllNetworks(): Boolean = false
        override fun localDNSTransport(): LocalDNSTransport? = null
        override fun readWIFIState(): WIFIState? = null
        override fun systemCertificates(): StringIterator? = null
        override fun sendNotification(notification: Notification) {}

        override fun findConnectionOwner(
            ipProtocol: Int,
            sourceAddress: String,
            sourcePort: Int,
            destinationAddress: String,
            destinationPort: Int
        ): ConnectionOwner = ConnectionOwner()

        override fun getInterfaces(): NetworkInterfaceIterator =
            runCatching { activeInterfaces() }.getOrElse {
                log("getInterfaces error: $it")
                iteratorOf(emptyList())
            }

        override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
            defaultListener = listener
            runCatching { notifyDefaultInterface(listener) }.onFailure { log("monitor error: $it") }
        }

        override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
            if (defaultListener === listener) defaultListener = null
        }

        override fun openTun(options: TunOptions): Int = buildTun(options)
    }

    private const val IFF_UP = 0x1
    private const val IFF_RUNNING = 0x40
    private const val IFF_MULTICAST = 0x1000
}

private fun RoutePrefixIterator.forEachPrefix(block: (RoutePrefix) -> Unit) {
    while (hasNext()) block(next())
}

private class ListStringIterator(private val items: List<String>) : StringIterator {
    private var index = 0
    override fun hasNext(): Boolean = index < items.size
    override fun len(): Int = items.size
    override fun next(): String = items[index++]
}
