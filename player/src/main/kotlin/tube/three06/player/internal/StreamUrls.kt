package tube.three06.player.internal

import java.util.concurrent.TimeUnit

object StreamUrls {
    private val queryExpire = Regex("[?&]expire=(\\d+)")
    private val pathExpire = Regex("/expire/(\\d+)(?:/|$)")

    fun expiresAtMillis(url: String?): Long? {
        if (url.isNullOrEmpty()) return null
        val match = queryExpire.find(url) ?: pathExpire.find(url)
        return match?.groupValues?.get(1)?.toLongOrNull()?.let { TimeUnit.SECONDS.toMillis(it) }
    }

    fun earliestExpiry(urls: List<String?>, fallback: Long): Long =
        urls.mapNotNull { expiresAtMillis(it) }.minOrNull() ?: fallback

    fun stripQueryParam(url: String, name: String): String =
        url.replace(Regex("&$name=[^&]*"), "")

    fun queryParam(url: String, name: String): String? =
        Regex("[?&]$name=([^&]*)").find(url)?.groupValues?.get(1)

    private val nodeHost = Regex("^(https?://rr?\\d+---)(sn-[a-z0-9-]+)(\\.googlevideo\\.com)(?=[/:?])")

    /**
     * The same stream URL on each of the other cache nodes its `mn` parameter lists. The first
     * node is often inside the viewer's ISP and can be unreachable, e.g. IPv6-only.
     */
    fun alternateNodeUrls(url: String): List<String> {
        val host = nodeHost.find(url) ?: return emptyList()
        val current = host.groupValues[2]
        val nodes = queryParam(url, "mn")?.replace("%2C", ",", ignoreCase = true)?.split(',').orEmpty()
        return nodes.filter { it.startsWith("sn-") && it != current }.distinct().map { node ->
            host.groupValues[1] + node + host.groupValues[3] + url.substring(host.range.last + 1)
        }
    }

    fun withQueryParam(url: String, name: String, value: String): String {
        val regex = Regex("([?&]$name=)[^&]*")
        return if (regex.containsMatchIn(url)) regex.replace(url, "$1$value") else "$url&$name=$value"
    }
}
