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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fastgallery.app.data.PermissionHelper

@Composable
fun PermissionOnboardingScreen(
    hasMediaAccess: Boolean,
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
            .padding(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
        ) {
            Icon(
                imageVector = GalleryIcons.Photos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Permissions",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 26.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Grant photo & video access to load your library. Optional permissions can be configured anytime.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        PermissionsItemsList(
            hasMediaAccess = hasMediaAccess,
            hasVideoAccess = hasVideoAccess,
            isPartialAccess = isPartialAccess,
            canManageMedia = canManageMedia,
            isDeviceSecure = isDeviceSecure,
            onRequestMediaPermission = onRequestMediaPermission
        )

        Spacer(modifier = Modifier.weight(1f, fill = true))
        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onRequestMediaPermission,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(
                text = "Allow Media Access",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = { PermissionHelper.openAppSettings(context) },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = "Open App Settings",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun PermissionsSheetContent(
    hasMediaAccess: Boolean,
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
            text = "Manage how Prism accesses your device media.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        PermissionsItemsList(
            hasMediaAccess = hasMediaAccess,
            hasVideoAccess = hasVideoAccess,
            isPartialAccess = isPartialAccess,
            canManageMedia = canManageMedia,
            isDeviceSecure = isDeviceSecure,
            onRequestMediaPermission = onRequestMediaPermission
        )
    }
}

@Composable
private fun PermissionsItemsList(
    hasMediaAccess: Boolean,
    hasVideoAccess: Boolean,
    isPartialAccess: Boolean,
    canManageMedia: Boolean,
    isDeviceSecure: Boolean,
    onRequestMediaPermission: () -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PermissionRowCard(
            icon = GalleryIcons.Photos,
            title = "Photos & Videos",
            description = "Required to browse your photos, videos, albums, and favorites.",
            statusText = when {
                !hasMediaAccess -> "Required"
                isPartialAccess -> "Selected only"
                !hasVideoAccess -> "Photos only"
                else -> "Granted"
            },
            isGranted = hasMediaAccess && hasVideoAccess && !isPartialAccess,
            onClick = {
                if (isPartialAccess) {
                    PermissionHelper.openAppSettings(context)
                } else {
                    onRequestMediaPermission()
                }
            }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionRowCard(
                icon = Icons.Rounded.Delete,
                title = "Media Management",
                description = "Optional • Move to Bin, restore, and favorite without system confirmation popups.",
                statusText = if (canManageMedia) "Granted" else "Optional",
                isGranted = canManageMedia,
                onClick = { PermissionHelper.openManageMediaSettings(context) }
            )
        }

        PermissionRowCard(
            icon = GalleryIcons.Lock,
            title = "Device Lock",
            description = "Protects your Locked folder with fingerprint, face, or PIN.",
            statusText = if (isDeviceSecure) "Active" else "Not set",
            isGranted = isDeviceSecure,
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

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    statusText: String,
    isGranted: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isGranted) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Rounded.Check else icon,
                    contentDescription = null,
                    tint = if (isGranted) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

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
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            val pillBg: Color
            val pillFg: Color
            if (isGranted) {
                pillBg = MaterialTheme.colorScheme.secondaryContainer
                pillFg = MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                pillBg = MaterialTheme.colorScheme.surfaceVariant
                pillFg = MaterialTheme.colorScheme.onSurfaceVariant
            }

            Surface(
                shape = CircleShape,
                color = pillBg
            ) {
                Text(
                    text = statusText,
                    color = pillFg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}
