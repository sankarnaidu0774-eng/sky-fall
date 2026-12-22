package com.skyfall.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skyfall.android.protocol.ActionStep
import com.skyfall.android.protocol.AgentMode
import com.skyfall.android.protocol.StepStatus
import com.skyfall.android.theme.SkyFallBlue
import com.skyfall.android.theme.SkyFallBorder
import com.skyfall.android.theme.SkyFallCyan
import com.skyfall.android.theme.SkyFallError
import com.skyfall.android.theme.SkyFallMuted
import com.skyfall.android.theme.SkyFallObsidian
import com.skyfall.android.theme.SkyFallSuccess
import com.skyfall.android.theme.SkyFallSurface
import com.skyfall.android.theme.SkyFallSurfaceElevated
import com.skyfall.android.theme.SkyFallText
import com.skyfall.android.theme.SkyFallWarning

@Composable
fun SkyFallApp(
    onVoiceClick: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    accessibilityEnabled: Boolean,
    licenseText: String,
    vm: SkyFallViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    var showApiKey by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = SkyFallObsidian
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar matching Freefall's compact popover header with Sky-Fall identity
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkyFallLogoMark(modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Sky-Fall",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = SkyFallText
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dotColor = when {
                        state.pendingConfirm != null -> SkyFallWarning
                        state.isConnected -> SkyFallSuccess
                        state.isRunning -> SkyFallCyan
                        else -> SkyFallMuted
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = state.statusLabel,
                        fontSize = 12.sp,
                        color = SkyFallMuted
                    )
                    IconButton(onClick = { vm.toggleSettings(!state.showSettings) }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = SkyFallMuted
                        )
                    }
                }
            }

            // Voice + Command bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SkyFallSurface)
                    .border(1.dp, SkyFallBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SkyFallBlue.copy(alpha = 0.16f))
                        .border(1.5.dp, SkyFallBlue, CircleShape)
                        .clickable { onVoiceClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Speak command",
                        tint = SkyFallCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                OutlinedTextField(
                    value = state.commandText,
                    onValueChange = vm::setCommandText,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text("Ask Sky-Fall to do something", fontSize = 13.sp, color = SkyFallMuted)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { vm.runCommand() })
                )
            }

            // Mode segmented control (Dry-run / Confirm / Drive)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SkyFallSurface)
                    .border(1.dp, SkyFallBorder, RoundedCornerShape(10.dp))
                    .padding(3.dp)
            ) {
                AgentMode.entries.forEach { mode ->
                    val selected = state.mode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) SkyFallSurfaceElevated else SkyFallSurface)
                            .clickable { vm.setMode(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) SkyFallText else SkyFallMuted
                        )
                    }
                }
            }
            Text(
                text = state.mode.description,
                fontSize = 12.sp,
                color = SkyFallMuted
            )

            // Quick preset chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickChip("Scroll down") { vm.runCommand("Scroll down") }
                QuickChip("Open settings") { vm.runCommand("Open Settings") }
                QuickChip("Clear cache") { vm.runCommand("Delete cache files") }
            }

            // Settings drawer (inline expandable card)
            if (state.showSettings) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SkyFallSurface)
                        .border(1.dp, SkyFallBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Google API Key & Brain", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = SkyFallText)
                    OutlinedTextField(
                        value = state.googleApiKey,
                        onValueChange = vm::setGoogleApiKey,
                        label = { Text("Google API Key (GEMINI_API_KEY)", fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle key visibility",
                                    tint = SkyFallMuted
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.brainUrl,
                        onValueChange = vm::setBrainUrl,
                        label = { Text("Desktop Brain WebSocket URL", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.provider,
                        onValueChange = vm::setProvider,
                        label = { Text("Model Provider", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (state.isConnected) vm.disconnectBrain() else vm.connectBrain() },
                            colors = ButtonDefaults.buttonColors(containerColor = SkyFallBlue)
                        ) {
                            Text(if (state.isConnected) "Disconnect" else "Connect Brain", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onOpenAccessibilitySettings) {
                            Text(
                                if (accessibilityEnabled) "Accessibility On" else "Enable Access",
                                fontSize = 12.sp
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sky-Fall v0.3.0 • MIT License",
                            fontSize = 11.sp,
                            color = SkyFallMuted
                        )
                        TextButton(onClick = { vm.toggleLicenseDialog(true) }) {
                            Text("View License", fontSize = 12.sp, color = SkyFallCyan)
                        }
                    }
                }
            }

            if (state.showLicenseDialog) {
                AlertDialog(
                    onDismissRequest = { vm.toggleLicenseDialog(false) },
                    containerColor = SkyFallSurface,
                    title = {
                        Text("MIT License — Sky-Fall", color = SkyFallText, fontWeight = FontWeight.SemiBold)
                    },
                    text = {
                        Text(
                            text = licenseText,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = SkyFallMuted,
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { vm.toggleLicenseDialog(false) }) {
                            Text("Close", color = SkyFallCyan)
                        }
                    }
                )
            }

            // Error notice
            state.errorMessage?.let { err ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SkyFallError.copy(alpha = 0.14f))
                        .border(1.dp, SkyFallError, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(err, fontSize = 12.sp, color = SkyFallError, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::clearError) { Text("Dismiss", fontSize = 12.sp) }
                }
            }

            // Safety Confirmation Card
            state.pendingConfirm?.let { confirm ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SkyFallSurfaceElevated)
                        .border(1.dp, SkyFallWarning, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = SkyFallWarning, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Safety Gate Confirmation", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SkyFallText)
                    }
                    Text(confirm.summary, fontSize = 13.sp, color = SkyFallText)
                    Text(confirm.riskReason, fontSize = 12.sp, color = SkyFallMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.resolveConfirmation(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = SkyFallBlue)
                        ) {
                            Text("Allow Once", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { vm.resolveConfirmation(false) }) {
                            Text("Cancel", fontSize = 12.sp)
                        }
                    }
                }
            }

            HorizontalDivider(color = SkyFallBorder)

            // Live Timeline Card ("Now")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Now", fontSize = 12.sp, color = SkyFallMuted, fontWeight = FontWeight.Medium)
                if (state.isRunning) {
                    OutlinedButton(onClick = vm::stop) {
                        Icon(Icons.Default.Stop, contentDescription = null, tint = SkyFallError, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", fontSize = 12.sp, color = SkyFallText)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SkyFallSurface)
                    .border(1.dp, SkyFallBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                if (state.lastTaskTitle.isNotEmpty()) {
                    Text(
                        text = state.lastTaskTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SkyFallText
                    )
                    Spacer(Modifier.height(10.dp))
                }

                if (state.steps.isEmpty()) {
                    Text(
                        text = "Tap the mic or type a command to run Sky-Fall. Works offline in Demo mode or connected to `sky-fall serve`.",
                        fontSize = 13.sp,
                        color = SkyFallMuted
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.steps, key = { it.id }) { step ->
                            StepRow(step)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(SkyFallSurface)
            .border(1.dp, SkyFallBorder, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text = label, fontSize = 12.sp, color = SkyFallText)
    }
}

@Composable
private fun StepRow(step: ActionStep) {
    val ringColor = when (step.status) {
        StepStatus.DONE -> SkyFallBlue
        StepStatus.ACTIVE -> SkyFallCyan
        StepStatus.BLOCKED -> SkyFallWarning
        StepStatus.PENDING -> SkyFallBorder
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (step.status == StepStatus.DONE) SkyFallBlue.copy(alpha = 0.2f) else SkyFallObsidian)
                    .border(1.5.dp, ringColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (step.status == StepStatus.DONE) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = SkyFallCyan,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = step.title,
                fontSize = 13.sp,
                color = if (step.status == StepStatus.PENDING) SkyFallMuted else SkyFallText,
                fontWeight = if (step.status == StepStatus.ACTIVE || step.status == StepStatus.BLOCKED) {
                    FontWeight.SemiBold
                } else FontWeight.Normal
            )
        }
        if (step.elapsedLabel.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = step.elapsedLabel,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = if (step.status == StepStatus.BLOCKED) SkyFallWarning else SkyFallMuted
            )
        }
    }
}
