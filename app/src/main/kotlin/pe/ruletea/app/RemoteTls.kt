package pe.ruletea.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.Closeable
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.UUID
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/** An ephemeral identity, not a global trust exception or an embedded private key. */
internal class RemoteTlsIdentity private constructor(private val alias: String,
    val context: SSLContext,val fingerprint: ByteArray): Closeable {
    override fun close() {
        runCatching { keyStore().deleteEntry(alias) }
        fingerprint.fill(0)
    }
    companion object {
        private const val PREFIX="pe.ruletea.remote.tls."
        private var swept=false
        private fun keyStore()=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        @Synchronized fun create(): RemoteTlsIdentity {
            val keys=keyStore()
            if(!swept) {
                keys.aliases().toList().filter { it.startsWith(PREFIX) }.forEach(keys::deleteEntry)
                swept=true
            }
            val alias=PREFIX+UUID.randomUUID()
            try {
                val now=System.currentTimeMillis()
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore").apply {
                    initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN)
                        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                        .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                        .setCertificateNotBefore(Date(now-24*60*60*1000L))
                        .setCertificateNotAfter(Date(now+24*60*60*1000L))
                        .setUserAuthenticationRequired(false).build())
                }.generateKeyPair()
                val key=keys.getKey(alias,null) as PrivateKey
                val cert=keys.getCertificate(alias) as X509Certificate
                cert.verify(cert.publicKey)
                val manager=object: X509ExtendedKeyManager() {
                    private fun suitable(type: String?)=type?.startsWith("EC")==true
                    override fun getClientAliases(keyType: String?,issuers: Array<out Principal>?): Array<String>?=null
                    override fun chooseClientAlias(keyType: Array<out String>?,issuers: Array<out Principal>?,socket: Socket?): String?=null
                    override fun getServerAliases(keyType: String?,issuers: Array<out Principal>?): Array<String>?=
                        if(suitable(keyType)) arrayOf(alias) else null
                    override fun chooseServerAlias(keyType: String?,issuers: Array<out Principal>?,socket: Socket?): String?=
                        if(suitable(keyType)) alias else null
                    override fun chooseEngineServerAlias(keyType: String?,issuers: Array<out Principal>?,engine: SSLEngine?): String?=
                        chooseServerAlias(keyType,issuers,null)
                    override fun getCertificateChain(selected: String?): Array<X509Certificate>?=if(selected==alias) arrayOf(cert) else null
                    override fun getPrivateKey(selected: String?): PrivateKey?=if(selected==alias) key else null
                }
                val tls=SSLContext.getInstance("TLS").apply { init(arrayOf<KeyManager>(manager),null,null) }
                return RemoteTlsIdentity(alias,tls,digest(cert))
            } catch(e: Exception) {
                runCatching { keys.deleteEntry(alias) };throw e
            }
        }
        fun digest(cert: X509Certificate)=MessageDigest.getInstance("SHA-256").digest(cert.encoded)
    }
}

internal object RemoteTls {
    private val ciphers=setOf("TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256","TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
        "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256","TLS_AES_128_GCM_SHA256","TLS_AES_256_GCM_SHA384","TLS_CHACHA20_POLY1305_SHA256")
    private fun protocols(supported: Array<String>)=supported.filter { it=="TLSv1.2" || it=="TLSv1.3" }.toTypedArray().also { check(it.isNotEmpty()) }
    private fun suites(supported: Array<String>)=supported.filter { it in ciphers }.toTypedArray().also { check(it.isNotEmpty()) }
    fun configure(server: SSLServerSocket) {
        server.enabledProtocols=protocols(server.supportedProtocols)
        server.enabledCipherSuites=suites(server.supportedCipherSuites)
        server.needClientAuth=false
    }
    fun configure(socket: SSLSocket) {
        socket.enabledProtocols=protocols(socket.supportedProtocols)
        socket.enabledCipherSuites=suites(socket.supportedCipherSuites)
    }
    /** Verify the exact certificate obtained through the private physical invitation.
     * DNS/CA identity is intentionally replaced by this session-specific fingerprint.
     */
    fun client(expected: ByteArray): SSLContext {
        require(expected.size==32)
        val pinned=expected.copyOf()
        val trust=object: X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain: Array<out X509Certificate>?,authType: String?) {
                throw CertificateException("Unexpected client certificate")
            }
            override fun checkServerTrusted(chain: Array<out X509Certificate>?,authType: String?) {
                if(chain==null || chain.size!=1) throw CertificateException("Unexpected certificate chain")
                val cert=chain[0]
                cert.checkValidity()
                if(!MessageDigest.isEqual(RemoteTlsIdentity.digest(cert),pinned)) throw CertificateException("Certificate mismatch")
                cert.verify(cert.publicKey)
            }
        }
        return SSLContext.getInstance("TLS").apply { init(null,arrayOf<TrustManager>(trust),null) }
    }
}
