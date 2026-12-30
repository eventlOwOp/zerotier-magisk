package com.eventlowop.zerotier_magisk_app.data

import java.io.File
import java.io.IOException

/**
 * The app only reads module status and sends a small request. The privileged
 * script revalidates every argument and owns all firewall changes.
 */
data class LanStatus(
    val state: String,
    val request: String,
    val target: String,
    val hotspot: String,
    val cidr: String,
    val reason: String,
    val requested: Boolean,
    val targetCandidates: List<String>,
    val candidates: List<HotspotCandidate>,
) {
    val effective get() = state == "enabled"
    val waiting get() = state == "waiting"
    val error get() = state == "error"
}

data class HotspotCandidate(val interfaceName: String, val address: String)

sealed interface LanResult {
    data class Available(val status: LanStatus) : LanResult
    data class Unsupported(val status: LanStatus?) : LanResult
}

object LanProtocol {
    private val safeToken = Regex("[A-Za-z0-9_.-]{1,40}")
    private val validState = setOf("disabled", "waiting", "enabled", "error")
    private val knownReasons = setOf("", "target_unavailable", "hotspot_unavailable",
        "hotspot_no_ipv4", "forwarding_off", "invalid_target", "invalid_hotspot", "cleanup_failed", "rule_apply_failed")

    fun parse(raw: String?): LanResult {
        if (raw == null) return LanResult.Unsupported(null)
        val lines = raw.lines()
        if (lines.firstOrNull() != "version=1") return LanResult.Unsupported(null)
        val values = mutableMapOf<String, String>()
        val candidates = mutableListOf<HotspotCandidate>()
        val targets = mutableListOf<String>()
        var savedTarget = ""
        var savedHotspot = ""
        for (line in lines.drop(1)) {
            if (line.startsWith("iface=")) {
                val (name, address) = line.removePrefix("iface=").split('|', limit = 2).takeIf { it.size == 2 } ?: continue
                if (validInterface(name) && safeAddress(address)) candidates += HotspotCandidate(name, address)
            } else if (line.startsWith("target=")) {
                val name = line.removePrefix("target=")
                if (name.matches(Regex("zt[A-Za-z0-9_.-]{1,13}"))) {
                    if (savedTarget.isEmpty()) {
                        savedTarget = name
                        values["target"] = name
                    }
                    targets += name
                }
            } else {
                val pair = line.split('=', limit = 2).takeIf { it.size == 2 } ?: continue
                if (pair[0] in setOf("state", "enabled", "request", "target", "hotspot", "cidr", "reason") && pair[0] !in values) {
                    values[pair[0]] = pair[1]
                    if (pair[0] == "target" && pair[1].matches(Regex("zt[A-Za-z0-9_.-]{1,13}"))) savedTarget = pair[1]
                    if (pair[0] == "hotspot") savedHotspot = pair[1].takeIf(safeToken::matches).orEmpty()
                }
            }
        }
        val state = values["state"] ?: return LanResult.Unsupported(null)
        if (state !in validState) return LanResult.Unsupported(null)
        fun token(key: String) = values[key]?.takeIf(safeToken::matches).orEmpty()
        val reason = values["reason"]?.takeIf { it in knownReasons }.orEmpty()
        val status = LanStatus(state, token("request"), token("target"), token("hotspot"),
            values["cidr"]?.takeIf(::safeAddress).orEmpty(), reason,
            values["enabled"] == "1",
            (listOf(savedTarget) + targets).filter { it.isNotEmpty() }.distinct().take(16),
            (candidates.map { it.interfaceName } + savedHotspot).filter { validInterface(it) }.distinct()
                .map { name -> candidates.firstOrNull { it.interfaceName == name } ?: HotspotCandidate(name, "") }.take(8))
        return LanResult.Available(status)
    }

    private fun validInterface(name: String) = name.isNotEmpty() && name.length <= 15 &&
        name.all { it.isLetterOrDigit() || it in "_.-" } && !name.startsWith("zt")

    private fun safeAddress(address: String): Boolean =
        address.length in 4..43 && address.none(Char::isWhitespace) &&
            address.substringBefore('/').let { ip ->
                ip.isNotEmpty() && (ip.all { it.isDigit() || it == '.' } || ip.all { it.isDigit() || it in "abcdefABCDEF:" })
            }
}

class LanStore(private val appData: File) {
    private val status = File(appData, "run/lan-status")

    /** Prefer the private copy; never follow a symlink supplied by another app. */
    fun read(): LanResult {
        return try {
            if (!status.isFile || status.length() > 4096 ||
                status.canonicalFile.parentFile != File(appData.canonicalPath, "run")) return LanResult.Unsupported(null)
            LanProtocol.parse(status.readText())
        } catch (_: IOException) { LanResult.Unsupported(null) }
    }
}
