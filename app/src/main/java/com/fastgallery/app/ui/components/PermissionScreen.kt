package com.fastgallery.app.ui.components

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fastgallery.app.data.PermissionHelper

@Composable
fun PermissionOnboardingScreen(
    hasImageAccess: Boolean,
    hasVideoAccess: Boolean,
    isPartialAccess: Boolean,
    canManageMedia: Boolean,
    isDeviceSecure: Boolean,
    onRequestMediaPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = GalleryIcons.Library,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Welcome",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 26.sp,
                fontWeight = FontWeight.Normal
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Prism",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        PermissionsGroupedSections(
            hasImageAccess = hasImageAccess,
            hasVideoAccess = hasVideoAccess,
            isPartialAccess = isPartialAccess,
            canManageMedia = canManageMedia,
            isDeviceSecure = isDeviceSecure,
            onRequestMediaPermission = onRequestMediaPermission
        )

        Spacer(modifier = Modifier.weight(1f, fill = true))
        Spacer(modifier = Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilledTonalButton(
                onClick = { PermissionHelper.openAppSettings(context) },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text(
                    text = "Settings",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Button(
                onClick = onRequestMediaPermission,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text(
                    text = "Get Started",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun PermissionsSheetContent(
    hasImageAccess: Boolean,
    hasVideoAccess: Boolean,
    isPartialAccess: Boolean,
    canManageMedia: Boolean,
    isDeviceSecure: Boolean,
    onRequestMediaPermission: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Text(
            text = "Permissions",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Manage how Prism accesses your photos and videos.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        PermissionsGroupedSections(
            hasImageAccess = hasImageAccess,
            hasVideoAccess = hasVideoAccess,
            isPartialAccess = isPartialAccess,
            canManageMedia = canManageMedia,
            isDeviceSecure = isDeviceSecure,
            onRequestMediaPermission = onRequestMediaPermission
        )
    }
}

@Composable
private fun PermissionsGroupedSections(
    hasImageAccess: Boolean,
    hasVideoAccess: Boolean,
    isPartialAccess: Boolean,
    canManageMedia: Boolean,
    isDeviceSecure: Boolean,
    onRequestMediaPermission: () -> Unit
) {
    val context = LocalContext.current

    Column {
        Text(
            text = "Required",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)
        )

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                PermissionGroupRow(
                    icon = GalleryIcons.Photos,
                    title = "Read Media Images",
                    description = "Allows the app to show your images",
                    isGranted = hasImageAccess && !isPartialAccess,
                    statusLabel = when {
                        isPartialAccess -> "Limited"
                        hasImageAccess -> "Granted"
                        else -> null
                    },
                    onClick = {
                        if (isPartialAccess) PermissionHelper.openAppSettings(context)
                        else onRequestMediaPermission()
                    }
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
                PermissionGroupRow(
                    icon = Icons.Rounded.PlayArrow,
                    title = "Read Media Videos",
                    description = "Allows the app to show your videos",
                    isGranted = hasVideoAccess && !isPartialAccess,
                    statusLabel = when {
                        isPartialAccess -> "Limited"
                        hasVideoAccess -> "Granted"
                        else -> null
                    },
                    onClick = {
                        if (isPartialAccess) PermissionHelper.openAppSettings(context)
                        else onRequestMediaPermission()
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Optional",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)
        )

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PermissionGroupRow(
                        icon = Icons.Rounded.Delete,
                        title = "Media Management",
                        description = "Trash, restore, and favorite without system popups",
                        isGranted = canManageMedia,
                        statusLabel = if (canManageMedia) "Granted" else null,
                        onClick = { PermissionHelper.openManageMediaSettings(context) }
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }

                PermissionGroupRow(
                    icon = GalleryIcons.Lock,
                    title = "Device Lock",
                    description = "Protects your Locked folder with fingerprint or PIN",
                    isGranted = isDeviceSecure,
                    statusLabel = if (isDeviceSecure) "Active" else "Not set",
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        } catch (_: Throwable) {
                            PermissionHelper.openAppSettings(context)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PermissionGroupRow(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    statusLabel: String?,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }

        if (isGranted) {
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = statusLabel,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else if (statusLabel != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = statusLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
