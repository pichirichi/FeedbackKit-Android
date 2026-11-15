package com.pichirichi.feedbackkit

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.CaptioningManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale

private const val TAG = "FeedbackKit"

// Attachments are just bug-report screenshots that get JPEG-compressed to ≤800KB anyway
// (see encodeImage), so decoding at full camera resolution wastes memory for no benefit.
private const val MAX_IMAGE_DIMENSION = 1600

private val EMAIL_REGEX = Regex("^[A-Z0-9a-z._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}\$")

data class FeedbackUiState(
    val selectedType: FeedbackType = FeedbackType.Bug,
    val message: String = "",
    val replyEmail: String = "",
    val attachedBitmap: Bitmap? = null,
    val showValidationError: Boolean = false,
    val submissionState: SubmissionState = SubmissionState.Idle,
) {
    val isMessageValid: Boolean get() = message.trim().length >= 10
    val isEmailValid: Boolean get() = replyEmail.isEmpty() || EMAIL_REGEX.matches(replyEmail)
    val canSubmit: Boolean get() = isMessageValid && isEmailValid &&
        submissionState !is SubmissionState.Submitting && submissionState !is SubmissionState.UpgradeRequired
}

sealed class SubmissionState {
    object Idle : SubmissionState()
    object Submitting : SubmissionState()
    object Success : SubmissionState()
    data class Failure(val error: String) : SubmissionState()

    /** The backend rejected this FeedbackKit version; the user must update the app. */
    object UpgradeRequired : SubmissionState()
}

/**
 * No DI: the host builds this through [provideFactory] inside the Composable. The host injects
 * everything app-specific via [additionalContext] (theme, settings, …); the library adds the
 * generic device/app/accessibility fields itself.
 */
internal class FeedbackViewModel(
    context: Context,
    cloudFunctionUrl: String,
    private val additionalContext: Map<String, String>,
    appCheckTokenProvider: (suspend () -> String?)? = null,
) : ViewModel() {

    // Hold the application context to avoid leaking an Activity/Composition context.
    private val context: Context = context.applicationContext
    private val feedbackService = FeedbackService(cloudFunctionUrl, appCheckTokenProvider)

    private val _state = MutableStateFlow(FeedbackUiState())
    val state: StateFlow<FeedbackUiState> = _state.asStateFlow()

    fun setReplyEmail(email: String) {
        _state.update { it.copy(replyEmail = email) }
    }

    fun setType(type: FeedbackType) {
        _state.update { it.copy(selectedType = type) }
    }

    fun setMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    fun loadImage(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bitmap = decodeSampledBitmap(uri, MAX_IMAGE_DIMENSION)
                _state.update { it.copy(attachedBitmap = bitmap) }
            }.onFailure { Log.e(TAG, "Failed to load feedback image", it) }
        }
    }

    private fun decodeSampledBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        }
        return cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        val largestSide = maxOf(width, height)
        while (largestSide / inSampleSize > maxDimension) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    fun removeImage() {
        _state.update { it.copy(attachedBitmap = null) }
    }

    fun submit() {
        if (!_state.value.canSubmit) {
            _state.update { it.copy(showValidationError = true) }
            return
        }
        _state.update { it.copy(showValidationError = false, submissionState = SubmissionState.Submitting) }
        viewModelScope.launch {
            val payload = buildPayload()
            feedbackService.submit(payload).fold(
                onSuccess = {
                    _state.update { it.copy(submissionState = SubmissionState.Success) }
                },
                onFailure = { e ->
                    val next = if (e is FeedbackSubmitException && e.upgradeRequired) {
                        SubmissionState.UpgradeRequired
                    } else {
                        SubmissionState.Failure(e.message ?: "")
                    }
                    _state.update { it.copy(submissionState = next) }
                },
            )
        }
    }

    private suspend fun buildPayload(): JSONObject = withContext(Dispatchers.IO) {
        val s = _state.value
        val cr = context.contentResolver
        val config = context.resources.configuration

        // Accessibility services
        val a11yManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val captioningManager = context.getSystemService(Context.CAPTIONING_SERVICE) as CaptioningManager

        // → voiceOverEnabled
        val talkBackEnabled = a11yManager.isTouchExplorationEnabled
        // → dynamicTypeSize
        val fontScale = config.fontScale
        // → boldTextEnabled  (fontWeightAdjustment available from API 31)
        val boldTextEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && config.fontWeightAdjustment > 0
        // → reduceMotionEnabled
        val animationsDisabled = Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        // → increaseContrast (isDarkerSystemColorsEnabled)
        val highTextContrastEnabled = Settings.Secure.getInt(cr, "high_text_contrast_enabled", 0) != 0
        // → invertColorsEnabled
        val invertColorsEnabled = Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED, 0) != 0
        // → grayscaleEnabled (color correction / daltonizer)
        val colorCorrectionEnabled = Settings.Secure.getInt(cr, "accessibility_display_daltonizer_enabled", 0) != 0
        // → closedCaptioningEnabled
        val closedCaptioningEnabled = captioningManager.isEnabled
        // → monoAudioEnabled
        val monoAudioEnabled = Settings.System.getInt(cr, "master_mono", 0) != 0

        val imageBase64 = s.attachedBitmap?.let { encodeImage(it) }

        // App identity & version via PackageManager (library-safe: BuildConfig here would point at
        // the library, not the host app). appId = package name ↔ iOS bundle id;
        // appName = launcher label ↔ iOS CFBundleDisplayName.
        val pm = context.packageManager
        val pkgInfo = pm.getPackageInfo(context.packageName, 0)
        val appId = context.packageName
        // Resolve the launcher label under a forced-English config so the dashboard always groups
        // reports under one stable name, regardless of the device locale or a localized app_name.
        val appName = resolveEnglishAppName()
        val appVersion = pkgInfo.versionName ?: "unknown"
        val buildNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode.toString()
        } else {
            @Suppress("DEPRECATION") pkgInfo.versionCode.toString()
        }

        JSONObject().apply {
            put("type", s.selectedType.rawValue)
            put("message", s.message.trim())
            s.replyEmail.ifBlank { null }?.let { put("replyEmail", it) }
            if (imageBase64 != null) put("imageBase64", imageBase64)

            // Device & app
            put("feedbackKitVersion", FeedbackKitVersion.CURRENT)
            put("appId", appId)
            put("appName", appName)
            put("appVersion", appVersion)
            put("buildNumber", buildNumber)
            put("language", Locale.getDefault().language)
            put("locale", Locale.getDefault().toString())
            put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("androidVersion", Build.VERSION.RELEASE)
            put("sdkVersion", Build.VERSION.SDK_INT.toString())

            // Accessibility (mirrors iOS FeedbackPayload)
            put("talkBackEnabled", talkBackEnabled)
            put("fontScale", fontScale.toString())
            put("boldTextEnabled", boldTextEnabled)
            put("animationsDisabled", animationsDisabled)
            put("highTextContrastEnabled", highTextContrastEnabled)
            put("invertColorsEnabled", invertColorsEnabled)
            put("colorCorrectionEnabled", colorCorrectionEnabled)
            put("closedCaptioningEnabled", closedCaptioningEnabled)
            put("monoAudioEnabled", monoAudioEnabled)

            // The host supplies everything app-specific. The library owns "platform", so it is
            // written last and a host key with the same name can't override it.
            put("additionalContext", JSONObject().apply {
                for ((key, value) in additionalContext) {
                    put(key, value)
                }
                put("platform", "Android")
            })
        }
    }

    /**
     * The launcher label resolved against an English configuration, so the value sent to the
     * shared dashboard is stable regardless of the device locale. Falls back to the
     * locale-resolved label if the app uses a non-resource (literal) label.
     */
    private fun resolveEnglishAppName(): String {
        val appInfo = context.applicationInfo
        val labelRes = appInfo.labelRes
        if (labelRes != 0) {
            val enConfig = Configuration(context.resources.configuration).apply {
                setLocale(Locale.ENGLISH)
            }
            return context.createConfigurationContext(enConfig).getString(labelRes)
        }
        return appInfo.nonLocalizedLabel?.toString()
            ?: context.packageManager.getApplicationLabel(appInfo).toString()
    }

    private fun encodeImage(bitmap: Bitmap): String? {
        val maxBytes = 800_000
        for (quality in listOf(60, 40, 25)) {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            val bytes = baos.toByteArray()
            if (bytes.size <= maxBytes) {
                return Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }
        Log.w(TAG, "Feedback image exceeds 800 KB after compression, skipping")
        return null
    }

    companion object {
        /** Builds the ViewModel without DI — call from [FeedbackScreen] via `viewModel(factory = …)`. */
        fun provideFactory(
            context: Context,
            cloudFunctionUrl: String,
            additionalContext: Map<String, String>,
            appCheckTokenProvider: (suspend () -> String?)? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FeedbackViewModel(context, cloudFunctionUrl, additionalContext, appCheckTokenProvider) as T
            }
        }
    }
}
