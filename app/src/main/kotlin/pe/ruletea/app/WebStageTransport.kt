package pe.ruletea.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal class WebSessionExpired: IllegalStateException("WEB_SESSION_EXPIRED")
internal fun checkWebResponseStatus(status: Int,authenticated: Boolean) {
    if(status==404 && authenticated) throw WebSessionExpired()
    check(status in 200..299) { "WEB_REQUEST_FAILED" }
}

/** An ephemeral, outbound-only projection. Android remains the authority for every round. */
internal class WebStageTransport private constructor(private val base: String,private val id: String,
    private val host: String,val viewerLink: String,val pairingCode: String?) {
    private var sequence=0L
    companion object {
        private val token=Regex("[A-Za-z0-9_-]{43}")
        private fun normalized(raw: String): String {
            val url=URL(raw.trim().trimEnd('/'))
            require(url.protocol=="https" && url.userInfo==null && url.port==-1 && url.path.isEmpty() && url.query==null && url.ref==null)
            val hostname=url.host.lowercase()
            require(hostname.endsWith(".onrender.com") && hostname.length>".onrender.com".length && hostname.all { it.isLetterOrDigit() || it=='.' || it=='-' })
            return "https://$hostname"
        }
        suspend fun create(raw: String): WebStageTransport=withContext(Dispatchers.IO) {
            val base=normalized(raw)
            val data=request("$base/api/sessions","POST",null,null)
            val id=data.getString("id");val host=data.getString("host");val viewer=data.getString("viewer")
            require(token.matches(id) && token.matches(host) && token.matches(viewer))
            WebStageTransport(base,id,host,"$base/#session=$id&view=$viewer",data.optString("code").takeIf { it.matches(Regex("[0-9]{6}")) })
        }
        private fun request(url: String,method: String,auth: String?,payload: String?): JSONObject {
            val c=(URL(url).openConnection() as HttpsURLConnection)
            try {
                c.instanceFollowRedirects=false;c.connectTimeout=5000;c.readTimeout=5000;c.requestMethod=method
                c.setRequestProperty("Accept","application/json")
                if(auth!=null) c.setRequestProperty("Authorization","Bearer $auth")
                if(payload!=null) { c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) } }
                checkWebResponseStatus(c.responseCode,auth!=null)
                val text=c.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buffer=CharArray(16385);var count=0
                    while(count<buffer.size) { val n=reader.read(buffer,count,buffer.size-count);if(n<0) break;if(n>0) count+=n }
                    require(count<=16384);String(buffer,0,count)
                }
                return JSONObject(text)
            } finally { c.disconnect() }
        }
    }
    suspend fun publish(snapshot: JSONObject)=withContext(Dispatchers.IO) {
        sequence++;snapshot.put("sequence",sequence)
        request("$base/api/sessions/$id","PUT",host,snapshot.toString())
        Unit
    }
    suspend fun close()=withContext(Dispatchers.IO) { runCatching { request("$base/api/sessions/$id","DELETE",host,null) };Unit }
}
