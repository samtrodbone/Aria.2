package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianCanvas

data class SensorPermissionUiState(
    val cameraGranted: Boolean = false,
    val micGranted: Boolean = false,
    val cameraPermanentlyDenied: Boolean = false,
    val micPermanentlyDenied: Boolean = false
) {
    val allGranted: Boolean get() = cameraGranted && micGranted
}

@Composable
fun SensorPermissionsDialog(
    permissionState: SensorPermissionUiState,
    onRequestBoth: () -> Unit,
    onRequestCamera: () -> Unit,
    onRequestMic: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val bothRemainingPermanentlyDenied =
        (!permissionState.cameraGranted && permissionState.cameraPermanentlyDenied || permissionState.cameraGranted) &&
            (!permissionState.micGranted && permissionState.micPermanentlyDenied || permissionState.micGranted) &&
            !permissionState.allGranted

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = AlphaCyan,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.permissions_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.permissions_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                PermissionSensorRow(
                    title = "Camera (Live Vision)",
                    rationale = stringResource(R.string.camera_permission_rationale),
                    icon = Icons.Rounded.Videocam,
                    accentColor = AlphaCyan,
                    granted = permissionState.cameraGranted,
                    permanentlyDenied = permissionState.cameraPermanentlyDenied,
                    buttonTag = "dialog_grant_camera_button",
                    onAction = {
                        if (permissionState.cameraPermanentlyDenied) onOpenSettings()
                        else onRequestCamera()
                    }
                )

                PermissionSensorRow(
                    title = "Microphone (Continuous Voice)",
                    rationale = stringResource(R.string.mic_permission_rationale),
                    icon = Icons.Rounded.Mic,
                    accentColor = ArbiterEmerald,
                    granted = permissionState.micGranted,
                    permanentlyDenied = permissionState.micPermanentlyDenied,
                    buttonTag = "dialog_grant_mic_button",
                    onAction = {
                        if (permissionState.micPermanentlyDenied) onOpenSettings()
                        else onRequestMic()
                    }
                )
            }
        },
        confirmButton = {
            if (bothRemainingPermanentlyDenied) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_open_settings_button")
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.permissions_open_settings))
                }
            } else if (!permissionState.allGranted) {
                Button(
                    onClick = onRequestBoth,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlphaCyan,
                        contentColor = ObsidianCanvas
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_grant_both_button")
                ) {
                    Text(
                        text = stringResource(R.string.permissions_grant_all),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_done_button")
                ) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_dismiss_permissions_button")
            ) {
                Text(stringResource(R.string.permissions_continue_standby))
            }
        }
    )
}

@Composable
private fun PermissionSensorRow(
    title: String,
    rationale: String,
    icon: ImageVector,
    accentColor: Color,
    granted: Boolean,
    permanentlyDenied: Boolean,
    buttonTag: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) ArbiterEmerald.copy(alpha = 0.6f)
            else if (permanentlyDenied) ConscienceCoral.copy(alpha = 0.6f)
            else GlassBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (granted) ArbiterEmerald else accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (granted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Granted",
                            tint = ArbiterEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Granted",
                            style = MaterialTheme.typography.labelMedium,
                            color = ArbiterEmerald
                        )
                    }
                } else {
                    Text(
                        text = if (permanentlyDenied) "Blocked" else "Required",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (permanentlyDenied) ConscienceCoral else BetaAmber
                    )
                }
            }

            Text(
                text = rationale,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!granted) {
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(buttonTag)
                ) {
                    Text(
                        text = if (permanentlyDenied) {
                            stringResource(R.string.permissions_open_settings)
                        } else {
                            stringResource(R.string.grant_permission)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MissingPermissionStrip(
    hasCamera: Boolean,
    hasMic: Boolean,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (hasCamera && hasMic) return

    val missingText = when {
        !hasCamera && !hasMic -> "Camera & Microphone permissions needed for live awareness"
        !hasCamera -> "Camera permission needed for object recognition & scene translation"
        else -> "Microphone permission needed for continuous voice listening"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = BetaAmber.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth().testTag("missing_permission_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = BetaAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = missingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(
                onClick = onOpenPermissions,
                modifier = Modifier.heightIn(min = 48.dp).testTag("open_permissions_dialog_button")
            ) {
                Text(
                    text = "Allow",
                    style = MaterialTheme.typography.labelLarge,
                    color = BetaAmber
                )
            }
        }
    }
}
