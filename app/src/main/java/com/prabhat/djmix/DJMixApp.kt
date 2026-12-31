package com.prabhat.djmix

import android.app.Application
import com.prabhat.djmix.audio.PcmTrack
import dagger.hilt.android.HiltAndroidApp

/**
 * The Application class. @HiltAndroidApp makes Hilt generate the app-wide dependency container here; every
 * @AndroidEntryPoint (MainActivity, LoadScreenFragment) and @HiltViewModel then gets its @Inject fields from it.
 */
@HiltAndroidApp
class DJMixApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PcmTrack.sweep(this) // a few renames and deletes, before any screen or prep job can ask for a track
    }
}
