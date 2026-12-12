package com.rovian.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.rovian.capture.data.LibraryPictures
import com.rovian.capture.data.LocalPictures
import com.rovian.capture.data.MediaLibrary
import com.rovian.capture.data.Photo
import com.rovian.capture.ui.CaptureApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var photos by mutableStateOf<List<Photo>?>(null)
    private var granted by mutableStateOf(false)
    private var partial by mutableStateOf(false)
    private lateinit var library: MediaLibrary

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        library = MediaLibrary(this)
        val pictures = LibraryPictures(this)
        setContent {
            val clock by produceState(0f) { val s = withFrameNanos { it }; while (true) withFrameNanos { value = (it - s) / 1e9f } }
            CompositionLocalProvider(LocalPictures provides pictures) {
                CaptureApp(photos, granted, partial, clock, onAllow = { ask.launch(wanted()) }, onCamera = {
                    runCatching { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
                })
            }
        }
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun wanted(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED, Manifest.permission.ACCESS_MEDIA_LOCATION)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.ACCESS_MEDIA_LOCATION)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.ACCESS_MEDIA_LOCATION)
    }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    /** Full access, or (Android 14+) the photos you picked; either way we show what we're allowed to see. */
    private fun refresh() {
        val full = when {
            Build.VERSION.SDK_INT >= 33 -> has(Manifest.permission.READ_MEDIA_IMAGES)
            else -> has(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val picked = Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        granted = full || picked
        partial = !full && picked
        if (granted) lifecycleScope.launch { photos = runCatching { library.load() }.getOrDefault(emptyList()) }
    }
}
