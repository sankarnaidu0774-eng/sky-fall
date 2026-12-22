package com.skyfall.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.skyfall.android.protocol.ActionStep
import com.skyfall.android.protocol.AgentMode
import com.skyfall.android.protocol.BrainEventListener
import com.skyfall.android.protocol.BrainWebSocketClient
import com.skyfall.android.protocol.GeminiDirectClient
import com.skyfall.android.protocol.PendingConfirmation
import com.skyfall.android.protocol.SkyFallProtocol
import com.skyfall.android.protocol.StepStatus
import com.skyfall.android.service.SkyFallAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class SkyFallUiState(
    val commandText: String = "",
    val mode: AgentMode = AgentMode.DRY_RUN,
    val provider: String = "gemini:gemini-2.5-flash",
    val googleApiKey: String = "",
    val brainUrl: String = "ws://10.0.2.2:8765",
    val isConnected: Boolean = false,
    val isRunning: Boolean = false,
    val statusLabel: String = "Ready (demo mode)",
    val lastTaskTitle: String = "",
    val steps: List<ActionStep> = emptyList(),
    val pendingConfirm: PendingConfirmation? = null,
    val showSettings: Boolean = false,
    val showLicenseDialog: Boolean = false,
    val errorMessage: String? = null
)

class SkyFallViewModel : ViewModel(), BrainEventListener {
    private val _state = MutableStateFlow(SkyFallUiState())
    val state: StateFlow<SkyFallUiState> = _state.asStateFlow()

    private val client = BrainWebSocketClient(this)
    private var simJob: Job? = null
    private var onKeySaved: ((String) -> Unit)? = null

    fun bindKeyPersistence(initialKey: String, saveFn: (String) -> Unit) {
        onKeySaved = saveFn
        if (initialKey.isNotBlank() && _state.value.googleApiKey.isBlank()) {
            _state.update {
                it.copy(
                    googleApiKey = initialKey,
                    statusLabel = if (it.isConnected) it.statusLabel else "Ready (Gemini API)"
                )
            }
        }
    }

    fun setCommandText(value: String) {
        _state.update { it.copy(commandText = value) }
    }

    fun setMode(mode: AgentMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun setProvider(provider: String) {
        _state.update { it.copy(provider = provider) }
    }

    fun setGoogleApiKey(key: String) {
        val trimmed = key.trim()
        _state.update {
            val label = when {
                it.isConnected -> it.statusLabel
                trimmed.isNotEmpty() -> "Ready (Gemini API)"
                else -> "Ready (demo mode)"
            }
            it.copy(googleApiKey = key, statusLabel = label)
        }
        onKeySaved?.invoke(trimmed)
    }

    fun setBrainUrl(url: String) {
        _state.update { it.copy(brainUrl = url) }
    }

    fun toggleSettings(open: Boolean) {
        _state.update { it.copy(showSettings = open) }
    }

    fun toggleLicenseDialog(open: Boolean) {
        _state.update { it.copy(showLicenseDialog = open) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun connectBrain() {
        val url = _state.value.brainUrl.trim()
        if (url.isEmpty()) return
        _state.update { it.copy(statusLabel = "Connecting...", errorMessage = null) }
        client.connect(url)
    }

    fun disconnectBrain() {
        client.disconnect()
        _state.update {
            it.copy(
                isConnected = false,
                statusLabel = if (it.googleApiKey.isNotBlank()) "Ready (Gemini API)" else "Ready (demo mode)"
            )
        }
    }

    fun runCommand(overrideText: String? = null) {
        val cmd = (overrideText ?: _state.value.commandText).trim()
        if (cmd.isEmpty()) return

        _state.update {
            it.copy(
                commandText = cmd,
                lastTaskTitle = cmd,
                isRunning = true,
                pendingConfirm = null,
                errorMessage = null,
                statusLabel = "Working..."
            )
        }

        val current = _state.value
        when {
            client.isConnected -> {
                client.send(SkyFallProtocol.buildRequest(cmd, current.mode, current.provider))
                _state.update {
                    it.copy(
                        steps = listOf(
                            ActionStep("heard", "Heard \"$cmd\"", elapsedLabel = "0.1 s", status = StepStatus.DONE),
                            ActionStep("brain", "Sent to Sky-Fall brain (${it.provider})", status = StepStatus.ACTIVE)
                        )
                    )
                }
            }
            current.googleApiKey.isNotBlank() -> {
                runWithGoogleApiKey(cmd, current.googleApiKey.trim(), current.provider, current.mode)
            }
            else -> {
                runOfflineDemo(cmd)
            }
        }
    }

    private fun runWithGoogleApiKey(cmd: String, apiKey: String, provider: String, mode: AgentMode) {
        simJob?.cancel()
        val modelSpec = if (provider.startsWith("gemini:")) provider else "gemini:gemini-2.5-flash"
        simJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    steps = listOf(
                        ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.1 s", status = StepStatus.DONE),
                        ActionStep("2", "Asking $modelSpec via Google API key", status = StepStatus.ACTIVE),
                        ActionStep("3", "Safety gate check", status = StepStatus.PENDING),
                        ActionStep("4", "Perform action", status = StepStatus.PENDING)
                    )
                )
            }

            val visible = SkyFallAccessibilityService.instance
                ?.collectVisibleElements()
                ?.mapNotNull { el -> el.text.ifBlank { el.contentDescription }.ifBlank { null } }
                .orEmpty()

            val result = withContext(Dispatchers.IO) {
                GeminiDirectClient.planCommand(apiKey, modelSpec, cmd, visible)
            }

            if (!result.ok) {
                _state.update {
                    it.copy(
                        isRunning = false,
                        statusLabel = "API error",
                        errorMessage = result.error ?: "Google Gemini request failed",
                        steps = listOf(
                            ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.1 s", status = StepStatus.DONE),
                            ActionStep("2", "Google API call failed", elapsedLabel = "error", status = StepStatus.BLOCKED)
                        )
                    )
                }
                return@launch
            }

            if (result.risky && mode != AgentMode.DRY_RUN) {
                _state.update {
                    it.copy(
                        statusLabel = "Waiting for you",
                        steps = listOf(
                            ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.1 s", status = StepStatus.DONE),
                            ActionStep("2", result.summary, elapsedLabel = result.action, status = StepStatus.DONE),
                            ActionStep("3", "Safety gate paused this action", elapsedLabel = "confirm", status = StepStatus.BLOCKED),
                            ActionStep("4", "Perform action", status = StepStatus.PENDING)
                        ),
                        pendingConfirm = PendingConfirmation(
                            actionId = "gemini-confirm-1",
                            summary = result.summary,
                            riskReason = "Flagged by Sky-Fall safety gate as risky or external."
                        )
                    )
                }
            } else {
                val execNote = when {
                    mode == AgentMode.DRY_RUN -> "Dry-run preview (nothing tapped)"
                    result.action == "scroll_down" && SkyFallAccessibilityService.instance != null -> {
                        SkyFallAccessibilityService.instance?.performScroll(down = true)
                        "Scrolled down via Accessibility"
                    }
                    result.action == "scroll_up" && SkyFallAccessibilityService.instance != null -> {
                        SkyFallAccessibilityService.instance?.performScroll(down = false)
                        "Scrolled up via Accessibility"
                    }
                    else -> "Planned: ${result.action}"
                }
                _state.update {
                    it.copy(
                        isRunning = false,
                        statusLabel = if (mode == AgentMode.DRY_RUN) "Dry-run complete" else "Done",
                        steps = listOf(
                            ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.1 s", status = StepStatus.DONE),
                            ActionStep("2", result.summary, elapsedLabel = result.action, status = StepStatus.DONE),
                            ActionStep("3", "Safety gate passed", status = StepStatus.DONE),
                            ActionStep("4", execNote, status = StepStatus.DONE)
                        )
                    )
                }
            }
        }
    }

    fun stop() {
        simJob?.cancel()
        if (client.isConnected) {
            client.send(SkyFallProtocol.buildStop())
        }
        _state.update {
            it.copy(
                isRunning = false,
                pendingConfirm = null,
                statusLabel = "Stopped"
            )
        }
    }

    fun resolveConfirmation(approved: Boolean) {
        val pending = _state.value.pendingConfirm ?: return
        if (client.isConnected) {
            client.send(SkyFallProtocol.buildConfirm(pending.actionId, approved))
        }
        _state.update { current ->
            val updated = current.steps.map { step ->
                if (step.status == StepStatus.BLOCKED) {
                    step.copy(
                        status = if (approved) StepStatus.DONE else StepStatus.PENDING,
                        elapsedLabel = if (approved) "approved" else "cancelled"
                    )
                } else step
            }
            current.copy(
                pendingConfirm = null,
                isRunning = false,
                steps = updated,
                statusLabel = if (approved) "Completed" else "Cancelled by safety gate"
            )
        }
    }

    private fun runOfflineDemo(cmd: String) {
        simJob?.cancel()
        val risky = Regex("delete|rm |cache|reset|uninstall|send|pay|transfer", RegexOption.IGNORE_CASE).containsMatchIn(cmd)
        simJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    steps = listOf(
                        ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.3 s", status = StepStatus.DONE),
                        ActionStep("2", "Reading active screen layout", status = StepStatus.ACTIVE),
                        ActionStep("3", "Safety gate check", status = StepStatus.PENDING),
                        ActionStep("4", "Perform action", status = StepStatus.PENDING)
                    )
                )
            }
            delay(450)
            _state.update {
                it.copy(
                    steps = listOf(
                        ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.3 s", status = StepStatus.DONE),
                        ActionStep("2", "Reading active screen layout", elapsedLabel = "0.4 s", status = StepStatus.DONE),
                        ActionStep("3", "Safety gate check", status = StepStatus.ACTIVE),
                        ActionStep("4", "Perform action", status = StepStatus.PENDING)
                    )
                )
            }
            delay(450)
            if (risky && _state.value.mode != AgentMode.DRY_RUN) {
                _state.update {
                    it.copy(
                        statusLabel = "Waiting for you",
                        steps = listOf(
                            ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.3 s", status = StepStatus.DONE),
                            ActionStep("2", "Reading active screen layout", elapsedLabel = "0.4 s", status = StepStatus.DONE),
                            ActionStep("3", "Safety gate paused this action", elapsedLabel = "confirm", status = StepStatus.BLOCKED),
                            ActionStep("4", "Perform action", status = StepStatus.PENDING)
                        ),
                        pendingConfirm = PendingConfirmation(
                            actionId = "demo-confirm-1",
                            summary = cmd,
                            riskReason = "Destructive or external action requires explicit confirmation."
                        )
                    )
                }
            } else {
                val finalLabel = if (_state.value.mode == AgentMode.DRY_RUN) {
                    "Dry-run: nothing tapped"
                } else {
                    "Done"
                }
                _state.update {
                    it.copy(
                        isRunning = false,
                        statusLabel = finalLabel,
                        steps = listOf(
                            ActionStep("1", "Heard \"$cmd\"", elapsedLabel = "0.3 s", status = StepStatus.DONE),
                            ActionStep("2", "Reading active screen layout", elapsedLabel = "0.4 s", status = StepStatus.DONE),
                            ActionStep("3", "Safety gate passed", elapsedLabel = "0.1 s", status = StepStatus.DONE),
                            ActionStep(
                                "4",
                                if (it.mode == AgentMode.DRY_RUN) "Previewed action (dry-run)" else "Executed via Accessibility",
                                elapsedLabel = "0.2 s",
                                status = StepStatus.DONE
                            )
                        )
                    )
                }
            }
        }
    }

    override fun onConnected() {
        _state.update { it.copy(isConnected = true, statusLabel = "Connected to brain", errorMessage = null) }
    }

    override fun onDisconnected(reason: String) {
        _state.update {
            it.copy(
                isConnected = false,
                statusLabel = if (it.googleApiKey.isNotBlank()) "Ready (Gemini API)" else "Ready (demo mode)"
            )
        }
    }

    override fun onMessage(type: String, payload: JSONObject) {
        val text = payload.optString("message", payload.optString("text", type))
        _state.update { current ->
            when (type) {
                "confirm" -> current.copy(
                    statusLabel = "Waiting for you",
                    pendingConfirm = PendingConfirmation(
                        actionId = payload.optString("action_id", "act-1"),
                        summary = payload.optString("summary", text),
                        riskReason = payload.optString("reason", "Requires approval.")
                    )
                )
                "done" -> current.copy(
                    isRunning = false,
                    statusLabel = "Done",
                    steps = current.steps + ActionStep("done-${current.steps.size}", text, status = StepStatus.DONE)
                )
                else -> current.copy(
                    steps = current.steps + ActionStep("ev-${current.steps.size}", text, status = StepStatus.DONE)
                )
            }
        }
    }

    override fun onError(error: String) {
        _state.update { it.copy(errorMessage = error, isRunning = false) }
    }

    override fun onCleared() {
        simJob?.cancel()
        client.disconnect()
        super.onCleared()
    }
}
