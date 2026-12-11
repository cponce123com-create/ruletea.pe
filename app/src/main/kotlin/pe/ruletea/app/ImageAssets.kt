package pe.ruletea.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import pe.ruletea.engine.AssetRules
import kotlin.math.roundToInt

/** Imports bounded local thumbnails, never stores the original provider URI. */
internal class ImageAssets(context: Context,private val directoryOverride: File?=null) {
    private val app=context.applicationContext
    private val directory=directoryOverride ?: File(app.filesDir,"wheel-assets")
    internal val cacheNamespace=directory.absolutePath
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
        val normalized=normalizeThumbnail(raw)
        val id=MessageDigest.getInstance("SHA-256").digest(normalized).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        check(directory.isDirectory || directory.mkdirs())
        val destination=File(directory,id+".png")
        if(destination.exists()) {
            check(destination.isFile && destination.length()==normalized.size.toLong() && destination.readBytes().contentEquals(normalized)) { "IMAGE_STORAGE_MISMATCH" }
            return id
        }
        val used=directory.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        require(used+normalized.size<=quota) { "Almacenamiento de imágenes lleno (32 MB)" }
        val temporary=File.createTempFile("asset-",".tmp",directory)
        try {
            java.io.FileOutputStream(temporary).use { out -> out.write(normalized);out.fd.sync() }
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
            if(!file.isFile || file.length() !in 1L..(2L*1024*1024)) null
            else {
                val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                BitmapFactory.decodeFile(file.absolutePath,bounds)
                if(bounds.outMimeType!="image/png" || bounds.outWidth !in 1..AssetRules.MAX_EDGE || bounds.outHeight !in 1..AssetRules.MAX_EDGE) null
                else BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply { inSampleSize=if(small) 4 else 1 })
            }
        }.getOrNull()
    }
    private fun validateBackupImage(id: String,bytes: ByteArray) {
        require(AssetRules.validId(id) && bytes.size in 1..(2*1024*1024))
        val actual=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        require(actual==id)
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        require(bounds.outMimeType=="image/png" && bounds.outWidth in 1..AssetRules.MAX_EDGE && bounds.outHeight in 1..AssetRules.MAX_EDGE)
        val decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.size) ?: error("IMAGE_INVALID")
        decoded.recycle()
    }
    @Synchronized fun backupImage(id: String): ByteArray {
        require(AssetRules.validId(id))
        val file=File(directory,id+".png")
        require(file.isFile && file.length() in 1L..(2L*1024*1024))
        return file.readBytes().also { validateBackupImage(id,it) }
    }
    /** Validate all assets and quota before writing; never overwrite existing files. */
    @Synchronized fun restoreImages(images: Map<String,ByteArray>) {
        images.forEach { (id,bytes)->validateBackupImage(id,bytes) }
        check(directory.isDirectory || directory.mkdirs())
        val files=directory.listFiles() ?: error("IMAGE_STORAGE_UNAVAILABLE")
        val missing=images.filter { (id,bytes)->
            val file=File(directory,id+".png")
            if(!file.exists()) true else {
                check(file.isFile && file.length()==bytes.size.toLong() && file.readBytes().contentEquals(bytes))
                false
            }
        }
        require(files.filter { it.isFile }.sumOf { it.length() }+missing.values.sumOf { it.size.toLong() }<=quota)
        missing.forEach { (id,bytes)->
            val tmp=File.createTempFile("asset-",".tmp",directory)
            try {
                java.io.FileOutputStream(tmp).use { out->out.write(bytes);out.fd.sync() }
                check(tmp.renameTo(File(directory,id+".png")))
            } finally { tmp.delete() }
        }
        if(missing.isNotEmpty()) StageAssets.clear()
    }
}

/** Decode within the existing limits, orient pixels, then strip metadata in the PNG. */
internal fun normalizeThumbnail(raw: ByteArray): ByteArray {
    require(raw.isNotEmpty() && raw.size.toLong()<=AssetRules.MAX_INPUT_BYTES)
    val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
    BitmapFactory.decodeByteArray(raw,0,raw.size,bounds)
    require(AssetRules.validDimensions(bounds.outWidth,bounds.outHeight)) { "Dimensiones no compatibles" }
    val orientation=try {
        ByteArrayInputStream(raw).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL) }
    } catch(_: java.io.IOException) { ExifInterface.ORIENTATION_NORMAL }
    val decoded=BitmapFactory.decodeByteArray(raw,0,raw.size,BitmapFactory.Options().apply {
        inSampleSize=AssetRules.sampleSize(bounds.outWidth,bounds.outHeight)
        inPreferredConfig=Bitmap.Config.ARGB_8888
    }) ?: error("Imagen no válida")
    try {
        val ratio=(AssetRules.MAX_EDGE.toFloat()/maxOf(decoded.width,decoded.height)).coerceAtMost(1f)
        val scaled=Bitmap.createScaledBitmap(decoded,(decoded.width*ratio).roundToInt().coerceAtLeast(1),(decoded.height*ratio).roundToInt().coerceAtLeast(1),true)
        try {
            val oriented=orientThumbnail(scaled,orientation)
            try {
                return ByteArrayOutputStream().use { out ->
                    check(oriented.compress(Bitmap.CompressFormat.PNG,100,out))
                    out.toByteArray()
                }
            } finally { if(oriented!==scaled) oriented.recycle() }
        } finally { if(scaled!==decoded) scaled.recycle() }
    } finally { decoded.recycle() }
}

/** EXIF's eight axis-aligned transforms, including reflected rotations. */
internal fun orientThumbnail(source: Bitmap,orientation: Int): Bitmap {
    val transform=when(orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> floatArrayOf(-1f,0f,0f,0f,1f,0f,0f,0f,1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> floatArrayOf(-1f,0f,0f,0f,-1f,0f,0f,0f,1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> floatArrayOf(1f,0f,0f,0f,-1f,0f,0f,0f,1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> floatArrayOf(0f,1f,0f,1f,0f,0f,0f,0f,1f)
        ExifInterface.ORIENTATION_ROTATE_90 -> floatArrayOf(0f,-1f,0f,1f,0f,0f,0f,0f,1f)
        ExifInterface.ORIENTATION_TRANSVERSE -> floatArrayOf(0f,-1f,0f,-1f,0f,0f,0f,0f,1f)
        ExifInterface.ORIENTATION_ROTATE_270 -> floatArrayOf(0f,1f,0f,-1f,0f,0f,0f,0f,1f)
        else -> return source
    }
    val matrix=Matrix().apply { setValues(transform) }
    return Bitmap.createBitmap(source,0,0,source.width,source.height,matrix,false)
}
