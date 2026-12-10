package pe.ruletea.app

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import pe.ruletea.engine.Segment

/** Process-local cache of immutable-by-convention bitmaps. Call only from worker dispatchers.
 * Eviction drops references, never recycles a bitmap that a renderer may still be using.
 */
internal object StageAssets {
    private const val WHEEL_BYTES=24*1024*1024
    private const val PHOTO_BYTES=8*1024*1024
    internal data class WheelKey(val segments: List<Segment>,val theme: StageTheme,val finish: WheelFinish,val pixels: Int)
    private val wheels=object:LruCache<WheelKey,Bitmap>(WHEEL_BYTES) {
        override fun sizeOf(key: WheelKey,value: Bitmap)=value.allocationByteCount
    }
    private val photos=object:LruCache<Pair<String,Boolean>,Bitmap>(PHOTO_BYTES) {
        override fun sizeOf(key: Pair<String,Boolean>,value: Bitmap)=value.allocationByteCount
    }
    fun wheelKey(settings: ShowSettings,diameter: Int): WheelKey {
        val bounded=diameter.coerceIn(1,settings.graphics.textureLimit)
        val pixels=((bounded+31)/32*32).coerceAtMost(settings.graphics.textureLimit)
        return WheelKey(settings.wheel.segments.toList(),settings.theme,settings.finish,pixels)
    }
    @Synchronized fun wheel(context: Context,settings: ShowSettings,key: WheelKey): Bitmap {
        require(key==wheelKey(settings,key.pixels))
        wheels.get(key)?.let { return it }
        val created=createWheelBitmap(settings,key.pixels,ImageAssets(context))
        wheels.put(key,created)
        return created
    }
    @Synchronized fun photo(assets: ImageAssets,id: String?,small: Boolean=false): Bitmap? {
        if(id==null) return null
        val key=id to small
        photos.get(key)?.let { return it }
        return assets.load(id,small)?.also { photos.put(key,it) }
    }
    @Synchronized fun clear() {
        wheels.evictAll();photos.evictAll()
    }
    @Synchronized fun bytes(): Pair<Int,Int> = wheels.size() to photos.size()
}
