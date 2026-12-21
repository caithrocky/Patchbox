package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.VersionUtils
import com.example.ui.theme.LocalPatchBoxColors
import com.example.ui.theme.SpaceGroteskFamily
import kotlin.math.abs

private val glyphPalettes = listOf(
    Color(0xFF14533C) to Color(0xFF2B7A5B),
    Color(0xFF1F6A73) to Color(0xFF398C96),
    Color(0xFF9C5114) to Color(0xFFC9752B),
    Color(0xFF334E68) to Color(0xFF537596),
    Color(0xFF5B4A3F) to Color(0xFF816D5F),
    Color(0xFF3B5A40) to Color(0xFF588157),
    Color(0xFF2D4654) to Color(0xFF476A7E),
    Color(0xFF6B3F4A) to Color(0xFF955E6C)
)

@Composable
fun AppGlyphAvatar(
    appName: String,
    size: Dp = 48.dp,
    hasApk: Boolean = false,
    modifier: Modifier = Modifier
) {
    val paletteIndex = abs(appName.hashCode()) % glyphPalettes.size
    val (startColor, endColor) = glyphPalettes[paletteIndex]
    val initials = remember(appName) {
        val parts = appName.replace(Regex("[-_.]"), " ").trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
            parts.size == 1 -> parts[0].first().uppercaseChar().toString()
            else -> "PB"
        }
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.28f))
                .background(Brush.linearGradient(listOf(startColor, endColor))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color(0xFFF6F4EF),
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                style = if (size >= 52.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
            )
        }
        if (hasApk) {
            Surface(
                modifier = Modifier
                    .size(18.dp)
                    .align(Alignment.BottomEnd),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, LocalPatchBoxColors.current.cardBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Android,
                        contentDescription = "Android APK available",
                        tint = LocalPatchBoxColors.current.success,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AppVersionStatusBadge(
    hasUpdate: Boolean,
    isInstalled: Boolean,
    isPinned: Boolean,
    isPrerelease: Boolean,
    hasApk: Boolean
) {
    val ext = LocalPatchBoxColors.current
    when {
        isPinned -> StatusPill(
            label = "Pinned",
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = Icons.Rounded.PushPin
        )
        hasUpdate -> StatusPill(
            label = "Update",
            containerColor = ext.updateBadgeBg,
            contentColor = ext.updateBadgeFg,
            icon = Icons.Rounded.SystemUpdateAlt
        )
        isInstalled -> StatusPill(
            label = "Up to date",
            containerColor = ext.upToDateBg,
            contentColor = ext.upToDateFg,
            icon = Icons.Rounded.CheckCircle
        )
        isPrerelease -> StatusPill(
            label = "Pre-release",
            containerColor = ext.updateBadgeBg,
            contentColor = ext.updateBadgeFg
        )
        hasApk -> StatusPill(
            label = "APK Ready",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = Icons.Rounded.Android
        )
    }
}

@Composable
fun LanguageDot(language: String, modifier: Modifier = Modifier) {
    if (language.isBlank()) return
    val color = remember(language) {
        when (language.lowercase()) {
            "kotlin" -> Color(0xFFA97BFF)
            "java" -> Color(0xFFB07219)
            "python" -> Color(0xFF3572A5)
            "javascript" -> Color(0xFFE0C038)
            "typescript" -> Color(0xFF3178C6)
            "dart" -> Color(0xFF00B4AB)
            "swift" -> Color(0xFFF05138)
            "go" -> Color(0xFF00ADD8)
            "rust" -> Color(0xFFDEA584)
            "c++" -> Color(0xFFF34B7D)
            "c#" -> Color(0xFF178600)
            "html" -> Color(0xFFE34C26)
            "css" -> Color(0xFF563D7C)
            "shell" -> Color(0xFF5FA04E)
            else -> Color(0xFF6B7B72)
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = language,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun ErrorNoticeBanner(
    message: String,
    onDismiss: () -> Unit,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("error_retry_button")
                ) {
                    Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            TextButton(onClick = onDismiss) {
                Text("OK", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
fun EmptyShelfState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = androidx.compose.ui.graphics.Color(0xFFF6F4EF),
            border = BorderStroke(1.dp, LocalPatchBoxColors.current.cardBorder),
            tonalElevation = 1.dp
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_shelf),
                contentDescription = "Empty app shelf illustration",
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(164.dp),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onAction,
                modifier = Modifier.testTag("empty_state_action")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun AddRepoDialog(
    isBusy: Boolean,
    errorText: String?,
    onDismiss: () -> Unit,
    onAdd: (owner: String, repo: String) -> Unit
) {
    var rawInput by remember { mutableStateOf("") }
    val parsed = remember(rawInput) { VersionUtils.parseOwnerRepo(rawInput) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Track a GitHub Repository") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a GitHub repo URL or type owner/repo to keep its releases in your PatchBox shelf.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    label = { Text("owner/repo or URL") },
                    placeholder = { Text("caithrocky/my-app") },
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_repo_input")
                )
                if (rawInput.isNotBlank() && parsed == null) {
                    Text(
                        text = "Use format owner/repo or https://github.com/owner/repo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let { (o, r) -> onAdd(o, r) } },
                enabled = parsed != null && !isBusy,
                modifier = Modifier.testTag("confirm_add_repo_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Add Repo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MarkInstalledDialog(
    appName: String,
    currentInstalled: String?,
    suggestedTag: String?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit
) {
    var versionText by remember { mutableStateOf(suggestedTag ?: currentInstalled.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Track Installed Version") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Save the version of $appName currently installed on this device so PatchBox highlights future updates.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = versionText,
                    onValueChange = { versionText = it },
                    label = { Text("Version tag") },
                    placeholder = { Text("v1.0.0") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("installed_version_input")
                )
                if (!currentInstalled.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onSave(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Installed Status")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(versionText.trim().takeIf { it.isNotEmpty() }) },
                enabled = versionText.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_installed_version_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
