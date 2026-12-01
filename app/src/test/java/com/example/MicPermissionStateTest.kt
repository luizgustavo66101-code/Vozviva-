package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MicPermissionStateTest {

    @Test
    fun `check manifest declares internet and audio permissions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageManager = context.packageManager
        val packageInfo = packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        val requestedPermissions = packageInfo.requestedPermissions?.toList() ?: emptyList()

        assertTrue("Manifest must declare RECORD_AUDIO", requestedPermissions.contains(Manifest.permission.RECORD_AUDIO))
        assertTrue("Manifest must declare INTERNET", requestedPermissions.contains(Manifest.permission.INTERNET))
        assertTrue("Manifest must declare ACCESS_NETWORK_STATE", requestedPermissions.contains(Manifest.permission.ACCESS_NETWORK_STATE))
        assertTrue("Manifest must declare VIBRATE", requestedPermissions.contains(Manifest.permission.VIBRATE))
        assertTrue("Manifest must declare MODIFY_AUDIO_SETTINGS", requestedPermissions.contains(Manifest.permission.MODIFY_AUDIO_SETTINGS))
    }

    @Test
    fun `granting record audio permission updates permission check`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = shadowOf(app)

        shadowApp.grantPermissions(Manifest.permission.RECORD_AUDIO)

        val isGranted = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        assertTrue(isGranted)
    }

    @Test
    fun `denying record audio permission reports not granted`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = shadowOf(app)

        shadowApp.denyPermissions(Manifest.permission.RECORD_AUDIO)

        val isGranted = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        assertFalse(isGranted)
    }
}
