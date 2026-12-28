package com.example.ui.viewmodel

import android.content.ComponentName
import androidx.test.core.app.ApplicationProvider
import com.example.GalaApplication
import com.example.playback.GalaPlaybackService
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = GalaApplication::class)
class GalaViewModelInitTest {

    @Test
    fun galaViewModelInitializesFontStoreBeforeInitBlockRuns() {
        val app = ApplicationProvider.getApplicationContext<GalaApplication>()
        // Prevent Robolectric's default bindService stub from passing a null ComponentName to Media3.
        shadowOf(app).declareComponentUnbindable(ComponentName(app, GalaPlaybackService::class.java))

        val vm = GalaViewModel(app)
        ShadowLooper.idleMainLooper()

        assertNotNull("customFontStore must be initialized before init runs", vm.customFontStore)
        assertNotNull("customFonts StateFlow must be initialized before init runs", vm.customFonts)
        assertNotNull("protocol69CustomSlides StateFlow must be initialized", vm.protocol69CustomSlides)
    }
}
