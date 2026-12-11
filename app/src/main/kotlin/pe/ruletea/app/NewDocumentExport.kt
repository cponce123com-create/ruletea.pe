package pe.ruletea.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** Complete generation before accessing the destination. Never replace a nonempty document. */
internal class NewDocumentExport(context: Context) {
    private val app=context.applicationContext
    private fun publish(uri: Uri,source: ()->InputStream) {
        require(uri.scheme=="content" && DocumentsContract.isDocumentUri(app,uri))
        publishNewDocument(source,
            { app.contentResolver.openInputStream(uri) ?: error("EXPORT_READ_UNAVAILABLE") },
            { app.contentResolver.openOutputStream(uri,"w") ?: error("EXPORT_WRITE_UNAVAILABLE") })
    }
    fun bytes(uri: Uri,data: ByteArray) {
        require(data.isNotEmpty())
        publish(uri) { ByteArrayInputStream(data) }
    }
    fun encrypted(uri: Uri,produce: (OutputStream)->Unit) {
        // This temporary file contains only the already encrypted RTB envelope.
        val temporary=File.createTempFile("encrypted-export-",".rtb",app.cacheDir)
        try {
            FileOutputStream(temporary).use { output -> produce(output);output.fd.sync() }
            require(temporary.length()>0L)
            publish(uri) { temporary.inputStream() }
        } finally { temporary.delete() }
    }
}

/** A provider may fail while writing a NEW document; existing nonempty files are never opened for writing. */
internal fun publishNewDocument(source: ()->InputStream,readDestination: ()->InputStream,writeDestination: ()->OutputStream) {
    val expected=source().use { digest(it,36L*1024*1024) }
    require(expected.first>0L)
    check(readDestination().use { it.read()==-1 }) { "EXPORT_DESTINATION_EXISTS" }
    source().use { input -> writeDestination().use { output -> input.copyTo(output);output.flush() } }
    val actual=readDestination().use { digest(it,expected.first) }
    check(actual.first==expected.first && MessageDigest.isEqual(actual.second,expected.second)) { "EXPORT_NOT_VERIFIED" }
}
private fun digest(input: InputStream,limit: Long): Pair<Long,ByteArray> {
    val digest=MessageDigest.getInstance("SHA-256")
    val buffer=ByteArray(8192)
    var count=0L
    while(true) {
        val n=input.read(buffer)
        if(n<0) break
        if(n==0) continue
        count+=n
        require(count<=limit) { "EXPORT_SIZE_MISMATCH" }
        digest.update(buffer,0,n)
    }
    return count to digest.digest()
}
