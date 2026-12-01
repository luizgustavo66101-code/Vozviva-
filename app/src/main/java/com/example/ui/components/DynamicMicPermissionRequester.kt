package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class MicPermissionState(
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
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun retryRequest() {
        launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
}

@Composable
fun rememberMicPermissionState(
    onPermissionGranted: (() -> Unit)? = null,
    onPermissionDenied: ((isPermanentlyDenied: Boolean) -> Unit)? = null
): MicPermissionState {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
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
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (liveGranted != hasPermission) {
                    hasPermission = liveGranted
                    if (liveGranted) {
                        showDialog = false
                        isPermanentlyDenied = false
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
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
            } ?: false

            isPermanentlyDenied = !shouldShowRationale
            showDialog = true
            onPermissionDenied?.invoke(isPermanentlyDenied)
        }
    }

    return remember(hasPermission, showDialog, isPermanentlyDenied) {
        MicPermissionState(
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
fun DynamicMicPermissionHost(
    permissionState: MicPermissionState
) {
    if (permissionState.showDialog) {
        MicPermissionErrorDialog(
            isPermanentlyDenied = permissionState.isPermanentlyDenied,
            onRetryPermission = {
                permissionState.retryRequest()
            },
            onDismiss = {
                permissionState.onDismissDialog()
            }
        )
    }
}
