package com.reallanguage.app.core.app

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.ContextCompat
import org.junit.Assert.assertEquals

/** Only for isolated speaking routes with an injected NOT_AUDIO capture. Never opens system dialogs. */
internal open class FullSpeakingFixtureContext(isolated: Context) :
    ContextWrapper(isolated), ActivityResultRegistryOwner {
    private val originalPermission = ContextCompat.checkSelfPermission(isolated, Manifest.permission.RECORD_AUDIO)
    override fun getApplicationContext(): Context = this
    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        if (permission == Manifest.permission.RECORD_AUDIO) PackageManager.PERMISSION_GRANTED
        else super.checkPermission(permission, pid, uid)

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            error("The isolated speaking fixture must never launch a platform permission dialog")
        }
    }

    fun assertMicrophonePermissionUnchanged() {
        assertEquals("Never mutate the real microphone permission", originalPermission,
            ContextCompat.checkSelfPermission(baseContext, Manifest.permission.RECORD_AUDIO))
    }
}
