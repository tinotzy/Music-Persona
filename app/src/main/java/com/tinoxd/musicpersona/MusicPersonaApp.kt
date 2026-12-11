package com.tinoxd.musicpersona

import android.app.Application
import androidx.media3.common.util.UnstableApi
import com.tinoxd.musicpersona.data.LocalMusicRepository
import com.tinoxd.musicpersona.data.Prefs
import com.tinoxd.musicpersona.data.remote.MusicApi
import com.tinoxd.musicpersona.playback.PlayerController

/**
 * Manual dependency container. Keeping it here (instead of a DI framework) keeps the APK lean and
 * the ownership of long-lived objects obvious: Prefs, the library repository, the API client and a
 * single PlayerController live exactly as long as the Application process.
 */
@UnstableApi
class MusicPersonaApp : Application() {

    lateinit var prefs: Prefs
        private set
    lateinit var library: LocalMusicRepository
        private set
    lateinit var api: MusicApi
        private set
    lateinit var player: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        library = LocalMusicRepository(this)
        api = MusicApi(
            baseProvider = { resolveApiBase() },
            fallbackProvider = {
                // If the user has not overridden the backend, fall back to the public domain when
                // the primary deployment host is unreachable or gated by deployment protection.
                if (prefs.apiBase.value.isBlank()) BuildConfig.FALLBACK_API_BASE else ""
            }
        )
        player = PlayerController(this, prefs)
        player.connect()
    }

    /** Explicit Settings override wins, then the build-time default (never a localhost URL). */
    private fun resolveApiBase(): String {
        val stored = prefs.apiBase.value
        if (stored.isNotBlank()) return stored
        return BuildConfig.DEFAULT_API_BASE
    }

    override fun onTerminate() {
        player.release()
        super.onTerminate()
    }

    companion object {
        lateinit var instance: MusicPersonaApp
            private set
    }
}
