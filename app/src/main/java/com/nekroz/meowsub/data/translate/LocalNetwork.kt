package com.nekroz.meowsub.data.translate

import android.content.Context
import android.content.pm.PackageManager
import java.net.URI

/**
 * Android 17 blocks apps targeting it from reaching devices on the local network (a
 * self-hosted translation server, say) unless they hold [PERMISSION]; blocked connections
 * simply time out.
 */
object LocalNetwork {
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    /**
     * Whether [url] points at the local network: a private, link-local or CGNAT (e.g. Tailscale)
     * IP, or a LAN-style host name. Loopback is not the local network. Names that only resolve
     * to a LAN address cannot be told apart here.
     */
    fun isLocal(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host }.getOrNull()
            ?.lowercase()?.removeSurrounding("[", "]")
            ?: return false
        if (host == "localhost" || host.startsWith("127.") || host == "::1") return false
        val parts = host.split('.')
        val ipv4 = parts.mapNotNull { part -> part.toIntOrNull()?.takeIf { it in 0..255 } }
        if (parts.size == 4 && ipv4.size == 4) {
            val (a, b) = ipv4
            return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
                (a == 169 && b == 254) || (a == 100 && b in 64..127)
        }
        if (':' in host) return host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80")
        return '.' !in host || LAN_SUFFIXES.any { host.endsWith(it) }
    }

    fun isGranted(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** [url] is on the local network and the app may not reach it. */
    fun isBlocked(context: Context, url: String): Boolean = isLocal(url) && !isGranted(context)

    private val LAN_SUFFIXES = listOf(".local", ".lan", ".home", ".home.arpa", ".internal")
}
