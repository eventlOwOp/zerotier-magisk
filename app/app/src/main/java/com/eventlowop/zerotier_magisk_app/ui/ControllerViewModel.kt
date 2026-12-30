package com.eventlowop.zerotier_magisk_app.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.eventlowop.zerotier_magisk_app.R
import com.eventlowop.zerotier_magisk_app.data.ApiResult
import com.eventlowop.zerotier_magisk_app.data.ControllerParser
import com.eventlowop.zerotier_magisk_app.data.ControllerStatus
import com.eventlowop.zerotier_magisk_app.data.NetworkId
import com.eventlowop.zerotier_magisk_app.data.NetworkInfo
import com.eventlowop.zerotier_magisk_app.data.PeerInfo
import com.eventlowop.zerotier_magisk_app.data.ZtApi
import com.eventlowop.zerotier_magisk_app.data.LanResult
import com.eventlowop.zerotier_magisk_app.data.LanStatus
import com.eventlowop.zerotier_magisk_app.data.LanStore
import com.eventlowop.zerotier_magisk_app.data.controllerPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import android.app.Application

enum class ServiceState { Checking, Ready, NoToken, Unreachable }
enum class ThemePreference { System, Light, Dark }
enum class MessageTone { Info, Success, Warning, Error }
data class UiMessage(val id: Long, val text: String, val tone: MessageTone)

@Immutable
data class ControllerUiState(
    val status: ControllerStatus? = null,
    val service: ServiceState = ServiceState.Checking,
    val networks: List<NetworkInfo> = emptyList(),
    val peers: List<PeerInfo> = emptyList(),
    val networksLoaded: Boolean = false,
    val peersLoaded: Boolean = false,
    val refreshing: Boolean = false,
    val commandPending: Boolean = false,
    val theme: ThemePreference = ThemePreference.System,
    val lan: LanResult = LanResult.Unsupported(null),
    val lanPending: Boolean = false,
    val message: UiMessage? = null,
)

/** The screen does not mutate the service state: every success triggers a fresh API read. */
class ControllerViewModel(private val application: Application, private val api: ZtApi, private val lan: LanStore) :
    androidx.lifecycle.ViewModel() {
    private val prefs = application.getSharedPreferences("controller_preferences", 0)
    private val mutableState = MutableStateFlow(ControllerUiState(theme = runCatching {
        ThemePreference.valueOf(prefs.getString("theme", ThemePreference.System.name)!!)
    }.getOrDefault(ThemePreference.System)))
    val state: StateFlow<ControllerUiState> = mutableState.asStateFlow()
    private var refreshQueued = false

    init { refresh() }

    private fun message(text: String, tone: MessageTone = MessageTone.Info) = mutableState.update {
        it.copy(message = UiMessage(System.nanoTime(), text, tone))
    }

    private fun describe(result: ApiResult<*>): String = when (result) {
        ApiResult.NoToken -> string(R.string.service_no_token_hint)
        ApiResult.Unreachable -> string(R.string.network_service_unavailable)
        is ApiResult.HttpError -> string(R.string.request_failed, result.code)
        else -> string(R.string.network_action_failed)
    }

    private fun string(res: Int, vararg args: Any) = application.getString(res, *args)
    fun consumeMessage() = mutableState.update { it.copy(message = null) }

    fun refresh() {
        if (mutableState.value.refreshing) {
            refreshQueued = true
            return
        }
        mutableState.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            try {
                coroutineScope {
                    val status = async { api.request("GET", "/status") }
                    val networks = async { api.request("GET", "/network") }
                    val peers = async { api.request("GET", "/peer") }
                    val link = async { lan.read() }
                    val s = status.await()
                    val n = networks.await()
                    val p = peers.await()
                    mutableState.update { it.copy(lan = link.await()) }
                    when (s) {
                        is ApiResult.Success -> {
                            val parsed = ControllerParser.status(s.value as? Map<*, *> ?: emptyMap<String, Any?>())
                            mutableState.update { it.copy(status = parsed, service = ServiceState.Ready) }
                            if (n is ApiResult.Success) mutableState.update {
                                it.copy(networks = ControllerParser.networks(n.value), networksLoaded = true)
                            }
                            if (p is ApiResult.Success) mutableState.update {
                                it.copy(peers = ControllerParser.peers(p.value), peersLoaded = true)
                            }
                        }
                        ApiResult.NoToken -> mutableState.update { it.copy(service = ServiceState.NoToken, status = null, networksLoaded = false, peersLoaded = false) }
                        ApiResult.Unreachable -> mutableState.update { it.copy(service = ServiceState.Unreachable, status = null, networksLoaded = false, peersLoaded = false) }
                        is ApiResult.HttpError -> {
                            mutableState.update { it.copy(service = ServiceState.Unreachable, status = null) }
                            message(describe(s), MessageTone.Error)
                        }
                    }
                    if (s is ApiResult.Success && (n !is ApiResult.Success || p !is ApiResult.Success)) {
                        message(describe(if (n !is ApiResult.Success) n else p), MessageTone.Warning)
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                mutableState.update { it.copy(service = ServiceState.Unreachable, status = null) }
                message(string(R.string.service_unavailable), MessageTone.Error)
            } finally {
                mutableState.update { it.copy(refreshing = false) }
                if (refreshQueued) {
                    refreshQueued = false
                    refresh()
                }
            }
        }
    }

    fun selectTheme(value: ThemePreference) {
        prefs.edit().putString("theme", value.name).apply()
        mutableState.update { it.copy(theme = value) }
    }

    fun command(value: String) {
        require(value in setOf("start", "stop", "restart"))
        if (mutableState.value.commandPending) return
        mutableState.update { it.copy(commandPending = true) }
        viewModelScope.launch {
            val sent = withTimeoutOrNull(3500) { api.command(value) } ?: false
            mutableState.update { it.copy(commandPending = false) }
            message(string(if (sent) R.string.command_sent else R.string.module_not_ready), if (sent) MessageTone.Success else MessageTone.Warning)
            refresh()
        }
    }

    fun join(id: String) {
        val normalized = NetworkId.normalize(id)
        if (normalized == null) { message(string(R.string.network_id_length), MessageTone.Warning); return }
        if (mutableState.value.commandPending) return
        mutate(R.string.join_success) { api.request("PUT", controllerPath(normalized), "{}") }
    }

    fun leave(id: String) {
        val normalized = NetworkId.normalize(id) ?: return
        mutate(R.string.leave_success) { api.request("DELETE", controllerPath(normalized)) }
    }

    fun setLan(enabled: Boolean, target: String, hotspot: String) {
        val current = mutableState.value
        if (current.lanPending) return
        val status = (current.lan as? LanResult.Available)?.status
        val safeTarget = target.matches(Regex("zt[A-Za-z0-9_.-]{1,13}"))
        val safeHotspot = hotspot.matches(Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,14}"))
        if (status == null || (enabled && (!safeTarget || !safeHotspot || target == hotspot ||
                target !in status.targetCandidates || status.candidates.none { it.interfaceName == hotspot }))) {
            message(string(R.string.lan_select_interfaces), MessageTone.Warning); return
        }
        val request = "lan-${System.nanoTime()}-${if (enabled) "on" else "off"}"
        val command = if (enabled) "lan-on $request $target $hotspot" else "lan-off $request"
        mutableState.update { it.copy(lanPending = true) }
        viewModelScope.launch {
            try {
                val sent = withTimeoutOrNull(3500) { api.command(command) } ?: false
                if (!sent) { message(string(R.string.module_not_ready), MessageTone.Warning); return@launch }
                var latest: LanStatus? = null
                var answered = false
                for (attempt in 0 until 24) {
                    kotlinx.coroutines.delay(250)
                    latest = (lan.read() as? LanResult.Available)?.status ?: break
                    if (latest?.request == request) { answered = true; break }
                }
                if (answered) latest?.let { mutableState.update { old -> old.copy(lan = LanResult.Available(it)) } }
                if (!answered) message(string(R.string.lan_no_reply), MessageTone.Warning)
                else if (enabled) message(string(if (latest?.effective == true) R.string.lan_enabled_success else R.string.lan_request_pending), MessageTone.Success)
                else message(string(if (latest?.effective == false && !latest.waiting) R.string.lan_off_success else R.string.lan_request_pending), MessageTone.Success)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                message(string(R.string.lan_unknown), MessageTone.Warning)
            } finally {
                mutableState.update { it.copy(lanPending = false) }
                refresh()
            }
        }
    }

    private fun mutate(success: Int, action: suspend () -> ApiResult<*>) {
        if (mutableState.value.commandPending) return
        mutableState.update { it.copy(commandPending = true) }
        viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(7000) { action() }
                if (result is ApiResult.Success) {
                    message(string(success), MessageTone.Success)
                } else {
                    message(if (result == null) string(R.string.command_timeout) else describe(result), MessageTone.Warning)
                }
                refresh()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                message(string(R.string.network_action_failed), MessageTone.Warning)
            } finally { mutableState.update { it.copy(commandPending = false) } }
        }
    }

    class Factory(private val app: Application, private val api: ZtApi, private val lan: LanStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
            ControllerViewModel(app, api, lan) as T
    }
}

// Kept independent from the default M3 palette to make service states readable
// in both light and dark modes; the neutral surface hierarchy is restrained.
internal val LightControllerColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF2864D4), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0ECF4), onPrimaryContainer = Color(0xFF10346E),
    secondary = Color(0xFF3E5266), secondaryContainer = Color(0xFFE8ECF0), onSecondaryContainer = Color(0xFF2E3F50),
    tertiary = Color(0xFF1E7E45), tertiaryContainer = Color(0xFFE1F4E8), onTertiaryContainer = Color(0xFF0E4D28),
    error = Color(0xFFC93326), errorContainer = Color(0xFFFCE6E4), onErrorContainer = Color(0xFF7C1B14),
    background = Color(0xFFFCFCFC), surface = Color(0xFFFCFCFC), onSurface = Color(0xFF181B20),
    onSurfaceVariant = Color(0xFF555C66), outlineVariant = Color(0xFFDFE3EB),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF4F4F8),
    surfaceContainer = Color(0xFFEAEBF0), surfaceContainerHigh = Color(0xFFE1E4EB),
)
internal val DarkControllerColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF8CB8FF), onPrimary = Color(0xFF082452),
    primaryContainer = Color(0xFF1D3557), onPrimaryContainer = Color(0xFFD4E5FF),
    secondary = Color(0xFFC2CEDB), secondaryContainer = Color(0xFF272D35), onSecondaryContainer = Color(0xFFC2CEDB),
    tertiary = Color(0xFF6FD698), tertiaryContainer = Color(0xFF163B27), onTertiaryContainer = Color(0xFFC5F3D7),
    error = Color(0xFFFF8A7D), errorContainer = Color(0xFF4C1C18), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121316), surface = Color(0xFF121316), onSurface = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFFA4AAB4), outlineVariant = Color(0xFF2E323B),
    surfaceContainerLowest = Color(0xFF0C0D10), surfaceContainerLow = Color(0xFF17191D),
    surfaceContainer = Color(0xFF1B1D21), surfaceContainerHigh = Color(0xFF24272D),
)
