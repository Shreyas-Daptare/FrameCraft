package com.framecraft.camera.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.framecraft.camera.AppPreferences
import com.framecraft.camera.BuildConfig
import com.framecraft.camera.ui.theme.DangerCoral
import com.framecraft.camera.ui.theme.ElevatedCard
import com.framecraft.camera.ui.theme.ExoticAuraBrush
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
import com.framecraft.core.editor.FrameStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.HttpsURLConnection

private sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val version: String) : UpdateCheckState
    data class UpdateAvailable(val latestTag: String, val releaseUrl: String) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

/** Compares dotted numeric version strings (e.g. "v0.1.1" vs "0.1.0"); returns > 0 when [latest] is newer. */
internal fun compareVersions(current: String, latest: String): Int {
    val curParts = current.trim().removePrefix("v").removePrefix("V").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val latParts = latest.trim().removePrefix("v").removePrefix("V").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val maxLen = maxOf(curParts.size, latParts.size)
    for (i in 0 until maxLen) {
        val a = curParts.getOrElse(i) { 0 }
        val b = latParts.getOrElse(i) { 0 }
        if (b != a) return b - a
    }
    return 0
}

private suspend fun checkLatestGitHubRelease(currentVersion: String): UpdateCheckState = withContext(Dispatchers.IO) {
    var conn: HttpsURLConnection? = null
    try {
        val url = URL(AppPreferences.LATEST_RELEASE_API_URL)
        conn = (url.openConnection() as HttpsURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "FrameCraft/$currentVersion")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            return@withContext UpdateCheckState.Error("Couldn't check releases right now (HTTP $code).")
        }
        val raw = conn.inputStream.bufferedReader().use { it.readText() }
        val obj = JSONObject(raw)
        val tag = obj.optString("tag_name").trim()
        val htmlUrl = obj.optString("html_url").trim()
            .takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: AppPreferences.RELEASES_URL
        if (tag.isBlank()) {
            return@withContext UpdateCheckState.Error("No release tag found yet.")
        }
        if (compareVersions(currentVersion, tag) > 0) {
            UpdateCheckState.UpdateAvailable(tag, htmlUrl)
        } else {
            UpdateCheckState.UpToDate(currentVersion)
        }
    } catch (_: UnknownHostException) {
        UpdateCheckState.Error("No internet connection. Turn on Wi-Fi or mobile data to check for updates.")
    } catch (_: Throwable) {
        UpdateCheckState.Error("Couldn't reach GitHub right now. Try again shortly.")
    } finally {
        conn?.disconnect()
    }
}

@Composable
fun AppSettingsScreen(
    vault: CredentialVault,
    onBack: () -> Unit,
    onOpenAiProviders: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val prefs = remember { AppPreferences.prefs(context) }
    val rawVaultState by vault.state.collectAsState(initial = null)
    val vaultState = rawVaultState ?: CredentialStoreState()

    var showGrid by remember { mutableStateOf(prefs.getBoolean(AppPreferences.KEY_SHOW_GRID, true)) }
    var shutterSound by remember { mutableStateOf(prefs.getBoolean(AppPreferences.KEY_SHUTTER_SOUND, true)) }
    var hapticsEnabled by remember { mutableStateOf(prefs.getBoolean(AppPreferences.KEY_HAPTICS_ENABLED, true)) }
    var rawEnabled by remember { mutableStateOf(prefs.getBoolean(AppPreferences.KEY_RAW_ENABLED, false)) }
    var defaultTimer by remember { mutableIntStateOf(prefs.getInt(AppPreferences.KEY_DEFAULT_TIMER, 0)) }
    var defaultFrameStyle by remember {
        mutableStateOf(
            prefs.getString(AppPreferences.KEY_LAST_FRAME_STYLE, FrameStyle.PLAIN.name) ?: FrameStyle.PLAIN.name,
        )
    }
    var updateState by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }

    val openHttps: (String) -> Unit = { url ->
        if (url.startsWith("https://", ignoreCase = true)) {
            runCatching { uriHandler.openUri(url) }
                .onFailure { Toast.makeText(context, "Could not open link", Toast.LENGTH_SHORT).show() }
        }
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
                    Text("Settings", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Text("Camera, darkroom, privacy & about", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ── Camera ──────────────────────────────────────────────────
                item {
                    SectionLabel("CAMERA")
                    SettingsCard {
                        SettingsSwitchRow(
                            title = "Rule-of-Thirds Grid",
                            subtitle = "Show 3×3 alignment grid on viewfinder",
                            checked = showGrid,
                            onCheckedChange = {
                                showGrid = it
                                prefs.edit().putBoolean(AppPreferences.KEY_SHOW_GRID, it).apply()
                            },
                        )
                        HorizontalDivider(color = GlassBorder)
                        SettingsSwitchRow(
                            title = "Shutter Sound",
                            subtitle = "Play camera shutter audio on capture",
                            checked = shutterSound,
                            onCheckedChange = {
                                shutterSound = it
                                prefs.edit().putBoolean(AppPreferences.KEY_SHUTTER_SOUND, it).apply()
                            },
                        )
                        HorizontalDivider(color = GlassBorder)
                        SettingsSwitchRow(
                            title = "Haptic Feedback",
                            subtitle = "Subtle ticks on lock-on and dial detents",
                            checked = hapticsEnabled,
                            onCheckedChange = {
                                hapticsEnabled = it
                                prefs.edit().putBoolean(AppPreferences.KEY_HAPTICS_ENABLED, it).apply()
                            },
                        )
                        HorizontalDivider(color = GlassBorder)
                        SettingsSwitchRow(
                            title = "Default RAW+JPEG (DNG)",
                            subtitle = "Auto-enabled on lenses that support RAW capture",
                            checked = rawEnabled,
                            onCheckedChange = {
                                rawEnabled = it
                                prefs.edit().putBoolean(AppPreferences.KEY_RAW_ENABLED, it).apply()
                            },
                        )
                        HorizontalDivider(color = GlassBorder)
                        SettingsChipRow(
                            title = "Default Self-Timer",
                            options = listOf(0 to "Off", 3 to "3s", 10 to "10s"),
                            selected = defaultTimer,
                            onSelect = { sec ->
                                defaultTimer = sec
                                prefs.edit().putInt(AppPreferences.KEY_DEFAULT_TIMER, sec).apply()
                            },
                        )
                    }
                }

                // ── AI Framing & Privacy ────────────────────────────────────
                item {
                    SectionLabel("AI FRAMING & PRIVACY")
                    SettingsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAiProviders() }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ExoticOrchid, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Manage AI Providers & Keys", style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Medium)
                                    Text("Gemini, OpenRouter, NVIDIA, OpenCode Go, OpenAI, Claude…", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextSecondary)
                        }
                        HorizontalDivider(color = GlassBorder)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = LockEmerald, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Frames are resized & re-encoded as fresh JPEG (zero EXIF/GPS upload).",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                        HorizontalDivider(color = GlassBorder)
                        SettingsChipRow(
                            title = "Max Scan Resolution",
                            options = listOf(768 to "768 px", 1024 to "1024 px", 1280 to "1280 px"),
                            selected = vaultState.maxScanEdgePx,
                            onSelect = { edge ->
                                scope.launch {
                                    vault.updateScanSettings(edge, vaultState.jpegQuality, vaultState.dailyScanLimit)
                                }
                            },
                        )
                        HorizontalDivider(color = GlassBorder)
                        SettingsChipRow(
                            title = "Scan JPEG Quality",
                            options = listOf(70 to "70%", 80 to "80%", 90 to "90%"),
                            selected = vaultState.jpegQuality,
                            onSelect = { q ->
                                scope.launch {
                                    vault.updateScanSettings(vaultState.maxScanEdgePx, q, vaultState.dailyScanLimit)
                                }
                            },
                        )
                        HorizontalDivider(color = GlassBorder)
                        SettingsChipRow(
                            title = "Daily AI Scan Limit",
                            options = listOf(10 to "10", 25 to "25", 50 to "50", 100 to "100", 0 to "Unlimited"),
                            selected = if (vaultState.dailyScanLimit <= 0) 0 else vaultState.dailyScanLimit,
                            onSelect = { cap ->
                                scope.launch {
                                    vault.updateScanSettings(vaultState.maxScanEdgePx, vaultState.jpegQuality, cap)
                                }
                            },
                        )
                    }
                }

                // ── Darkroom & Storage ──────────────────────────────────────
                item {
                    SectionLabel("DARKROOM & STORAGE")
                    SettingsCard {
                        SettingsChipRow(
                            title = "Default Frame Style",
                            options = FrameStyle.entries.map { it.name to it.label },
                            selected = defaultFrameStyle,
                            onSelect = { styleName ->
                                defaultFrameStyle = styleName
                                prefs.edit().putString(AppPreferences.KEY_LAST_FRAME_STYLE, styleName).apply()
                            },
                        )
                        HorizontalDivider(color = GlassBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Export Folder", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("Pictures/FrameCraft (MediaStore Gallery)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Text("JPEG / DNG", style = MaterialTheme.typography.labelSmall, color = ExoticSky)
                        }
                    }
                }

                // ── About FrameCraft ────────────────────────────────────────
                item {
                    SectionLabel("ABOUT")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(ExoticAuraBrush)
                            .padding(1.2.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(17.dp))
                                .background(ElevatedCard)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Info, contentDescription = null, tint = ExoticSky, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            "FrameCraft",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            "Version v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) · Apache-2.0",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                        )
                                    }
                                }
                            }

                            Text(
                                "FrameCraft by Shreyas Daptare",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ExoticOrchid,
                                fontWeight = FontWeight.SemiBold,
                            )

                            // Check for Updates button & inline result
                            when (val st = updateState) {
                                UpdateCheckState.Idle -> {
                                    OutlinedButton(
                                        onClick = {
                                            updateState = UpdateCheckState.Checking
                                            scope.launch {
                                                updateState = checkLatestGitHubRelease(BuildConfig.VERSION_NAME)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = ExoticSky, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Check for Updates", color = ExoticSky)
                                    }
                                }
                                UpdateCheckState.Checking -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ExoticSky)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Checking GitHub Releases…", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                                is UpdateCheckState.UpToDate -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(LockEmerald.copy(alpha = 0.14f))
                                            .border(1.dp, LockEmerald.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = LockEmerald, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("You're up to date (v${st.version})", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                        }
                                        IconButton(
                                            onClick = {
                                                updateState = UpdateCheckState.Checking
                                                scope.launch {
                                                    updateState = checkLatestGitHubRelease(BuildConfig.VERSION_NAME)
                                                }
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Re-check", tint = LockEmerald, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                is UpdateCheckState.UpdateAvailable -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ExoticSkyContainer)
                                            .border(1.dp, ExoticSky.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            "New version available: ${st.latestTag}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ExoticSky,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Button(
                                            onClick = { openHttps(st.releaseUrl) },
                                            colors = ButtonDefaults.buttonColors(containerColor = ExoticSky, contentColor = ObsidianBlack),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Download Update", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                is UpdateCheckState.Error -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(DangerCoral.copy(alpha = 0.14f))
                                            .border(1.dp, DangerCoral.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(st.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                updateState = UpdateCheckState.Checking
                                                scope.launch {
                                                    updateState = checkLatestGitHubRelease(BuildConfig.VERSION_NAME)
                                                }
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = DangerCoral, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = GlassBorder)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AboutLink("GitHub Repo") { openHttps(AppPreferences.REPO_URL) }
                                AboutLink("Releases") { openHttps(AppPreferences.RELEASES_URL) }
                                AboutLink("Privacy") { openHttps(AppPreferences.PRIVACY_URL) }
                                AboutLink("License") { openHttps(AppPreferences.LICENSE_URL) }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp, top = 2.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ElevatedCard)
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = ExoticSky,
                checkedThumbColor = ObsidianBlack,
            ),
        )
    }
}

@Composable
private fun <T> SettingsChipRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, label) ->
                val active = value == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) ExoticSkyContainer else GlassPill)
                        .border(1.dp, if (active) ExoticSky else GlassBorder, RoundedCornerShape(10.dp))
                        .clickable { onSelect(value) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) ExoticSky else TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutLink(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 3.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.Underline),
            color = ExoticSky,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(3.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = ExoticSky.copy(alpha = 0.85f),
            modifier = Modifier.size(11.dp),
        )
    }
}
