package com.framecraft.core.ai

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import androidx.datastore.tink.AeadSerializer
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

@Serializable
data class ProviderCredential(
    val apiKey: String = "",
    val modelId: String = "",
    val customBaseUrl: String = "",
    val freeTierPrivacyAccepted: Boolean = false,
)

@Serializable
data class CredentialStoreState(
    val activeProviderId: String = "gemini_ai_studio",
    val maxScanEdgePx: Int = 1024,
    val jpegQuality: Int = 80,
    val dailyScanLimit: Int = 100, // 0 = unlimited
    val notifyFrameAi: Boolean = false,
    val credentials: Map<String, ProviderCredential> = emptyMap(),
    val scansToday: Int = 0,
    val lastScanEpochDay: Long = 0L,
    val totalEstimatedSpendUsd: Double = 0.0,
)

private object PlainCredentialJsonSerializer : Serializer<CredentialStoreState> {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    override val defaultValue: CredentialStoreState = CredentialStoreState()

    override suspend fun readFrom(input: InputStream): CredentialStoreState = try {
        val text = input.readBytes().decodeToString()
        if (text.isBlank()) defaultValue else json.decodeFromString(CredentialStoreState.serializer(), text)
    } catch (e: Exception) {
        throw CorruptionException("Cannot read encrypted credential store", e)
    }

    override suspend fun writeTo(t: CredentialStoreState, output: OutputStream) {
        output.write(json.encodeToString(CredentialStoreState.serializer(), t).encodeToByteArray())
    }
}

private const val DATASTORE_FILE = "framecraft_vault.pb"
private const val KEYSET_NAME = "framecraft_aead_keyset"
private const val PREF_FILE_NAME = "framecraft_tink_keyset_prefs"
private const val MASTER_KEY_URI = "android-keystore://framecraft_master_key"
private val ASSOCIATED_DATA = "framecraft-byok-v1".encodeToByteArray()

private object VaultAeadHolder {
    @Volatile
    private var cachedAppContext: Context? = null

    @Volatile
    private var cachedSerializer: AeadSerializer<CredentialStoreState>? = null

    fun init(context: Context) {
        if (cachedAppContext == null) {
            synchronized(this) {
                if (cachedAppContext == null) {
                    cachedAppContext = context.applicationContext
                }
            }
        }
    }

    fun serializer(): AeadSerializer<CredentialStoreState> {
        cachedSerializer?.let { return it }
        return synchronized(this) {
            cachedSerializer ?: run {
                val appCtx = requireNotNull(cachedAppContext) {
                    "CredentialVault must be initialized before accessing vaultStore"
                }
                AeadConfig.register()
                val aead: Aead = AndroidKeysetManager.Builder()
                    .withSharedPref(appCtx, KEYSET_NAME, PREF_FILE_NAME)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                    .withMasterKeyUri(MASTER_KEY_URI)
                    .build()
                    .keysetHandle
                    .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
                AeadSerializer(
                    aead = aead,
                    wrappedSerializer = PlainCredentialJsonSerializer,
                    associatedData = ASSOCIATED_DATA,
                ).also { cachedSerializer = it }
            }
        }
    }
}

private object LazyEncryptedCredentialSerializer : Serializer<CredentialStoreState> {
    override val defaultValue: CredentialStoreState = CredentialStoreState()

    override suspend fun readFrom(input: InputStream): CredentialStoreState =
        VaultAeadHolder.serializer().readFrom(input)

    override suspend fun writeTo(t: CredentialStoreState, output: OutputStream) {
        VaultAeadHolder.serializer().writeTo(t, output)
    }
}

private val Context.vaultStore: DataStore<CredentialStoreState> by dataStore(
    fileName = DATASTORE_FILE,
    serializer = LazyEncryptedCredentialSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { CredentialStoreState() },
)

/**
 * Encrypted credential vault using Jetpack DataStore 1.3.0 + datastore-tink AeadSerializer
 * + Google Tink 1.24.0 backed by AndroidKeysetManager & Android Keystore.
 * (Replaces deprecated EncryptedSharedPreferences.)
 */
class CredentialVault(private val context: Context) {
    private val appContext: Context = context.applicationContext

    init {
        VaultAeadHolder.init(appContext)
    }

    val state: Flow<CredentialStoreState> get() = appContext.vaultStore.data

    suspend fun currentState(): CredentialStoreState = state.first()

    suspend fun activeProviderId(): String = state.map { it.activeProviderId }.first()

    suspend fun setActiveProvider(providerId: String) {
        appContext.vaultStore.updateData { it.copy(activeProviderId = providerId) }
    }

    suspend fun saveCredential(
        providerId: String,
        apiKey: String,
        modelId: String,
        customBaseUrl: String = "",
        privacyAccepted: Boolean = false,
    ) {
        appContext.vaultStore.updateData { curr ->
            val updated = curr.credentials.toMutableMap()
            updated[providerId] = ProviderCredential(
                apiKey = apiKey.trim(),
                modelId = modelId.trim(),
                customBaseUrl = customBaseUrl.trim(),
                freeTierPrivacyAccepted = privacyAccepted,
            )
            curr.copy(credentials = updated)
        }
    }

    suspend fun setFrameAiInterest(enabled: Boolean) {
        appContext.vaultStore.updateData { it.copy(notifyFrameAi = enabled) }
    }

    suspend fun recordScanUsage(estimatedCostUsd: Double?, epochDay: Long) {
        appContext.vaultStore.updateData { curr ->
            val scans = if (curr.lastScanEpochDay == epochDay) curr.scansToday + 1 else 1
            curr.copy(
                scansToday = scans,
                lastScanEpochDay = epochDay,
                totalEstimatedSpendUsd = curr.totalEstimatedSpendUsd + (estimatedCostUsd ?: 0.0),
            )
        }
    }

    suspend fun updateScanSettings(maxEdgePx: Int, jpegQuality: Int, dailyCap: Int) {
        appContext.vaultStore.updateData {
            it.copy(
                maxScanEdgePx = maxEdgePx.coerceIn(512, 1568),
                jpegQuality = jpegQuality.coerceIn(55, 92),
                dailyScanLimit = if (dailyCap <= 0) 0 else dailyCap.coerceIn(1, 5000),
            )
        }
    }

    suspend fun wipeAllKeys() {
        appContext.vaultStore.updateData { CredentialStoreState() }
    }
}
