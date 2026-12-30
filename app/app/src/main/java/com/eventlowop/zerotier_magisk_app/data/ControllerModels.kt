package com.eventlowop.zerotier_magisk_app.data

import java.time.Instant

/** Network IDs are 64-bit hexadecimal numbers; always use the canonical lowercase form. */
object NetworkId {
    private val idPattern = Regex("[0-9a-fA-F]{16}")
    fun normalize(input: String): String? = input.takeIf(idPattern::matches)?.lowercase()
}

data class ControllerStatus(
    val address: String,
    val version: String,
    val online: Boolean,
    val primaryPort: Int,
    val listeningOn: List<String>,
)

data class NetworkInfo(
    val id: String,
    val name: String,
    val status: String,
    val type: String,
    val assignedAddresses: List<String>,
    val allowManaged: Boolean,
    val allowDefault: Boolean,
    val allowGlobal: Boolean,
    val allowDNS: Boolean,
) {
    val authorized get() = status == "OK"
    val online get() = status == "OK" || status == "ACCESS_DENIED"
    val isPrivate get() = type == "PRIVATE"
}

data class PeerInfo(
    val address: String,
    val latency: Int?,
    val version: String?,
    val role: String,
    val preferredPath: String?,
    val tunneled: Boolean,
    val lastSend: Long?,
    val lastReceive: Long?,
) : Comparable<PeerInfo> {
    val isPlanet get() = role == "PLANET"
    override fun compareTo(other: PeerInfo) = compareValuesBy(
        this, other, { !it.isPlanet }, { it.tunneled }, { it.latency ?: Int.MAX_VALUE }, { it.address },
    )
}

object ControllerParser {
    private val hexAddress = Regex("[0-9a-fA-F]{10}")
    private val hexNetwork = Regex("[0-9a-fA-F]{16}")

    private fun Map<*, *>.intOrNull(key: String): Int? = when (val v = this[key]) {
        is Number -> v.toInt()
        else -> null
    }
    private fun Map<*, *>.longOrNull(key: String): Long? = (this[key] as? Number)?.toLong()
    private fun Map<*, *>.stringOrNull(key: String): String? = this[key] as? String

    private fun stringList(value: Any?): List<String> =
        (value as? List<*>)?.filterIsInstance<String>().orEmpty()

    fun status(raw: Map<*, *>): ControllerStatus {
        val config = raw["config"] as? Map<*, *>
        val settings = config?.get("settings") as? Map<*, *>
        return ControllerStatus(
            address = raw.stringOrNull("address")?.takeIf(hexAddress::matches).orEmpty(),
            version = raw.stringOrNull("version")?.take(40).orEmpty(),
            online = raw["online"] as? Boolean ?: false,
            primaryPort = settings?.intOrNull("primaryPort")?.coerceIn(0, 65535) ?: 0,
            listeningOn = stringList(settings?.get("listeningOn")),
        )
    }

    fun network(raw: Map<*, *>): NetworkInfo? {
        val id = raw.stringOrNull("id")?.takeIf(hexNetwork::matches)?.lowercase() ?: return null
        val addresses = stringList(raw["assignedAddresses"]).mapNotNull {
            it.takeIf { value -> value.length in 2..64 && value.none(Char::isWhitespace) }
        }
        return NetworkInfo(
            id = id,
            name = raw.stringOrNull("name")?.take(128).orEmpty(),
            status = raw.stringOrNull("status")?.take(32) ?: "UNKNOWN",
            type = raw.stringOrNull("type")?.take(16) ?: "UNKNOWN",
            assignedAddresses = addresses,
            allowManaged = raw["allowManaged"] as? Boolean ?: false,
            allowDefault = raw["allowDefault"] as? Boolean ?: false,
            allowGlobal = raw["allowGlobal"] as? Boolean ?: false,
            allowDNS = raw["allowDNS"] as? Boolean ?: false,
        )
    }

    fun networks(raw: Any?): List<NetworkInfo> =
        (raw as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(::network) }.orEmpty()

    fun peer(raw: Map<*, *>): PeerInfo? {
        val address = raw.stringOrNull("address")?.takeIf(hexAddress::matches)?.lowercase() ?: return null
        val paths = (raw["paths"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
        val live = paths.filter { it["active"] == true && it["expired"] != true }
        val preferred = live.firstOrNull { it["preferred"] == true } ?: live.firstOrNull()
        return PeerInfo(
            address = address,
            latency = raw.intOrNull("latency")?.takeIf { it >= 0 && it != Int.MAX_VALUE },
            version = raw.stringOrNull("version")?.take(24),
            role = raw.stringOrNull("role")?.take(16) ?: "LEAF",
            preferredPath = preferred?.stringOrNull("address")?.take(128),
            tunneled = raw["tunneled"] as? Boolean ?: false,
            lastSend = raw.longOrNull("lastSend")?.takeIf { it > 0 },
            lastReceive = raw.longOrNull("lastReceive")?.takeIf { it > 0 },
        )
    }

    fun peers(raw: Any?): List<PeerInfo> =
        (raw as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(::peer) }.orEmpty().sorted()
}

/** Keep the API root on the loopback interface, even if an input path contains a URL. */
fun controllerPath(networkId: String): String {
    val id = NetworkId.normalize(networkId) ?: error("invalid network id")
    return "/network/$id"
}

fun formatActivity(timestampMs: Long?, now: Instant = Instant.now()): String? {
    if (timestampMs == null) return null
    val elapsedSeconds = (now.toEpochMilli() - timestampMs).coerceAtLeast(0) / 1000
    return when {
        elapsedSeconds < 60 -> "${elapsedSeconds}s ago"
        elapsedSeconds < 3600 -> "${elapsedSeconds / 60}m ago"
        else -> "${elapsedSeconds / 3600}h ago"
    }
}
