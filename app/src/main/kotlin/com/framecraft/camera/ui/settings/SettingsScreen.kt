package com.framecraft.camera.ui.settings

import android.app.Activity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.DpOffset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framecraft.camera.ui.theme.DangerCoral
import com.framecraft.camera.ui.theme.DarkChrome
import com.framecraft.camera.ui.theme.ElevatedCard
import com.framecraft.camera.ui.theme.ExoticAuraBrush
import com.framecraft.camera.ui.theme.ExoticBadgeBrush
import com.framecraft.camera.ui.theme.ExoticOrchid
import com.framecraft.camera.ui.theme.ExoticSky
import com.framecraft.camera.ui.theme.ExoticSkyContainer
import com.framecraft.camera.ui.theme.GlassBorder
import com.framecraft.camera.ui.theme.GlassPill
import com.framecraft.camera.ui.theme.LockEmerald
import com.framecraft.camera.ui.theme.ObsidianBlack
import com.framecraft.camera.ui.theme.TextPrimary
import com.framecraft.camera.ui.theme.TextSecondary
import com.framecraft.core.ai.CredentialStoreState
import com.framecraft.core.ai.CredentialVault
import com.framecraft.core.ai.ProviderCatalog
import com.framecraft.core.ai.ProviderDescriptor
import com.framecraft.core.ai.ProviderException
import com.framecraft.core.ai.ProviderFactory
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    vault: CredentialVault,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rawState by vault.state.collectAsState(initial = null)
    val state = rawState ?: CredentialStoreState()

    // Block screenshots, screen recording, and Recents thumbnails while viewing/entering API keys
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    var expandedProviderId by remember { mutableStateOf("") }
    var initializedExpanded by remember { mutableStateOf(false) }
    var showWipeConfirmDialog by remember { mutableStateOf(false) }
    var wipeGeneration by remember { mutableIntStateOf(0) }

    LaunchedEffect(rawState) {
        val loaded = rawState
        if (loaded != null && !initializedExpanded) {
            expandedProviderId = loaded.activeProviderId
            initializedExpanded = true
        }
    }

    if (showWipeConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showWipeConfirmDialog = false },
            containerColor = ElevatedCard,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Wipe all API keys?") },
            text = {
                Text(
                    "This permanently deletes all saved BYOK credentials from your encrypted local vault. This cannot be undone.",
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWipeConfirmDialog = false
                        scope.launch {
                            vault.wipeAllKeys()
                            wipeGeneration++
                            Toast.makeText(context, "All stored API keys wiped", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text("Wipe Keys", color = DangerCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirmDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .systemBarsPadding()
            .displayCutoutPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 760.dp)
                .fillMaxWidth(),
        ) {
            // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Column {
                Text("AI Providers", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                Text("Encrypted locally via Tink + Android Keystore", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── Special Feature Card: FrameAI Cloud (Coming Soon) ───────────
            item {
                FrameAiComingSoonCard()
            }

            // ── Privacy, Cost & Daily Scan Limit ────────────────────────────
            item {
                val limitLabel = if (state.dailyScanLimit <= 0) "∞" else state.dailyScanLimit.toString()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ElevatedCard)
                        .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = LockEmerald, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Zero EXIF/GPS upload · Direct HTTPS", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Scans today: ${state.scansToday} / $limitLabel · Est. spend: \$${"%.4f".format(state.totalEstimatedSpendUsd)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                        IconButton(onClick = { showWipeConfirmDialog = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Wipe Keys", tint = DangerCoral)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = GlassBorder)
                    Spacer(Modifier.height(10.dp))

                    Text(
                        "Daily AI Scan Limit",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    val limitOptions = listOf(10 to "10", 25 to "25", 50 to "50", 100 to "100", 0 to "Unlimited")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        limitOptions.forEach { (limitValue, label) ->
                            val selected = if (limitValue == 0) state.dailyScanLimit <= 0 else state.dailyScanLimit == limitValue
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ExoticSkyContainer else GlassPill)
                                    .border(
                                        1.dp,
                                        if (selected) ExoticSky else GlassBorder,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        scope.launch {
                                            vault.updateScanSettings(
                                                maxEdgePx = state.maxScanEdgePx,
                                                jpegQuality = state.jpegQuality,
                                                dailyCap = limitValue,
                                            )
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) ExoticSky else TextSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "BRING YOUR OWN KEY (FREE & PAID)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }

            // ── All BYOK Providers ──────────────────────────────────────────
            items(ProviderCatalog.all.filter { !it.isComingSoon }, key = { it.id }) { provider ->
                val isSelected = state.activeProviderId == provider.id
                val cred = state.credentials[provider.id]
                ProviderCard(
                    descriptor = provider,
                    isActive = isSelected,
                    isExpanded = expandedProviderId == provider.id,
                    savedKey = cred?.apiKey.orEmpty(),
                    savedModel = cred?.modelId?.ifBlank { provider.defaultModelId } ?: provider.defaultModelId,
                    savedBaseUrl = cred?.customBaseUrl?.ifBlank { provider.defaultBaseUrl } ?: provider.defaultBaseUrl,
                    wipeGeneration = wipeGeneration,
                    onSelectAndToggle = {
                        initializedExpanded = true
                        expandedProviderId = if (expandedProviderId == provider.id) "" else provider.id
                        scope.launch { vault.setActiveProvider(provider.id) }
                    },
                    onSave = { key, model, base ->
                        scope.launch {
                            vault.saveCredential(provider.id, key, model, base, privacyAccepted = true)
                            vault.setActiveProvider(provider.id)
                            Toast.makeText(context, "${provider.displayName} saved", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onTest = { key, model, base ->
                        val testProv = ProviderFactory.create(
                            provider,
                            com.framecraft.core.ai.ProviderCredential(key, model, base),
                        )
                        testProv.testConnection()
                    },
                    onFetchModels = { key, model, base ->
                        val testProv = ProviderFactory.create(
                            provider,
                            com.framecraft.core.ai.ProviderCredential(key, model, base),
                        )
                        testProv.fetchModels()
                    },
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
        }
    }
}

@Composable
private fun FrameAiComingSoonCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ExoticAuraBrush)
            .padding(1.5.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(19.dp))
                .background(DarkChrome)
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ExoticOrchid, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("FrameAI Cloud", style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ExoticBadgeBrush)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        "COMING SOON",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "No API key needed. Our own composition-trained vision model tuned specifically for photography — zero image retention, instant cloud framing.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun ProviderCard(
    descriptor: ProviderDescriptor,
    isActive: Boolean,
    isExpanded: Boolean,
    savedKey: String,
    savedModel: String,
    savedBaseUrl: String,
    wipeGeneration: Int,
    onSelectAndToggle: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onTest: suspend (String, String, String) -> Result<String>,
    onFetchModels: suspend (String, String, String) -> Result<List<String>>,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var apiKey by remember(descriptor.id, wipeGeneration) { mutableStateOf(savedKey) }
    var modelId by remember(descriptor.id, wipeGeneration) { mutableStateOf(savedModel) }
    var baseUrl by remember(descriptor.id, wipeGeneration) { mutableStateOf(savedBaseUrl) }
    var isDirty by remember(descriptor.id, wipeGeneration) { mutableStateOf(false) }
    var revealKey by remember { mutableStateOf(false) }
    var fetchedModels by remember(descriptor.id, wipeGeneration) { mutableStateOf<List<String>>(emptyList()) }
    var showModelMenu by remember { mutableStateOf(false) }
    var isFetchingModels by remember { mutableStateOf(false) }
    var isTestingKey by remember { mutableStateOf(false) }
    var statusTitle by remember(descriptor.id, wipeGeneration) { mutableStateOf<String?>(null) }
    var statusMessage by remember(descriptor.id, wipeGeneration) { mutableStateOf<String?>(null) }
    var statusIsError by remember(descriptor.id, wipeGeneration) { mutableStateOf(false) }

    LaunchedEffect(savedKey, savedModel, savedBaseUrl) {
        if (!isDirty) {
            apiKey = savedKey
            modelId = savedModel
            baseUrl = savedBaseUrl
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) ElevatedCard else DarkChrome)
            .border(1.dp, if (isActive) ExoticSky else GlassBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectAndToggle() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        descriptor.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    descriptor.badgeText?.let { badge ->
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ExoticSkyContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                badge,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ExoticSky,
                                letterSpacing = 0.5.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(descriptor.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text(descriptor.pricingHint, style = MaterialTheme.typography.labelSmall, color = if (isActive) ExoticOrchid else TextSecondary.copy(alpha = 0.7f))
            }
            if (isActive) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = ExoticSky, modifier = Modifier.size(22.dp))
            }
        }

        if (isExpanded) {
            Spacer(Modifier.height(12.dp))
            descriptor.warningNote?.let { warn ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26FF9F1C))
                        .padding(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFFFFB020), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(warn, style = MaterialTheme.typography.bodySmall, color = TextPrimary.copy(alpha = 0.88f))
                }
                Spacer(Modifier.height(10.dp))
            }

            if (descriptor.requiresApiKey || descriptor.id == "custom_openai") {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        isDirty = true
                    },
                    label = { Text(if (descriptor.requiresApiKey) "API Key" else "API Key (optional)") },
                    singleLine = true,
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealKey = !revealKey }) {
                            Icon(if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Toggle key visibility", tint = TextSecondary)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ExoticSky,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = modelId,
                    onValueChange = {
                        modelId = it
                        isDirty = true
                    },
                    label = { Text(if (fetchedModels.isNotEmpty()) "Model (${fetchedModels.size} fetched)" else "Model ID (fetch or type)") },
                    singleLine = true,
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (fetchedModels.isNotEmpty()) {
                                IconButton(
                                    onClick = { showModelMenu = true },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Choose fetched model",
                                        tint = ExoticSky,
                                    )
                                }
                            }
                            IconButton(
                                enabled = !isFetchingModels,
                                onClick = {
                                    scope.launch {
                                        isFetchingModels = true
                                        statusTitle = null
                                        statusMessage = null
                                        val res = onFetchModels(apiKey, modelId, baseUrl)
                                        isFetchingModels = false
                                        res.onSuccess { list ->
                                            fetchedModels = list
                                            showModelMenu = true
                                            statusIsError = false
                                            statusTitle = "Loaded ${list.size} models"
                                            statusMessage = "Tap any model from the list to select it."
                                        }.onFailure { err ->
                                            statusIsError = true
                                            if (err is ProviderException) {
                                                statusTitle = err.error.title
                                                statusMessage = err.error.message
                                            } else {
                                                statusTitle = "Could not load models"
                                                statusMessage = err.message ?: "Check your connection and API key."
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                if (isFetchingModels) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ExoticSky,
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Fetch models from provider",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ExoticSky,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = showModelMenu && fetchedModels.isNotEmpty(),
                    onDismissRequest = { showModelMenu = false },
                    offset = DpOffset(0.dp, 4.dp),
                    containerColor = DarkChrome,
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .height(260.dp),
                ) {
                    fetchedModels.forEach { m ->
                        val isCurrent = m == modelId
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = m,
                                    color = if (isCurrent) ExoticSky else TextPrimary,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            onClick = {
                                modelId = m
                                isDirty = true
                                showModelMenu = false
                            },
                        )
                    }
                }
            }

            if (descriptor.supportsCustomBaseUrl) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        isDirty = true
                    },
                    label = { Text("Base URL") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ExoticSky,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (statusTitle != null || statusMessage != null) {
                Spacer(Modifier.height(8.dp))
                val tint = if (statusIsError) DangerCoral else LockEmerald
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f))
                        .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    statusTitle?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelMedium,
                            color = tint,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    statusMessage?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary.copy(alpha = 0.9f),
                        )
                    }
                }
            }

            descriptor.signupUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }?.let { url ->
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            runCatching { uriHandler.openUri(url) }
                                .onFailure {
                                    Toast.makeText(context, "Could not open link", Toast.LENGTH_SHORT).show()
                                }
                        }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Get API key",
                        style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.Underline),
                        color = ExoticSky,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open API key page",
                        tint = ExoticSky.copy(alpha = 0.85f),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    enabled = !isTestingKey,
                    onClick = {
                        scope.launch {
                            isTestingKey = true
                            statusTitle = null
                            statusMessage = null
                            val res = onTest(apiKey, modelId, baseUrl)
                            isTestingKey = false
                            res.onSuccess { msg ->
                                statusIsError = false
                                statusTitle = "Connected"
                                statusMessage = msg
                            }.onFailure { err ->
                                statusIsError = true
                                if (err is ProviderException) {
                                    statusTitle = err.error.title
                                    statusMessage = err.error.message
                                } else {
                                    statusTitle = "Connection failed"
                                    statusMessage = err.message ?: "Unable to connect to ${descriptor.displayName}."
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    if (isTestingKey) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ExoticSky)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("Test Key", color = ExoticSky)
                }
                Button(
                    onClick = {
                        isDirty = false
                        statusTitle = null
                        statusMessage = null
                        onSave(apiKey, modelId, baseUrl)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExoticSky, contentColor = ObsidianBlack),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save & Use", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
