package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.AppleBlue

class CameraPermissionState(
    val hasPermission: Boolean,
    val showDialog: Boolean,
    val isPermanentlyDenied: Boolean,
    private val launcher: ManagedActivityResultLauncher<String, Boolean>,
    private val pendingAction: MutableState<(() -> Unit)?>,
    val onDismissDialog: () -> Unit
) {
    fun runWithPermission(onGranted: () -> Unit) {
        if (hasPermission) {
            onGranted()
        } else {
            pendingAction.value = onGranted
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    fun retryRequest() {
        launcher.launch(Manifest.permission.CAMERA)
    }
}

@Composable
fun rememberCameraPermissionState(
    onPermissionGranted: (() -> Unit)? = null,
    onPermissionDenied: ((isPermanentlyDenied: Boolean) -> Unit)? = null
): CameraPermissionState {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var showDialog by remember { mutableStateOf(false) }
    var isPermanentlyDenied by remember { mutableStateOf(false) }
    val pendingAction = remember { mutableStateOf<(() -> Unit)?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val liveGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (liveGranted != hasPermission) {
                    hasPermission = liveGranted
                    if (liveGranted) {
                        showDialog = false
                        isPermanentlyDenied = false
                        val action = pendingAction.value
                        pendingAction.value = null
                        action?.invoke()
                        onPermissionGranted?.invoke()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
        if (isGranted) {
            showDialog = false
            isPermanentlyDenied = false
            val action = pendingAction.value
            pendingAction.value = null
            action?.invoke()
            onPermissionGranted?.invoke()
        } else {
            val shouldShowRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
            } ?: false
            isPermanentlyDenied = !shouldShowRationale
            showDialog = true
            onPermissionDenied?.invoke(isPermanentlyDenied)
        }
    }

    return remember(hasPermission, showDialog, isPermanentlyDenied) {
        CameraPermissionState(
            hasPermission = hasPermission,
            showDialog = showDialog,
            isPermanentlyDenied = isPermanentlyDenied,
            launcher = launcher,
            pendingAction = pendingAction,
            onDismissDialog = { showDialog = false }
        )
    }
}

@Composable
fun DynamicCameraPermissionHost(
    permissionState: CameraPermissionState,
    onOpenGalleryFallback: () -> Unit
) {
    if (permissionState.showDialog) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = permissionState.onDismissDialog,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = null,
                    tint = AppleBlue
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.permission_camera_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (permissionState.isPermanentlyDenied) {
                            R.string.permission_camera_permanently_denied_desc
                        } else {
                            R.string.permission_camera_desc
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.85f)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (permissionState.isPermanentlyDenied) {
                            permissionState.onDismissDialog()
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            ).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } else {
                            permissionState.retryRequest()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppleBlue),
                    modifier = Modifier.testTag("btn_camera_permission_confirm")
                ) {
                    Text(
                        text = stringResource(
                            if (permissionState.isPermanentlyDenied) {
                                R.string.permission_camera_open_settings
                            } else {
                                R.string.permission_camera_grant
                            }
                        ),
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        permissionState.onDismissDialog()
                        onOpenGalleryFallback()
                    },
                    modifier = Modifier.testTag("btn_camera_permission_gallery_fallback")
                ) {
                    Text(
                        text = stringResource(R.string.camera_lens_use_gallery),
                        color = AppleBlue
                    )
                }
            },
            containerColor = Color(0xFF141923),
            shape = RoundedCornerShape(22.dp)
        )
    }
}
