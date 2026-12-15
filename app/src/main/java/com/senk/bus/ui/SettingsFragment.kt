package com.senk.bus.ui

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.senk.bus.R
import com.senk.bus.ai.AiSettings
import com.senk.bus.ai.AiSettingsError
import com.senk.bus.ai.AiSettingsStore
import com.senk.bus.data.AppExecutors

class SettingsFragment : Fragment() {

    private var baseUrlLayout: TextInputLayout? = null
    private var modelLayout: TextInputLayout? = null
    private var apiKeyLayout: TextInputLayout? = null
    private var baseUrlInput: TextInputEditText? = null
    private var modelInput: TextInputEditText? = null
    private var apiKeyInput: TextInputEditText? = null
    private var saveButton: MaterialButton? = null

    private var loading = true
    private var saving = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val toolbar = view.findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { navigateBack() }

        baseUrlLayout = view.findViewById(R.id.til_api_base_url)
        modelLayout = view.findViewById(R.id.til_model)
        apiKeyLayout = view.findViewById(R.id.til_api_key)
        baseUrlInput = view.findViewById(R.id.et_api_base_url)
        modelInput = view.findViewById(R.id.et_model)
        apiKeyInput = view.findViewById(R.id.et_api_key)
        val save = view.findViewById<MaterialButton>(R.id.btn_save_settings)
        saveButton = save

        baseUrlInput?.doAfterTextChanged { baseUrlLayout?.error = null }
        modelInput?.doAfterTextChanged { modelLayout?.error = null }
        apiKeyInput?.doAfterTextChanged { apiKeyLayout?.error = null }

        save.isEnabled = false
        save.setOnClickListener { saveSettings() }
        loadSettings()
    }

    override fun onDestroyView() {
        baseUrlLayout = null
        modelLayout = null
        apiKeyLayout = null
        baseUrlInput = null
        modelInput = null
        apiKeyInput = null
        saveButton = null
        super.onDestroyView()
    }

    private fun loadSettings() {
        loading = true
        val appContext: Context = requireContext().applicationContext
        val hostActivity = requireActivity()
        val loadFailureMessage = getString(R.string.ai_settings_load_failed)
        AppExecutors.diskIO {
            val loaded = try {
                AiSettingsStore(appContext).load()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load AI settings", e)
                null
            }
            hostActivity.runOnUiThread {
                if (!isAdded || view == null) {
                    return@runOnUiThread
                }
                loading = false
                if (loaded == null) {
                    Toast.makeText(appContext, loadFailureMessage, Toast.LENGTH_SHORT).show()
                }
                val settings = loaded ?: AiSettings()
                baseUrlInput?.setText(settings.baseUrl)
                modelInput?.setText(settings.model)
                apiKeyInput?.setText(settings.apiKey)
                saveButton?.isEnabled = true
            }
        }
    }

    private fun saveSettings() {
        if (saving || loading) {
            return
        }
        val settings = AiSettings(
            baseUrl = baseUrlInput?.text?.toString().orEmpty().trim(),
            model = modelInput?.text?.toString().orEmpty().trim(),
            apiKey = apiKeyInput?.text?.toString().orEmpty().trim(),
        )
        val errors = settings.validationErrors()
        applyValidationErrors(errors)
        if (errors.isNotEmpty()) {
            return
        }

        saving = true
        saveButton?.isEnabled = false
        val appContext: Context = requireContext().applicationContext
        val hostActivity = requireActivity()
        val successMessage = getString(R.string.ai_settings_saved)
        val failureMessage = getString(R.string.ai_settings_save_failed)
        AppExecutors.diskIO {
            var success = true
            try {
                AiSettingsStore(appContext).save(settings)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save AI settings", e)
                success = false
            }
            hostActivity.runOnUiThread {
                saving = false
                if (!isAdded || view == null) {
                    return@runOnUiThread
                }
                saveButton?.isEnabled = true
                if (success) {
                    Toast.makeText(appContext, successMessage, Toast.LENGTH_SHORT).show()
                    navigateBack()
                } else {
                    Toast.makeText(appContext, failureMessage, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun applyValidationErrors(errors: List<AiSettingsError>) {
        val baseUrlError = errors.firstOrNull { it in BASE_URL_ERRORS }
        val modelError = errors.firstOrNull { it == AiSettingsError.MODEL_REQUIRED }
        val apiKeyError = errors.firstOrNull { it == AiSettingsError.API_KEY_REQUIRED }
        baseUrlLayout?.error = baseUrlError?.let { settingsErrorMessage(it) }
        modelLayout?.error = modelError?.let { settingsErrorMessage(it) }
        apiKeyLayout?.error = apiKeyError?.let { settingsErrorMessage(it) }
        when {
            baseUrlError != null -> baseUrlInput?.requestFocus()
            modelError != null -> modelInput?.requestFocus()
            apiKeyError != null -> apiKeyInput?.requestFocus()
        }
    }

    private fun settingsErrorMessage(error: AiSettingsError): String {
        return when (error) {
            AiSettingsError.BASE_URL_REQUIRED -> getString(R.string.ai_base_url_required)
            AiSettingsError.BASE_URL_INSECURE ->
                getString(R.string.ai_base_url_https_required)

            AiSettingsError.BASE_URL_INVALID -> getString(R.string.ai_base_url_invalid)
            AiSettingsError.MODEL_REQUIRED -> getString(R.string.ai_model_required)
            AiSettingsError.API_KEY_REQUIRED -> getString(R.string.ai_api_key_required)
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

    companion object {
        private const val TAG = "SettingsFragment"
        private val BASE_URL_ERRORS = setOf(
            AiSettingsError.BASE_URL_REQUIRED,
            AiSettingsError.BASE_URL_INSECURE,
            AiSettingsError.BASE_URL_INVALID,
        )
    }
}
