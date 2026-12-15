package com.senk.bus.ui

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.senk.bus.R
import com.senk.bus.ai.AiClient
import com.senk.bus.ai.AiException
import com.senk.bus.ai.AiSettings
import com.senk.bus.ai.AiSettingsStore
import com.senk.bus.ai.ScreenshotEncoder
import com.senk.bus.data.AppDatabase
import com.senk.bus.data.AppExecutors
import com.senk.bus.data.RouteImporter
import com.senk.bus.data.RouteTransferItem
import com.senk.bus.data.RouteTransferParseResult
import com.senk.bus.widget.BusWidgetProvider

class AiImportFragment : Fragment() {

    private var cardConfigWarning: View? = null
    private var cardImagePicker: View? = null
    private var imagePlaceholder: View? = null
    private var screenshotPreview: ImageView? = null
    private var pickImageButton: MaterialButton? = null
    private var contextInput: TextInputEditText? = null
    private var parseButton: MaterialButton? = null
    private var progressCard: View? = null
    private var errorCard: View? = null
    private var errorText: TextView? = null
    private var resultSection: View? = null
    private var resultSummary: TextView? = null
    private var resultsContainer: ViewGroup? = null
    private var importButton: MaterialButton? = null
    private var scrollView: ScrollView? = null

    private var selectedImageUri: Uri? = null
    private var settings: AiSettings? = null
    private var settingsLoaded = false
    private var parsing = false
    private var importing = false
    private var parsedRoutes: List<RouteTransferItem> = emptyList()
    private var parsedSkippedEntries = 0
    private var errorMessage: String? = null
    private var parseRequestId = 0L

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            onImagePicked(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return inflater.inflate(R.layout.fragment_ai_import, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val toolbar = view.findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { navigateBack() }

        cardConfigWarning = view.findViewById(R.id.card_config_warning)
        cardImagePicker = view.findViewById(R.id.card_image_picker)
        imagePlaceholder = view.findViewById(R.id.image_placeholder)
        screenshotPreview = view.findViewById(R.id.iv_screenshot_preview)
        pickImageButton = view.findViewById(R.id.btn_pick_image)
        contextInput = view.findViewById(R.id.et_context)
        parseButton = view.findViewById(R.id.btn_parse)
        progressCard = view.findViewById(R.id.card_progress)
        errorCard = view.findViewById(R.id.card_error)
        errorText = view.findViewById(R.id.tv_error)
        resultSection = view.findViewById(R.id.result_section)
        resultSummary = view.findViewById(R.id.tv_result_summary)
        resultsContainer = view.findViewById(R.id.results_container)
        importButton = view.findViewById(R.id.btn_import)
        scrollView = view.findViewById(R.id.scroll_ai)

        settingsLoaded = false
        if (selectedImageUri == null) {
            selectedImageUri = savedInstanceState?.getString(STATE_IMAGE_URI)
                ?.toUri()
        }

        view.findViewById<View>(R.id.btn_open_settings).setOnClickListener {
            queryParent()?.navigateToSettings()
        }
        cardImagePicker?.setOnClickListener { launchImagePicker() }
        pickImageButton?.setOnClickListener { launchImagePicker() }
        parseButton?.setOnClickListener { startParse() }
        importButton?.setOnClickListener { importResults() }

        selectedImageUri?.let { bindSelectedImage(it) }
        renderResults()
        renderState()
    }

    override fun onResume() {
        super.onResume()
        refreshSettings()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        selectedImageUri?.let { outState.putString(STATE_IMAGE_URI, it.toString()) }
    }

    override fun onDestroyView() {
        cardConfigWarning = null
        cardImagePicker = null
        imagePlaceholder = null
        screenshotPreview = null
        pickImageButton = null
        contextInput = null
        parseButton = null
        progressCard = null
        errorCard = null
        errorText = null
        resultSection = null
        resultSummary = null
        resultsContainer = null
        importButton = null
        scrollView = null
        super.onDestroyView()
    }

    private fun launchImagePicker() {
        if (parsing) {
            return
        }
        pickImageLauncher.launch("image/*")
    }

    private fun onImagePicked(uri: Uri) {
        if (parsing) {
            return
        }
        selectedImageUri = uri
        parseRequestId += 1
        parsedRoutes = emptyList()
        parsedSkippedEntries = 0
        errorMessage = null
        bindSelectedImage(uri)
        renderResults()
        renderState()
    }

    private fun bindSelectedImage(uri: Uri) {
        imagePlaceholder?.visibility = View.GONE
        screenshotPreview?.visibility = View.VISIBLE
        try {
            screenshotPreview?.setImageURI(uri)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode preview for selected image", e)
            errorMessage = getString(R.string.ai_error_image_unreadable)
        }
    }

    private fun refreshSettings() {
        settingsLoaded = false
        if (view != null) {
            renderState()
        }
        val appContext: Context = requireContext().applicationContext
        val hostActivity = requireActivity()
        AppExecutors.diskIO {
            val loaded = try {
                AiSettingsStore(appContext).load()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load AI settings", e)
                null
            }
            hostActivity.runOnUiThread {
                if (!isAdded) {
                    return@runOnUiThread
                }
                settingsLoaded = true
                settings = loaded ?: AiSettings()
                if (view == null) {
                    return@runOnUiThread
                }
                renderState()
            }
        }
    }

    private fun startParse() {
        if (parsing) {
            return
        }
        val uri = selectedImageUri
        if (uri == null) {
            errorMessage = getString(R.string.ai_error_no_image)
            renderState()
            return
        }
        val currentSettings = settings
        if (currentSettings == null || !currentSettings.isComplete()) {
            errorMessage = getString(R.string.ai_error_missing_settings)
            renderState()
            return
        }

        val note = contextInput?.text?.toString().orEmpty().trim()
        val appContext: Context = requireContext().applicationContext
        val hostActivity = requireActivity()
        val requestId = parseRequestId + 1
        parseRequestId = requestId
        parsing = true
        errorMessage = null
        parsedRoutes = emptyList()
        parsedSkippedEntries = 0
        resultsContainer?.removeAllViews()
        renderState()
        scrollTo(progressCard)

        AppExecutors.networkIO {
            var parsed: RouteTransferParseResult? = null
            var failure: AiException? = null
            try {
                val encoded = ScreenshotEncoder.encode(appContext, uri)
                parsed = AiClient().analyze(currentSettings, encoded.imageDataUrls, note)
            } catch (e: AiException) {
                failure = e
            } catch (e: Exception) {
                Log.e(TAG, "AI screenshot analysis failed", e)
                failure = AiException(AiException.Kind.UNKNOWN, cause = e)
            }
            val result = parsed
            val error = failure
            hostActivity.runOnUiThread {
                if (!isAdded || requestId != parseRequestId) {
                    return@runOnUiThread
                }
                parsing = false
                when {
                    error != null -> errorMessage = aiErrorMessage(error)
                    result == null || result.routes.isEmpty() ->
                        errorMessage = getString(R.string.ai_error_no_routes)

                    else -> {
                        parsedRoutes = result.routes
                        parsedSkippedEntries = result.skippedEntries
                        errorMessage = null
                    }
                }
                if (view == null) {
                    return@runOnUiThread
                }
                renderResults()
                renderState()
                if (parsedRoutes.isNotEmpty()) {
                    scrollTo(resultSection)
                }
            }
        }
    }

    private fun importResults() {
        if (importing || parsing || parsedRoutes.isEmpty()) {
            return
        }
        importing = true
        val routes = parsedRoutes
        val skipped = parsedSkippedEntries
        val appContext: Context = requireContext().applicationContext
        val hostActivity = requireActivity()
        val failureMessage = getString(R.string.ai_error_import_failed)
        renderState()

        AppExecutors.diskIO {
            var stats: IntArray? = null
            try {
                val db = AppDatabase.getInstance(appContext)
                stats = RouteImporter.import(
                    db,
                    routes,
                    skipped,
                    replaceDefaults = false,
                )
                try {
                    BusWidgetProvider.notifyDataChanged(appContext)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to refresh widget after AI import", e)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import AI routes", e)
            }
            val result = stats
            hostActivity.runOnUiThread {
                if (!isAdded) {
                    return@runOnUiThread
                }
                importing = false
                if (result == null) {
                    errorMessage = failureMessage
                    if (view != null) {
                        renderState()
                    }
                    return@runOnUiThread
                }
                val message = appContext.getString(
                    R.string.import_result,
                    result[0],
                    result[1],
                )
                Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                if (view != null) {
                    renderState()
                    navigateBack()
                }
            }
        }
    }

    private fun renderState() {
        val hasImage = selectedImageUri != null
        val settingsReady = settingsLoaded && settings?.isComplete() == true
        val hasResults = parsedRoutes.isNotEmpty()

        cardConfigWarning?.visibility = if (settingsLoaded && !settingsReady) {
            View.VISIBLE
        } else {
            View.GONE
        }
        parseButton?.let { button ->
            button.isEnabled = hasImage && settingsReady && !parsing
            button.text = getString(
                when {
                    parsing -> R.string.ai_parsing
                    hasResults -> R.string.ai_reparse
                    else -> R.string.ai_parse
                },
            )
        }
        pickImageButton?.apply {
            isEnabled = !parsing
            text = getString(
                if (hasImage) R.string.ai_change_screenshot else R.string.ai_pick_image,
            )
        }
        cardImagePicker?.isEnabled = !parsing
        cardImagePicker?.contentDescription = getString(
            if (hasImage) R.string.ai_change_screenshot else R.string.ai_pick_image,
        )
        progressCard?.visibility = if (parsing) View.VISIBLE else View.GONE
        imagePlaceholder?.visibility = if (hasImage) View.GONE else View.VISIBLE
        screenshotPreview?.visibility = if (hasImage) View.VISIBLE else View.GONE
        resultSection?.visibility = if (hasResults) View.VISIBLE else View.GONE
        importButton?.let { button ->
            button.isEnabled = hasResults && !importing && !parsing
            if (hasResults) {
                button.text = getString(R.string.ai_import_result_button, parsedRoutes.size)
            }
        }
        errorCard?.visibility = if (errorMessage != null) View.VISIBLE else View.GONE
        errorText?.text = errorMessage.orEmpty()
    }

    private fun renderResults() {
        val container = resultsContainer ?: return
        container.removeAllViews()
        if (parsedRoutes.isEmpty()) {
            resultSection?.visibility = View.GONE
            return
        }
        val inflater = LayoutInflater.from(requireContext())
        val separator = getString(R.string.badge_separator)
        for ((name, origin, destination, _, _, departureTimes) in parsedRoutes) {
            val itemView = inflater.inflate(R.layout.item_ai_route_result, container, false)
            itemView.findViewById<TextView>(R.id.tv_ai_route_name).text = name
            itemView.findViewById<TextView>(R.id.tv_ai_route_desc).text = getString(
                R.string.route_desc_format,
                origin,
                destination,
            )
            itemView.findViewById<TextView>(R.id.tv_ai_route_times).text =
                if (departureTimes.isEmpty()) {
                    getString(R.string.ai_result_no_times)
                } else {
                    getString(
                        R.string.ai_result_times_format,
                        departureTimes.joinToString(separator),
                    )
                }
            container.addView(itemView)
        }
        val count = parsedRoutes.size
        resultSummary?.text = if (parsedSkippedEntries > 0) {
            getString(R.string.ai_result_summary, count, parsedSkippedEntries)
        } else {
            getString(R.string.ai_result_summary_no_skips, count)
        }
        resultSection?.visibility = View.VISIBLE
    }

    private fun aiErrorMessage(error: AiException): String {
        return when (error.kind) {
            AiException.Kind.MISSING_SETTINGS -> getString(R.string.ai_error_missing_settings)
            AiException.Kind.NETWORK -> getString(R.string.ai_error_network)
            AiException.Kind.TIMEOUT -> getString(R.string.ai_error_timeout)
            AiException.Kind.HTTP -> {
                val base = getString(R.string.ai_error_http, error.httpStatus ?: 0)
                val detail = error.detail?.trim().orEmpty()
                if (detail.isEmpty()) base else "$base\n$detail"
            }

            AiException.Kind.INVALID_RESPONSE -> getString(R.string.ai_error_invalid_response)
            AiException.Kind.IMAGE_UNREADABLE -> getString(R.string.ai_error_image_unreadable)
            AiException.Kind.UNKNOWN -> getString(R.string.ai_error_unknown)
        }
    }

    private fun scrollTo(target: View?) {
        target ?: return
        val scroll = scrollView ?: return
        target.post {
            if (isAdded && view != null) {
                scroll.smoothScrollTo(0, target.top)
            }
        }
    }

    private fun navigateBack() {
        val manager: FragmentManager = parentFragmentManager
        if (manager.isStateSaved) {
            return
        }
        if (manager.backStackEntryCount > 0) {
            manager.popBackStackImmediate()
        }
    }

    private fun queryParent(): QueryFragment? {
        val parent = parentFragment
        return parent as? QueryFragment
    }

    companion object {
        private const val TAG = "AiImportFragment"
        private const val STATE_IMAGE_URI = "ai_selected_image_uri"
    }
}
