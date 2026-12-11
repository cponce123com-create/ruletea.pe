package pe.ruletea.app

import android.content.Context
import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.util.LruCache
import pe.ruletea.engine.Segment

/** Immutable-by-convention bitmaps. Only short cache bookkeeping holds stateLock.
 * A separate single-flight build/decode lock bounds concurrent allocations.
 * Never recycle a bitmap held by an active renderer.
 */
internal object StageAssets {
    private const val WHEEL_BYTES=24*1024*1024
    private const val PHOTO_BYTES=8*1024*1024
    private val stateLock=Any()
    private val wheelBuildLock=Any()
    private val photoLoadLock=Any()
    private var generation=0L
    internal data class WheelKey(val segments: List<Segment>,val theme: StageTheme,val finish: WheelFinish,val pixels: Int)
    private data class PhotoKey(val directory: String,val id: String,val small: Boolean)
    private val wheels=object:LruCache<WheelKey,Bitmap>(WHEEL_BYTES) {
        override fun sizeOf(key: WheelKey,value: Bitmap)=value.allocationByteCount
    }
    private val photos=object:LruCache<PhotoKey,Bitmap>(PHOTO_BYTES) {
        override fun sizeOf(key: PhotoKey,value: Bitmap)=value.allocationByteCount
    }
    fun wheelKey(settings: ShowSettings,diameter: Int): WheelKey {
        val bounded=diameter.coerceIn(1,settings.graphics.textureLimit)
        val pixels=((bounded+31)/32*32).coerceAtMost(settings.graphics.textureLimit)
        return WheelKey(settings.wheel.segments.toList(),settings.theme,settings.finish,pixels)
    }
    fun wheel(context: Context,settings: ShowSettings,key: WheelKey): Bitmap {
        require(key==wheelKey(settings,key.pixels))
        synchronized(stateLock) { wheels.get(key)?.let { return it } }
        return synchronized(wheelBuildLock) {
            val epoch=synchronized(stateLock) {
                wheels.get(key)?.let { return it }
                generation
            }
            val created=createWheelBitmap(settings,key.pixels,ImageAssets(context))
            synchronized(stateLock) { if(generation==epoch) wheels.put(key,created) }
            created
        }
    }
    fun photo(assets: ImageAssets,id: String?,small: Boolean=false): Bitmap? {
        if(id==null) return null
        val key=PhotoKey(assets.cacheNamespace,id,small)
        synchronized(stateLock) { photos.get(key)?.let { return it } }
        return synchronized(photoLoadLock) {
            val epoch=synchronized(stateLock) {
                photos.get(key)?.let { return it }
                generation
            }
            val loaded=assets.load(id,small)
            synchronized(stateLock) {
                if(loaded!=null && generation==epoch) photos.put(key,loaded)
            }
            loaded
        }
    }
    // Do not wait for disk IO or bitmap generation on the UI thread.
    fun clear()=synchronized(stateLock) {
        generation++
        wheels.evictAll();photos.evictAll()
    }
    fun trimMemory(level: Int) {
        if(level>=ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level==ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) clear()
        else if(level>=ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level==ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) synchronized(stateLock) {
            generation++
            wheels.trimToSize(WHEEL_BYTES/3);photos.trimToSize(PHOTO_BYTES/4)
        }
    }
    fun bytes(): Pair<Int,Int> = synchronized(stateLock) { wheels.size() to photos.size() }
}
