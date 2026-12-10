package pe.ruletea.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.InetAddress
import pe.ruletea.engine.LanInvitation

/** Bind only a private IPv4 address on a currently connected Wi-Fi network; no discovery or DNS. */
internal class WifiLan private constructor(private val manager: ConnectivityManager,val network: Network,
    val address: Inet4Address,private val prefix: Int) {
    fun accepts(peer: InetAddress): Boolean {
        val a=address.address
        val b=peer.address
        if(!LanInvitation.isPrivateIpv4(b) || a.contentEquals(b)) return false
        for(i in 0..3) {
            val bits=(prefix-i*8).coerceIn(0,8)
            val mask=(255 shl (8-bits)) and 255
            if((a[i].toInt() and mask)!=(b[i].toInt() and mask)) return false
        }
        return true
    }
    fun current(): Boolean=manager.getNetworkCapabilities(network)?.let(::wifi)==true &&
        manager.getLinkProperties(network)?.linkAddresses?.any { it.address==address && it.prefixLength==prefix }==true
    companion object {
        private fun wifi(c: NetworkCapabilities)=c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        // Include Wi-Fi without Internet validation (Android may choose cellular as default).
        @Suppress("DEPRECATION")
        fun find(context: Context): WifiLan {
            val manager=context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val candidates=(listOfNotNull(manager.activeNetwork)+manager.allNetworks.toList()).distinct().mapNotNull { network ->
                if(manager.getNetworkCapabilities(network)?.let(::wifi)!=true) return@mapNotNull null
                val link=manager.getLinkProperties(network)?.linkAddresses?.firstOrNull {
                    it.address is Inet4Address && LanInvitation.isPrivateIpv4(it.address.address) && it.prefixLength in 1..32
                } ?: return@mapNotNull null
                WifiLan(manager,network,link.address as Inet4Address,link.prefixLength)
            }
            return candidates.firstOrNull { it.network==manager.activeNetwork } ?: candidates.singleOrNull() ?: error("WIFI_UNAVAILABLE")
        }
    }
}
