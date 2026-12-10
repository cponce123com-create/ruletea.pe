package pe.ruletea.app

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import pe.ruletea.engine.ShowPhase
import java.util.Locale

/** Only fixed Spanish UI phrases are passed to the system engine. No event data or credentials. */
internal class StageNarrator(context: Context,private val availability: (Boolean)->Unit) {
    private val handler=Handler(Looper.getMainLooper())
    private var engine: TextToSpeech?=null
    private var ready=false
    private var closed=false
    init {
        try {
            engine=TextToSpeech(context.applicationContext) { status ->
                handler.post {
                    if(!closed) {
                        ready=runCatching {
                            val tts=engine ?: return@runCatching false
                            if(status!=TextToSpeech.SUCCESS) return@runCatching false
                            val voice=tts.voices.orEmpty().filter {
                                it.locale.language=="es" && !it.isNetworkConnectionRequired &&
                                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                            }.sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country=="PE" }
                                .thenByDescending { it.quality }.thenBy { it.name }).firstOrNull()
                                ?: return@runCatching false
                            tts.setAudioAttributes(StageAudio.attributes)
                            tts.setVoice(voice)==TextToSpeech.SUCCESS
                        }.getOrDefault(false)
                        availability(ready)
                    }
                }
            }
        } catch(_: Exception) { availability(false) }
    }
    fun announce(phase: ShowPhase,volume: Int) {
        if(!ready || closed || volume<=0) return
        val text=when(phase) {
            ShowPhase.INTRO -> "Comienza la demostración."
            ShowPhase.REVEAL -> "Resultado confirmado."
            else -> return
        }
        val parameters=Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,volume.coerceIn(0,100)/100f) }
        runCatching { engine?.speak(text,TextToSpeech.QUEUE_FLUSH,parameters,"stage-"+phase.name) }
    }
    fun stop() { runCatching { engine?.stop() } }
    fun close() {
        if(closed) return
        closed=true;ready=false
        handler.removeCallbacksAndMessages(null)
        stop();runCatching { engine?.shutdown() };engine=null
    }
}
