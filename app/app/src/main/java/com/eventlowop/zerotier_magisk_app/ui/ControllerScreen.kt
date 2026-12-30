package com.eventlowop.zerotier_magisk_app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eventlowop.zerotier_magisk_app.R
import com.eventlowop.zerotier_magisk_app.data.ControllerStatus
import com.eventlowop.zerotier_magisk_app.data.NetworkInfo
import com.eventlowop.zerotier_magisk_app.data.PeerInfo
import com.eventlowop.zerotier_magisk_app.data.formatActivity
import com.eventlowop.zerotier_magisk_app.data.HotspotCandidate
import com.eventlowop.zerotier_magisk_app.data.LanResult
import com.eventlowop.zerotier_magisk_app.data.LanStatus
import java.util.Locale
import java.time.Instant

private enum class Tab(val title: Int, val icon: ImageVector) {
    Status(R.string.status_tab, Icons.Default.Shield),
    Networks(R.string.networks_tab, Icons.Default.Lan),
    Peers(R.string.peers_tab, Icons.Default.Devices),
    Lan(R.string.lan_tab, Icons.Default.Science),
    Settings(R.string.settings_tab, Icons.Default.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControllerScreen(model: ControllerViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Status) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val dark = when (state.theme) {
        ThemePreference.Dark -> true
        ThemePreference.Light -> false
        ThemePreference.System -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    LaunchedEffect(state.message?.id) {
        state.message?.let { snackbar.showSnackbar(it.text); model.consumeMessage() }
    }
    MaterialTheme(colorScheme = if (dark) DarkControllerColors else LightControllerColors) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("ZeroTier", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(tab.title), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        if (tab != Tab.Settings) {
                            if (state.refreshing) CircularProgressIndicator(Modifier.padding(14.dp).size(20.dp), strokeWidth = 2.dp)
                            IconButton(onClick = model::refresh, enabled = !state.refreshing) {
                                Icon(Icons.Default.Refresh, stringResource(R.string.refresh))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item, onClick = { tab = item },
                            icon = { Icon(item.icon, null) }, label = { Text(stringResource(item.title)) },
                            alwaysShowLabel = true,
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    Tab.Status -> StatusPanel(state, model, context)
                    Tab.Networks -> NetworksPanel(state, model, context)
                    Tab.Peers -> PeersPanel(state, model)
                    Tab.Lan -> LanPanel(state, model)
                    Tab.Settings -> SettingsPanel(state, model)
                }
            }
        }
    }
}

@Composable
private fun PanelList(content: @Composable ColumnScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = { item { Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content) } },
    )
}

@Composable
private fun PageHeading(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NoticeCard(state: ControllerUiState) {
    if (state.service == ServiceState.Ready) return
    val text = when (state.service) {
        ServiceState.Checking -> stringResource(R.string.service_checking)
        ServiceState.NoToken -> stringResource(R.string.service_no_token_hint)
        else -> stringResource(R.string.module_hint)
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun StatusPanel(state: ControllerUiState, model: ControllerViewModel, context: Context) {
    val status = state.status
    val online = status?.online == true
    PanelList {
        PageHeading(stringResource(R.string.status_tab), stringResource(R.string.local_only))
        NoticeCard(state)
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(50), color = if (online) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(if (online) Icons.Default.CloudDone else Icons.Default.CloudOff, null, modifier = Modifier.padding(15.dp).size(36.dp), tint = if (online) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(3.dp))
                Text(stringResource(if (online) R.string.service_online else if (status != null) R.string.service_offline else R.string.service_unavailable), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (online) stringResource(R.string.service_ready) else if (status != null) stringResource(R.string.offline_detail) else stringResource(R.string.module_hint),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ServiceControls(state, model)
        if (status != null) {
            DetailCard(stringResource(R.string.technical_details)) {
                KeyValueRow(stringResource(R.string.node_address), status.address, trailing = {
                    IconButton(onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ZeroTier address", status.address))
                    }) { Icon(Icons.Default.ContentCopy, stringResource(R.string.copy_address)) }
                })
                KeyValueRow(stringResource(R.string.version), status.version)
                KeyValueRow(stringResource(R.string.primary_port), status.primaryPort.takeIf { it > 0 }?.toString() ?: "—")
                if (status.listeningOn.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(stringResource(R.string.listening_on), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    status.listeningOn.forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun ServiceControls(state: ControllerUiState, model: ControllerViewModel) {
    val online = state.status?.online == true
    DetailCard(stringResource(R.string.service_controls)) {
        Text(stringResource(R.string.service_control_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { model.command("start") }, enabled = !state.commandPending && !online, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.service_start))
            }
            OutlinedButton(onClick = { model.command("restart") }, enabled = !state.commandPending && online, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.RestartAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.service_restart))
            }
        }
        OutlinedButton(onClick = { model.command("stop") }, enabled = !state.commandPending && online, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Icon(Icons.Default.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.service_stop))
        }
    }
}

@Composable
private fun DetailCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value.ifEmpty { "—" }, style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace, overflow = TextOverflow.Ellipsis, maxLines = 2)
        }
        trailing()
    }
}

@Composable
private fun NetworksPanel(state: ControllerUiState, model: ControllerViewModel, context: Context) {
    var id by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var leaving by remember { mutableStateOf<NetworkInfo?>(null) }
    val filtered = state.networks.filter { it.id.contains(query.trim(), true) || it.name.contains(query.trim(), true) }
    leaving?.let { network ->
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text(stringResource(R.string.leave_network, network.id)) },
            text = { Text(stringResource(R.string.leave_network_body)) },
            confirmButton = {
                TextButton(onClick = { leaving = null; model.leave(network.id) }, enabled = !state.commandPending, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(stringResource(R.string.leave_network_action)) }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeading(stringResource(R.string.networks_tab), stringResource(R.string.networks_count, state.networks.size)) }
        item { NoticeCard(state) }
        item {
            DetailCard(stringResource(R.string.join_network)) {
                OutlinedTextField(
                    value = id, onValueChange = { value -> id = value.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.take(16) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.commandPending,
                    label = { Text(stringResource(R.string.network_id)) }, placeholder = { Text(stringResource(R.string.network_hint)) },
                    supportingText = { Text("${id.length}/16") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (id.length == 16) model.join(id) }),
                    trailingIcon = { if (id.isNotEmpty()) IconButton(onClick = { id = "" }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) } },
                )
                Button(onClick = { model.join(id); if (id.length == 16) id = "" }, modifier = Modifier.fillMaxWidth(), enabled = id.length == 16 && !state.commandPending && !state.refreshing && state.service == ServiceState.Ready) {
                    Icon(Icons.Default.Lan, null, Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)); Text(stringResource(R.string.join_network))
                }
            }
        }
        if (state.networks.isNotEmpty()) item {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.filter_networks)) }, leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) } })
        }
        if (state.networksLoaded && state.networks.isEmpty()) item { EmptyPanel(Icons.Default.Lan, stringResource(R.string.no_networks), stringResource(R.string.no_networks_hint)) }
        if (state.networks.isNotEmpty() && filtered.isEmpty()) item { EmptyPanel(Icons.Default.Search, stringResource(R.string.no_matches), "") }
        items(filtered, key = { it.id }) { network -> NetworkRow(network, state.commandPending, context) { leaving = network } }
    }
}

@Composable
private fun NetworkRow(network: NetworkInfo, busy: Boolean, context: Context, onLeave: () -> Unit) {
    val color = when (network.status) {
        "OK" -> MaterialTheme.colorScheme.tertiary
        "ACCESS_DENIED", "REQUESTING_CONFIGURATION", "CONFIGURING" -> MaterialTheme.colorScheme.primary
        "NOT_FOUND", "PORT_ERROR", "AUTHENTICATION_REQUIRED", "CLIENT_TOO_OLD", "CLIENT_TOO_NEW" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when (network.status) {
        "OK" -> R.string.network_ok
        "ACCESS_DENIED" -> R.string.network_access_denied
        "REQUESTING_CONFIGURATION" -> R.string.network_requesting
        "CONFIGURING" -> R.string.network_configuring
        "INITIALIZING" -> R.string.network_initializing
        "NOT_FOUND" -> R.string.network_not_found
        else -> R.string.network_unknown
    }
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Default.Lan, null, Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(network.name.ifBlank { stringResource(R.string.network_id) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(network.id, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ZeroTier network", network.id))
                }) { Icon(Icons.Default.ContentCopy, stringResource(R.string.copy_id)) }
                IconButton(onClick = onLeave, enabled = !busy) { Icon(Icons.Default.DeleteOutline, stringResource(R.string.leave_network_action), tint = MaterialTheme.colorScheme.error) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.12f)) {
                    Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(50), color = color, modifier = Modifier.size(6.dp)) {}
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(label), color = color, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (network.isPrivate) Text("${network.type.lowercase().replaceFirstChar(Char::uppercase)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (network.assignedAddresses.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(stringResource(R.string.node_address), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                network.assignedAddresses.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

@Composable
private fun EmptyPanel(icon: ImageVector, title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 45.dp, horizontal = 15.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) { Icon(icon, null, Modifier.padding(18.dp).size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (description.isNotEmpty()) Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun PeersPanel(state: ControllerUiState, model: ControllerViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var relayOnly by rememberSaveable { mutableStateOf(false) }
    val filtered = state.peers.filter { (!relayOnly || it.tunneled) && (query.isBlank() || it.address.contains(query.trim(), true) || it.role.contains(query.trim(), true)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeading(stringResource(R.string.peers_tab), stringResource(R.string.peers_count, state.peers.size)) }
        item { NoticeCard(state) }
        if (state.peers.isNotEmpty()) item {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.filter_peers)) }, leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) } })
        }
        if (state.peers.isNotEmpty()) item {
            FilterChip(selected = relayOnly, onClick = { relayOnly = !relayOnly }, label = { Text(stringResource(R.string.relay)) }, leadingIcon = { if (relayOnly) Icon(Icons.Default.Stop, null, Modifier.size(16.dp)) else null })
        }
        if (state.peersLoaded && state.peers.isEmpty()) item { EmptyPanel(Icons.Default.Devices, stringResource(R.string.no_peers), stringResource(R.string.no_peers_hint)) }
        if (state.peers.isNotEmpty() && filtered.isEmpty()) item { EmptyPanel(Icons.Default.Search, stringResource(R.string.no_matches), "") }
        items(filtered, key = { it.address }) { peer -> PeerRow(peer) }
    }
}

@Composable
private fun PeerRow(peer: PeerInfo) {
    val now = remember(peer.lastReceive) { Instant.now() }
    val isPlanet = peer.isPlanet
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(12.dp), color = if (isPlanet) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(if (isPlanet) Icons.Default.CloudDone else Icons.Default.Devices, null, Modifier.padding(10.dp).size(21.dp), tint = if (isPlanet) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Spacer(Modifier.width(11.dp))
                Text(peer.address, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(if (isPlanet) stringResource(R.string.planet) else stringResource(R.string.leaf), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(if (peer.tunneled) Icons.Default.Sync else Icons.Default.Wifi, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(5.dp)); Text(stringResource(if (peer.tunneled) R.string.relay else R.string.direct), style = MaterialTheme.typography.bodySmall) }
                Text(peer.latency?.let { "${it} ms" } ?: "—", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                peer.version?.let { Text("v$it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            peer.preferredPath?.let { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            formatActivity(peer.lastReceive, now)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun LanPanel(state: ControllerUiState, model: ControllerViewModel) {
    val status = (state.lan as? LanResult.Available)?.status
    var target by rememberSaveable { mutableStateOf("") }
    var hotspot by rememberSaveable { mutableStateOf("") }
    var targetExpanded by remember { mutableStateOf(false) }
    var hotspotExpanded by remember { mutableStateOf(false) }
    var pendingChange by remember { mutableStateOf<Boolean?>(null) }
    val busy = state.lanPending || state.commandPending || state.refreshing || state.service != ServiceState.Ready
    val targets = status?.targetCandidates.orEmpty()
    val hotspots = status?.candidates.orEmpty()
    val active = status?.effective == true || status?.waiting == true
    val validTarget = target.takeIf { it in targets }.orEmpty()
    val validHotspot = hotspot.takeIf { name -> hotspots.any { it.interfaceName == name } }.orEmpty()
    LaunchedEffect(targets, hotspots, status?.target, status?.hotspot) {
        // Preserve the selected route while active/waiting. Don't silently
        // substitute another interface during a transient link loss.
        if (!active && target !in targets) target = targets.firstOrNull().orEmpty()
        if (!active && hotspots.none { it.interfaceName == hotspot }) {
            hotspot = status?.hotspot?.takeIf { name -> hotspots.any { it.interfaceName == name } }
                ?: hotspots.firstOrNull()?.interfaceName.orEmpty()
        }
    }
    pendingChange?.let { turningOn ->
        val targetName = if (turningOn) validTarget else status?.target.orEmpty()
        val hotspotName = if (turningOn) validHotspot else status?.hotspot.orEmpty()
        AlertDialog(
            onDismissRequest = { pendingChange = null },
            title = { Text(stringResource(if (turningOn) R.string.lan_review_title else R.string.lan_disable_title)) },
            text = { Text(stringResource(if (turningOn) R.string.lan_review_text else R.string.lan_disable_text, targetName, hotspotName)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingChange = null
                    model.setLan(turningOn, targetName, hotspotName)
                }, enabled = !busy) { Text(stringResource(if (turningOn) R.string.lan_enable else R.string.lan_disable)) }
            },
            dismissButton = { TextButton(onClick = { pendingChange = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    PanelList {
        PageHeading(stringResource(R.string.lan_title), stringResource(R.string.lan_subtitle))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                Text(stringResource(R.string.lan_experimental), Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(stringResource(R.string.lan_default_off), Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (status == null) {
            DetailCard(stringResource(R.string.lan_unavailable)) {
                Text(stringResource(R.string.lan_unavailable_hint), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.lan_cleanup_note), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LanStateCard(status)
            DetailCard(stringResource(R.string.lan_route)) {
                LanInterfaceMenu(
                    label = stringResource(R.string.lan_target_label), value = if (active) status.target else validTarget,
                    options = targets, empty = stringResource(R.string.lan_target_empty),
                    expanded = targetExpanded, onExpanded = { targetExpanded = it }, enabled = !busy && !active,
                    onSelect = { target = it },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LanInterfaceMenu(
                    label = stringResource(R.string.lan_hotspot_label), value = if (active) status.hotspot else validHotspot,
                    options = hotspots.map { it.interfaceName }, empty = stringResource(R.string.lan_hotspot_empty),
                    expanded = hotspotExpanded, onExpanded = { hotspotExpanded = it }, enabled = !busy && !active,
                    onSelect = { hotspot = it },
                )
                if (validHotspot.isNotEmpty()) {
                    hotspots.firstOrNull { it.interfaceName == validHotspot }?.let {
                        Text(stringResource(R.string.lan_route_preview, it.interfaceName, it.address, validTarget.ifEmpty { "ZeroTier" }),
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(stringResource(R.string.lan_source_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (status.waiting || status.effective || (status.error && status.requested)) {
                Button(onClick = { pendingChange = false }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                    Icon(Icons.Default.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.lan_disable))
                }
            } else {
                Button(onClick = { pendingChange = true }, enabled = !busy && validTarget.isNotEmpty() &&
                    validHotspot.isNotEmpty() && validTarget != validHotspot, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Science, null, Modifier.size(18.dp)); Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.lan_enable))
                }
            }
            Text(stringResource(R.string.lan_cleanup_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LanStateCard(status: LanStatus) {
    val color = when (status.state) {
        "enabled" -> MaterialTheme.colorScheme.tertiary
        "waiting", "error" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when (status.state) {
        "enabled" -> R.string.lan_enabled
        "waiting" -> R.string.lan_waiting
        "error" -> R.string.lan_error
        else -> R.string.lan_off
    }
    val detail = when (status.reason) {
        "target_unavailable" -> R.string.lan_reason_target_unavailable
        "hotspot_unavailable" -> R.string.lan_reason_hotspot_unavailable
        "hotspot_no_ipv4" -> R.string.lan_reason_hotspot_no_ipv4
        "forwarding_off" -> R.string.lan_reason_forwarding_off
        "cleanup_failed" -> R.string.lan_reason_cleanup_failed
        "rule_apply_failed" -> R.string.lan_reason_rule_apply_failed
        "invalid_config" -> R.string.lan_reason_invalid_config
        "invalid_target" -> R.string.lan_reason_invalid_target
        "invalid_hotspot" -> R.string.lan_reason_invalid_hotspot
        else -> null
    }
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(50), color = color, modifier = Modifier.size(7.dp)) {}
                        Spacer(Modifier.width(7.dp))
                        Text(stringResource(label), color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            detail?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (status.effective || status.waiting) {
                Text(if (status.waiting) "${status.hotspot} ↔ ${status.target}"
                    else "${status.hotspot} (${status.cidr}) ↔ ${status.target}", fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LanInterfaceMenu(label: String, value: String, options: List<String>, empty: String,
                             expanded: Boolean, onExpanded: (Boolean) -> Unit, enabled: Boolean, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { onExpanded(!expanded) }, enabled = enabled && options.size > 1, modifier = Modifier.fillMaxWidth()) {
                Text(value.ifEmpty { stringResource(R.string.lan_off) }, fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(19.dp))
            }
            DropdownMenu(expanded = expanded && options.size > 1, onDismissRequest = { onExpanded(false) }) {
                options.forEach { item ->
                    DropdownMenuItem(text = { Text(item, fontFamily = FontFamily.Monospace) }, onClick = {
                        onSelect(item); onExpanded(false)
                    })
                }
            }
        }
        if (options.isEmpty()) Text(empty, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsPanel(state: ControllerUiState, model: ControllerViewModel) {
    PanelList {
        PageHeading(stringResource(R.string.settings_tab), stringResource(R.string.app_name))
        DetailCard(stringResource(R.string.appearance)) {
            val options = listOf(ThemePreference.System to R.string.system_theme, ThemePreference.Light to R.string.light_theme, ThemePreference.Dark to R.string.dark_theme)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, (value, label) ->
                    SegmentedButton(selected = state.theme == value, onClick = { model.selectTheme(value) }, shape = SegmentedButtonDefaults.itemShape(index, options.size), label = { Text(stringResource(label)) }, icon = {})
                }
            }
        }
        DetailCard(stringResource(R.string.about)) {
            Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.insecure_api), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            KeyValueRow(stringResource(R.string.version), state.status?.version ?: "1.16.2")
            state.status?.let { s -> KeyValueRow(stringResource(R.string.node_address), s.address) }
        }
    }
}
