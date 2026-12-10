package com.fastgallery.app.data

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat

@Immutable
data class PermissionStatus(
    val hasMediaAccess: Boolean,
    val hasImageAccess: Boolean,
    val hasVideoAccess: Boolean,
    val isPartialAccess: Boolean,
    val canManageMedia: Boolean,
    val isDeviceSecure: Boolean
) {
    val needsVideoPermission: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            hasImageAccess && !hasVideoAccess && !isPartialAccess
}

object PermissionHelper {

    fun checkStatus(context: Context): PermissionStatus {
        val hasImages: Boolean
        val hasVideos: Boolean
        val isPartial: Boolean

        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val img = isGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
                val vid = isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
                val partial = (!img && !vid) && isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                hasImages = img || partial
                hasVideos = vid || partial
                isPartial = partial
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                hasImages = isGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
                hasVideos = isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
                isPartial = false
            }
            else -> {
                val storage = isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                hasImages = storage
                hasVideos = storage
                isPartial = false
            }
        }

        val hasAccess = hasImages || hasVideos || isPartial

        val canManageMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaStore.canManageMedia(context)
        } else {
            false
        }

        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceSecure = keyguard?.isDeviceSecure ?: false

        return PermissionStatus(
            hasMediaAccess = hasAccess,
            hasImageAccess = hasImages,
            hasVideoAccess = hasVideos,
            isPartialAccess = isPartial,
            canManageMedia = canManageMedia,
            isDeviceSecure = isDeviceSecure
        )
    }

    fun requiredMediaPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openManageMediaSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Throwable) {
                openAppSettings(context)
            }
        } else {
            openAppSettings(context)
        }
    }

    private fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }
}
