package pe.ruletea.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import pe.ruletea.engine.PresentationAudio
import java.io.File

internal class StageAudio private constructor(private val pool: SoundPool, private val files: List<File>) {
    private val ready=mutableSetOf<Int>()
    private var closed=false
    private val click: Int
    private val chime: Int
    init {
        pool.setOnLoadCompleteListener { _, id, status -> if(status==0) synchronized(ready) { ready.add(id) } }
        click=pool.load(files[0].absolutePath,1)
        chime=pool.load(files[1].absolutePath,1)
    }
    @Synchronized private fun play(id: Int, volume: Float) {
        if(closed) return
        if(volume>0f && id!=0 && synchronized(ready) { id in ready }) runCatching { pool.play(id,volume,volume,1,0,1f) }
    }
    fun tick(volume: Float) = play(click,volume*0.48f)
    fun reveal(volume: Float) = play(chime,volume*0.65f)
    @Synchronized fun close() {
        if(closed) return
        closed=true
        pool.setOnLoadCompleteListener(null)
        pool.release()
        files.forEach { it.delete() }
    }
    companion object {
        fun create(context: Context): StageAudio? {
            val files=mutableListOf<File>()
            var pool: SoundPool?=null
            return try {
                listOf(PresentationAudio.click(),PresentationAudio.chime()).forEach { bytes ->
                    val file=File.createTempFile("ruletea-audio-",".wav",context.cacheDir)
                    files.add(file)
                    file.writeBytes(bytes)
                }
                val created=SoundPool.Builder().setMaxStreams(2).setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
                pool=created
                StageAudio(created,files.toList())
            } catch(_: Exception) {
                pool?.release()
                files.forEach { it.delete() }
                null
            }
        }
    }
}
