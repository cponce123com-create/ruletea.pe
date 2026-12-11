package pe.ruletea.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import pe.ruletea.engine.PresentationAudio
import java.io.File

/** Owns only local generated samples. Call stop on background/focus loss. */
internal class StageAudio private constructor(private val pool: SoundPool,private val files: List<File>) {
    private val ready=mutableSetOf<Int>()
    private var closed=false
    private val click: Int
    private val chime: Int
    private val ambient: Int
    private var tickStream=0
    private var revealStream=0
    private var ambientStream=0
    private var wantedAmbient=0f
    init {
        pool.setOnLoadCompleteListener { _,id,status -> if(status==0) synchronized(this) {
            if(!closed) { ready.add(id);ensureAmbient() }
        } }
        click=pool.load(files[0].absolutePath,1)
        chime=pool.load(files[1].absolutePath,1)
        ambient=pool.load(files[2].absolutePath,1)
    }
    private fun play(id: Int,volume: Float,loop: Int=0,rate: Float=1f): Int {
        if(closed || volume<=0f || id==0 || id !in ready) return 0
        val level=volume.coerceIn(0f,1f)
        return runCatching { pool.play(id,level,level,if(loop==0) 2 else 1,loop,rate.coerceIn(.5f,2f)) }.getOrDefault(0)
    }
    private fun stopStream(stream: Int) { if(stream!=0) runCatching { pool.stop(stream) } }
    private fun ensureAmbient() {
        if(wantedAmbient<=0f) { stopStream(ambientStream);ambientStream=0 }
        else if(ambientStream==0) ambientStream=play(ambient,wantedAmbient,-1)
    }
    @Synchronized fun tick(volume: Float,rate: Float=1f) {
        if(closed) return
        stopStream(tickStream);tickStream=play(click,volume*0.48f,rate=rate)
    }
    @Synchronized fun reveal(volume: Float) {
        if(closed) return
        stopStream(revealStream);revealStream=play(chime,volume*0.65f)
    }
    @Synchronized fun music(volume: Float) {
        if(closed) return
        wantedAmbient=volume.coerceIn(0f,1f)
        if(ambientStream!=0 && wantedAmbient>0f) pool.setVolume(ambientStream,wantedAmbient,wantedAmbient)
        ensureAmbient()
    }
    @Synchronized fun stop() {
        wantedAmbient=0f
        stopStream(tickStream);stopStream(revealStream);stopStream(ambientStream)
        tickStream=0;revealStream=0;ambientStream=0
    }
    @Synchronized fun close() {
        if(closed) return
        stop();closed=true
        pool.setOnLoadCompleteListener(null)
        pool.release();files.forEach { it.delete() }
    }
    companion object {
        val attributes: AudioAttributes get()=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        fun create(context: Context): StageAudio? {
            val files=mutableListOf<File>()
            var pool: SoundPool?=null
            return try {
                listOf(PresentationAudio.click(),PresentationAudio.chime(),PresentationAudio.ambient()).forEach { bytes ->
                    val file=File.createTempFile("ruletea-audio-",".wav",context.cacheDir)
                    files.add(file);file.writeBytes(bytes)
                }
                val created=SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attributes).build()
                pool=created
                StageAudio(created,files.toList())
            } catch(_: Exception) {
                pool?.release();files.forEach { it.delete() };null
            }
        }
    }
}
