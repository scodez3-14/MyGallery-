package com.fastgallery.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastgallery.app.data.PermissionHelper
import com.fastgallery.app.ui.GalleryViewModel
import com.fastgallery.app.ui.components.GalleryRootScreen
import com.fastgallery.app.ui.theme.FastGalleryTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GalleryViewModel by viewModels()
    private lateinit var legacyCredentialLauncher: ActivityResultLauncher<android.content.Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Sync synchronously before first frame to prevent any 1-frame permission UI flash.
        syncPermissions()

        legacyCredentialLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                viewModel.onVaultAuthenticated()
            }
        }

        setContent {
            FastGalleryTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    syncPermissions()
                }

                DisposableEffect(this@MainActivity) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> syncPermissions()
                            Lifecycle.Event.ON_STOP -> viewModel.lockVault()
                            else -> Unit
                        }
                    }
                    lifecycle.addObserver(observer)
                    onDispose {
                        lifecycle.removeObserver(observer)
                    }
                }

                GalleryRootScreen(
                    state = state,
                    onRequestPermission = {
                        permissionLauncher.launch(PermissionHelper.requiredMediaPermissions())
                    },
                    onSelectTab = viewModel::selectTab,
                    onOpenAlbum = viewModel::openAlbum,
                    onCloseAlbum = viewModel::closeAlbum,
                    onOpenLibrarySection = viewModel::openLibrarySection,
                    onCloseLibrarySection = viewModel::closeLibrarySection,
                    onAuthenticateVault = ::authenticateLockedVault,
                    onCycleColumns = viewModel::cycleGridColumns,
                    onPinchColumns = viewModel::setGridColumns,
                    onCellSizeComputed = viewModel::updateCellSizePx,
                    onOpenViewer = viewModel::openViewer,
                    onCloseViewer = viewModel::closeViewer,
                    onPhotoFavoriteChanged = viewModel::onPhotoFavoriteChanged,
                    onPhotoMovedToTrash = viewModel::onPhotoMovedToTrash,
                    onPhotoRestoredFromTrash = viewModel::onPhotoRestoredFromTrash,
                    onTrashPhotoDeletedForever = viewModel::onTrashPhotoDeletedForever,
                    onTrashEmptied = viewModel::onTrashEmptied,
                    onLockPhoto = viewModel::lockPhoto,
                    onUnlockLockedPhoto = viewModel::unlockLockedPhoto,
                    onDeleteLegacyLockedPhotoForever = viewModel::deleteLegacyLockedPhotoForever
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun authenticateLockedVault() {
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard != null && !keyguard.isDeviceSecure) {
            viewModel.onVaultAuthenticated()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val biometricManager = getSystemService(BiometricManager::class.java)
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            val canAuth = biometricManager?.canAuthenticate(authenticators)
            if (canAuth == BiometricManager.BIOMETRIC_SUCCESS) {
                val prompt = BiometricPrompt.Builder(this)
                    .setTitle("Locked Folder")
                    .setSubtitle("Authenticate to view locked photos")
                    .setAllowedAuthenticators(authenticators)
                    .build()
                prompt.authenticate(
                    CancellationSignal(),
                    mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            runOnUiThread { viewModel.onVaultAuthenticated() }
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                                errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                            ) {
                                runOnUiThread {
                                    Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                )
                return
            }
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            val prompt = BiometricPrompt.Builder(this)
                .setTitle("Locked Folder")
                .setSubtitle("Authenticate to view locked photos")
                .setDeviceCredentialAllowed(true)
                .build()
            prompt.authenticate(
                CancellationSignal(),
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        runOnUiThread { viewModel.onVaultAuthenticated() }
                    }
                }
            )
            return
        }

        val intent = keyguard?.createConfirmDeviceCredentialIntent(
            "Locked Folder",
            "Authenticate to view locked photos"
        )
        if (intent != null) {
            legacyCredentialLauncher.launch(intent)
        } else {
            viewModel.onVaultAuthenticated()
        }
    }

    private fun syncPermissions() {
        viewModel.updatePermissionStatus(PermissionHelper.checkStatus(this))
    }
}
