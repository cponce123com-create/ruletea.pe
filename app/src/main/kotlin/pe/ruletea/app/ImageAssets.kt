package pe.ruletea.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import pe.ruletea.engine.AssetRules
import kotlin.math.roundToInt

/** Imports bounded local thumbnails, never stores the original provider URI. */
internal class ImageAssets(context: Context) {
    private val app=context.applicationContext
    private val directory=File(app.filesDir,"wheel-assets")
    private val quota=32L*1024*1024
    @Synchronized fun importImage(uri: Uri): String {
        require(uri.scheme=="content") { "Origen de imagen no compatible" }
        val raw=app.contentResolver.openInputStream(uri)?.use { input ->
            val out=ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            while(true) {
                val n=input.read(buffer)
                if(n<0) break
                if(n==0) continue
                require(out.size().toLong()+n<=AssetRules.MAX_INPUT_BYTES) { "Imagen mayor de 8 MB" }
                out.write(buffer,0,n)
            }
            out.toByteArray()
        } ?: error("No se pudo abrir la imagen")
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(raw,0,raw.size,bounds)
        require(AssetRules.validDimensions(bounds.outWidth,bounds.outHeight)) { "Dimensiones no compatibles" }
        val decoded=BitmapFactory.decodeByteArray(raw,0,raw.size,BitmapFactory.Options().apply {
            inSampleSize=AssetRules.sampleSize(bounds.outWidth,bounds.outHeight)
            inPreferredConfig=Bitmap.Config.ARGB_8888
        }) ?: error("Imagen no válida")
        val normalized=try {
            val ratio=(AssetRules.MAX_EDGE.toFloat()/maxOf(decoded.width,decoded.height)).coerceAtMost(1f)
            val scaled=Bitmap.createScaledBitmap(decoded,(decoded.width*ratio).roundToInt().coerceAtLeast(1),(decoded.height*ratio).roundToInt().coerceAtLeast(1),true)
            try {
                ByteArrayOutputStream().use { out ->
                    check(scaled.compress(Bitmap.CompressFormat.PNG,100,out))
                    out.toByteArray()
                }
            } finally { if(scaled!==decoded) scaled.recycle() }
        } finally { decoded.recycle() }
        val id=MessageDigest.getInstance("SHA-256").digest(normalized).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        check(directory.isDirectory || directory.mkdirs())
        val destination=File(directory,id+".png")
        if(destination.isFile) return id
        val used=directory.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        require(used+normalized.size<=quota) { "Almacenamiento de imágenes lleno (32 MB)" }
        val temporary=File.createTempFile("asset-",".tmp",directory)
        try {
            temporary.writeBytes(normalized)
            check(temporary.renameTo(destination)) { "No se pudo guardar la imagen" }
        } finally { temporary.delete() }
        StageAssets.clear()
        return id
    }
    data class Cleanup(val deleted: Int,val bytes: Long,val failed: Int)
    /** Remove only normalized private files not used by any saved event. */
    @Synchronized fun cleanup(referenced: Set<String>): Cleanup {
        require(referenced.all(AssetRules::validId))
        if(!directory.exists()) return Cleanup(0,0,0)
        val candidates=directory.listFiles() ?: error("No se pudo leer el almacenamiento")
        var count=0
        var bytes=0L
        var failed=0
        candidates.forEach { file ->
            val id=file.name.removeSuffix(".png")
            if(file.isFile && file.name.endsWith(".png") && AssetRules.validId(id) && id !in referenced) {
                val length=file.length()
                if(file.delete()) { count++;bytes+=length } else failed++
            }
        }
        if(count>0) StageAssets.clear()
        return Cleanup(count,bytes,failed)
    }
    fun load(id: String?, small: Boolean=false): Bitmap? {
        if(id==null || !AssetRules.validId(id)) return null
        return runCatching {
            val file=File(directory,id+".png")
            if(!file.isFile || file.length()>2*1024*1024) null
            else BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply { inSampleSize=if(small) 4 else 1 })
        }.getOrNull()
    }
}
