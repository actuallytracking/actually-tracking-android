package com.actuallytracking.sdk

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

private const val DEFAULT_API_URL = "https://api.actuallytracking.com"
private const val LOG_TAG = "ActuallyTracking"
private const val PATH_PROPERTY = "__path"
private const val SCREEN_VIEW_EVENT = "screen_view"
private val IDENTITY_TRAITS = setOf("firstName", "lastName", "email", "avatar")

class ActuallyTracking(private val context: Context, private val options: Options) {
    private val api: Api
    @Volatile
    private var profileId: String? = null
    /** The last screen, attached to later events so they show where they happened. */
    @Volatile
    private var lastPath: String? = null
    private val globalProperties = ConcurrentHashMap<String, Any>()
    private val systemInformation = SystemInformation.getInstance(context)
    private val queue = ConcurrentLinkedQueue<Payload>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    data class Options(
        val clientId: String,
        var clientSecret: String? = null,
        var apiUrl: String? = null,
        var waitForProfile: Boolean? = null,
        var filter: ((Payload) -> Boolean)? = null,
        var disabled: Boolean? = null,
        var automaticTracking: Boolean? = null,
        var verbose: Boolean = false
    )

    companion object {
        const val SDK_VERSION = "1.0.0"

        fun create(context: Context, options: Options): ActuallyTracking =
            ActuallyTracking(context, options)
    }

    init {
        val defaultHeaders = mutableMapOf(
            "actuallytracking-client-id" to options.clientId,
            "actuallytracking-sdk-name" to "kotlin",
            "actuallytracking-sdk-version" to SDK_VERSION,
            "user-agent" to userAgent()
        )
        options.clientSecret?.let { defaultHeaders["actuallytracking-client-secret"] = it }

        api = Api(
            Api.Config(
                baseUrl = options.apiUrl ?: DEFAULT_API_URL,
                defaultHeaders = defaultHeaders,
                verbose = options.verbose
            )
        )

        if (options.automaticTracking == true) {
            (context.applicationContext as Application).registerActivityLifecycleCallbacks(
                ActivityLifecycleTracker(this)
            )
        }
    }

    private fun userAgent(): String =
        try {
            WebView(context).settings.userAgentString ?: System.getProperty("http.agent").orEmpty()
        } catch (_: Exception) {
            System.getProperty("http.agent").orEmpty()
        }

    fun ready() {
        options.waitForProfile = false
        flush()
    }

    private fun send(payload: Payload) {
        if (options.disabled == true) return
        if (options.filter?.invoke(payload) == false) return
        if (options.waitForProfile == true && profileId == null && payload !is IdentifyPayload) {
            queue.add(payload)
            return
        }

        scope.launch {
            val body = withDeviceProperties(withProfileId(payload)).toJson()
            when (val result = api.fetch("/track", body)) {
                is Result.Success -> Unit
                is Result.Failure -> logError("Error sending payload: ${result.error.message}")
            }
        }
    }

    private fun withDeviceProperties(payload: Payload): Payload =
        when (payload) {
            is TrackPayload -> payload.copy(
                properties = deviceProperties() + (payload.properties ?: emptyMap())
            )
            else -> payload
        }

    private fun withProfileId(payload: Payload): Payload =
        when (payload) {
            is TrackPayload -> payload.copy(profileId = payload.profileId ?: profileId)
            else -> payload
        }

    fun setGlobalProperties(properties: Properties) {
        globalProperties.putAll(properties)
    }

    fun track(name: String, properties: Properties? = null) {
        val merged = HashMap<String, Any>(globalProperties)
        lastPath?.let { merged[PATH_PROPERTY] = it }
        properties?.let { merged.putAll(it) }
        send(
            TrackPayload(
                name = name,
                properties = merged,
                profileId = properties?.get("profileId") as? String ?: profileId
            )
        )
    }

    /** Records a screen the way the dashboard counts page views: a `screen_view` at `path`. */
    fun screenView(path: String, properties: Properties? = null) {
        lastPath = path
        track(SCREEN_VIEW_EVENT, (properties ?: emptyMap()) + (PATH_PROPERTY to path))
    }

    fun identify(profileId: String, traits: Properties? = null) {
        this.profileId = profileId
        flush()

        val merged = HashMap<String, Any>(globalProperties)
        traits?.let { merged.putAll(it) }
        send(
            IdentifyPayload(
                profileId = profileId,
                firstName = merged["firstName"] as? String,
                lastName = merged["lastName"] as? String,
                email = merged["email"] as? String,
                avatar = merged["avatar"] as? String,
                properties = merged.filterKeys { it !in IDENTITY_TRAITS }
            )
        )
    }

    fun alias(profileId: String, alias: String) {
        send(AliasPayload(profileId = profileId, alias = alias))
    }

    fun increment(profileId: String, property: String, value: Int? = null) {
        send(IncrementPayload(profileId = profileId, property = property, value = value))
    }

    fun decrement(profileId: String, property: String, value: Int? = null) {
        send(DecrementPayload(profileId = profileId, property = property, value = value))
    }

    fun clear() {
        profileId = null
        lastPath = null
        globalProperties.clear()
    }

    fun flush() {
        while (true) {
            send(queue.poll() ?: return)
        }
    }

    private fun deviceProperties(): Map<String, Any> {
        val properties = mutableMapOf<String, Any>(
            "__osVersion" to Build.VERSION.RELEASE,
            "__brand" to Build.BRAND,
            "__model" to Build.MODEL
        )
        val display = systemInformation.displayMetrics
        properties["__screenDpi"] = display.densityDpi
        properties["__screenHeight"] = display.heightPixels
        properties["__screenWidth"] = display.widthPixels
        systemInformation.appVersionName?.let { properties["__version"] = it }
        systemInformation.appVersionCode?.let { properties["__buildNumber"] = it.toString() }
        properties["__hasNfc"] = systemInformation.hasNFC
        properties["__hasTelephone"] = systemInformation.hasTelephony
        systemInformation.getCurrentNetworkOperator()?.takeIf { it.isNotBlank() }
            ?.let { properties["__carrier"] = it }
        systemInformation.isWifiConnected()?.let { properties["__wifi"] = it }
        systemInformation.isBluetoothEnabled(context)?.let { properties["__bluetoothEnabled"] = it }
        properties["__bluetoothVersion"] = systemInformation.getBluetoothVersion()
        return properties
    }

    private fun logError(message: String) {
        Log.e(LOG_TAG, message)
    }
}

typealias Properties = Map<String, Any>

sealed class Payload {
    abstract fun toJson(): JSONObject
}

data class TrackPayload(
    val name: String,
    val properties: Properties? = null,
    val profileId: String? = null
) : Payload() {
    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "track")
        put("payload", JSONObject().apply {
            put("name", name)
            properties?.let { put("properties", JSONObject(it)) }
            profileId?.let { put("profileId", it) }
        })
    }
}

data class IdentifyPayload(
    val profileId: String,
    val firstName: String? = null,
    val lastName: String? = null,
    val email: String? = null,
    val avatar: String? = null,
    val properties: Properties? = null
) : Payload() {
    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "identify")
        put("payload", JSONObject().apply {
            put("profileId", profileId)
            firstName?.let { put("firstName", it) }
            lastName?.let { put("lastName", it) }
            email?.let { put("email", it) }
            avatar?.let { put("avatar", it) }
            properties?.let { put("properties", JSONObject(it)) }
        })
    }
}

data class AliasPayload(
    val profileId: String,
    val alias: String
) : Payload() {
    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "alias")
        put("payload", JSONObject().apply {
            put("profileId", profileId)
            put("alias", alias)
        })
    }
}

data class IncrementPayload(
    val profileId: String,
    val property: String,
    val value: Int? = null
) : Payload() {
    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "increment")
        put("payload", JSONObject().apply {
            put("profileId", profileId)
            put("property", property)
            value?.let { put("value", it) }
        })
    }
}

data class DecrementPayload(
    val profileId: String,
    val property: String,
    val value: Int? = null
) : Payload() {
    override fun toJson(): JSONObject = JSONObject().apply {
        put("type", "decrement")
        put("payload", JSONObject().apply {
            put("profileId", profileId)
            put("property", property)
            value?.let { put("value", it) }
        })
    }
}

class Api(private val config: Config) {
    data class Config(
        val baseUrl: String,
        val defaultHeaders: Map<String, String>? = null,
        val maxRetries: Int = 3,
        val initialRetryDelayMs: Long = 500,
        val timeoutMs: Int = 5000,
        val verbose: Boolean = false
    )

    private val headers = (config.defaultHeaders ?: emptyMap()).toMutableMap().apply {
        put("Content-Type", "application/json")
    }

    fun addHeader(key: String, value: String) {
        headers[key] = value
    }

    private fun logVerbose(message: String) {
        if (config.verbose) {
            Log.d(LOG_TAG, message)
        }
    }

    suspend fun fetch(path: String, data: JSONObject): Result<String> =
        withContext(Dispatchers.IO) {
            var lastError: Exception? = null
            for (attempt in 0 until config.maxRetries) {
                try {
                    val connection =
                        URL(config.baseUrl + path).openConnection() as HttpURLConnection
                    connection.requestMethod = "POST"
                    connection.connectTimeout = config.timeoutMs
                    connection.readTimeout = config.timeoutMs
                    headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                    connection.doOutput = true
                    connection.outputStream.use { it.write(data.toString().toByteArray()) }

                    val status = connection.responseCode
                    if (status in 200..299) {
                        return@withContext Result.Success(
                            connection.inputStream.bufferedReader().use { it.readText() }
                        )
                    }
                    val error = connection.errorStream?.bufferedReader()?.use { it.readText() }
                    throw Exception("HTTP $status: $error")
                } catch (e: Exception) {
                    lastError = e
                    logVerbose("Attempt ${attempt + 1} failed: ${e.message}")
                    if (attempt + 1 < config.maxRetries) {
                        delay(config.initialRetryDelayMs * (1L shl attempt))
                    }
                }
            }
            Result.Failure(lastError ?: Exception("Unknown error"))
        }
}

sealed class Result<out T> {
    data class Success<out T>(val value: T) : Result<T>()
    data class Failure(val error: Exception) : Result<Nothing>()
}
