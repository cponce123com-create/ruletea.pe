package pe.ruletea.app

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** A short-lived foreground audio focus lease. Losing focus silences every audio channel. */
internal class StageFocus(context: Context,private val changed: (Boolean)->Unit): AutoCloseable {
    private val manager=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var closed=false
    private val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(StageAudio.attributes)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ focus ->
            if(!closed) changed(focus==AudioManager.AUDIOFOCUS_GAIN)
        },Handler(Looper.getMainLooper())).build()
    init {
        changed(runCatching { manager.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED }.getOrDefault(false))
    }
    override fun close() {
        if(closed) return
        closed=true
        runCatching { manager.abandonAudioFocusRequest(request) }
        changed(false)
    }
}
