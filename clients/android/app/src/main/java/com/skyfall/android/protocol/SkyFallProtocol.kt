package com.skyfall.android.protocol

import org.json.JSONObject

enum class AgentMode(val wireName: String, val label: String, val description: String) {
    DRY_RUN("dry-run", "Dry-run", "Plans and previews actions. Nothing is tapped on screen."),
    CONFIRM("confirm", "Confirm", "Asks before executing risky or destructive gestures."),
    DRIVE("live", "Drive", "Executes actions through the Accessibility service.");

    companion object {
        fun fromWire(value: String): AgentMode =
            entries.firstOrNull { it.wireName == value } ?: DRY_RUN
    }
}

enum class StepStatus {
    DONE,
    ACTIVE,
    PENDING,
    BLOCKED
}

data class ActionStep(
    val id: String,
    val title: String,
    val detail: String = "",
    val elapsedLabel: String = "",
    val status: StepStatus = StepStatus.PENDING
)

data class PendingConfirmation(
    val actionId: String,
    val summary: String,
    val riskReason: String
)

/**
 * Helpers for Sky-Fall brain wire protocol v1 (JSON over WebSocket).
 */
object SkyFallProtocol {
    const val PROTOCOL_VERSION = 1

    fun buildHello(clientName: String = "skyfall-android", version: String = "0.3.0"): String {
        return JSONObject().apply {
            put("type", "hello")
            put("version", PROTOCOL_VERSION)
            put("client", clientName)
            put("client_version", version)
            put("platform", "android")
        }.toString()
    }

    fun buildRequest(text: String, mode: AgentMode, provider: String): String {
        return JSONObject().apply {
            put("type", "request")
            put("text", text)
            put("mode", mode.wireName)
            put("provider", provider)
        }.toString()
    }

    fun buildConfirm(actionId: String, approved: Boolean): String {
        return JSONObject().apply {
            put("type", "confirm_response")
            put("action_id", actionId)
            put("approved", approved)
        }.toString()
    }

    fun buildStop(): String {
        return JSONObject().apply {
            put("type", "stop")
        }.toString()
    }
}
