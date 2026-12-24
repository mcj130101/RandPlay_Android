package com.mcj130101.randplayer.data.smb

import com.mcj130101.randplayer.data.local.SecureCredentialStore
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Credentials for an SMB connection. Replaces smbj's AuthenticationContext. */
class SmbAuth(
    val username: String,
    val password: CharArray,
    val domain: String?
) {
    val isAnonymous: Boolean get() = username.isEmpty() && password.isEmpty()

    internal fun cacheKey(): String =
        if (isAnonymous) "anon" else "${domain.orEmpty()}\\$username#${String(password).hashCode()}"

    internal fun toAuthenticator(): NtlmPasswordAuthenticator =
        if (isAnonymous) NtlmPasswordAuthenticator()
        else NtlmPasswordAuthenticator(domain.orEmpty(), username, String(password))

    companion object {
        fun anonymous() = SmbAuth("", CharArray(0), null)

        /** Some servers accept an explicit guest account but refuse an anonymous session. */
        fun guest() = SmbAuth("Guest", CharArray(0), "")

        /** Accepts "user" as well as Windows style "DOMAIN\user". */
        fun of(username: String, password: String): SmbAuth {
            val name = username.trim()
            return SmbAuth(name.substringAfter('\\'), password.toCharArray(), name.substringBefore('\\', ""))
        }
    }
}

/**
 * Single shared jcifs context. Building a BaseContext is expensive (it spins up its own
 * transport pool), so we create one per process and derive per-credential children that
 * are cached, which lets jcifs reuse open sessions across browse/scan/stream calls.
 */
@Singleton
class SmbContextProvider @Inject constructor(
    private val credentialStore: SecureCredentialStore
) {
    private val baseContext: CIFSContext by lazy {
        installFullBouncyCastle()
        val props = Properties().apply {
            setProperty("jcifs.smb.client.enableSMB2", "true")
            setProperty("jcifs.smb.client.useSMB2Negotiation", "true")
            setProperty("jcifs.resolveOrder", "DNS,BCAST")
            setProperty("jcifs.smb.client.connTimeout", CONNECT_TIMEOUT_MS.toString())
            setProperty("jcifs.smb.client.responseTimeout", "15000")
            setProperty("jcifs.smb.client.soTimeout", "35000")
            setProperty("jcifs.smb.client.sessionTimeout", "35000")
            // Do NOT raise rcv_buf_size / snd_buf_size / transaction_buf_size above their 64 KiB
            // defaults. jcifs-ng 2.1.x decodes every response into a fixed 64 KiB buffer
            // (maximumBufferSize, not configurable) and never sets an SMB2 CreditCharge, so larger
            // READs fail with "Message size exceeds maximum buffer size" and tear down the shared
            // transport. That made every streamed read fail (endless buffering). Throughput comes
            // from SmbReadAhead's parallel read lanes instead.
            setProperty("jcifs.smb.maxBuffers", "32")
        }
        BaseContext(PropertyConfiguration(props))
    }

    private val contexts = ConcurrentHashMap<String, CIFSContext>()

    fun contextFor(auth: SmbAuth): CIFSContext =
        contexts.getOrPut(auth.cacheKey()) { baseContext.withCredentials(auth.toAuthenticator()) }

    fun authForSource(source: VideoSourceEntity): SmbAuth {
        val cred = source.credentialId?.let { credentialStore.getCredential(it) } ?: return SmbAuth.anonymous()
        return SmbAuth(cred.username, cred.password.toCharArray(), cred.domain)
    }

    fun contextForSource(source: VideoSourceEntity): CIFSContext = contextFor(authForSource(source))

    /** Root URL of a source, always of the form smb://host/share/path/ */
    fun rootUrl(source: VideoSourceEntity): String {
        val clean = source.location.removePrefix("smb://").trim('/').replace(Regex("/+"), "/")
        return "smb://$clean/"
    }

    // url -> context for streaming (player data source / proxy), filled when a video is prepared.
    private val urlContexts = object : LinkedHashMap<String, CIFSContext>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CIFSContext>?) = size > 256
    }

    fun registerUrl(url: String, source: VideoSourceEntity) {
        val ctx = contextForSource(source)
        synchronized(urlContexts) { urlContexts[url] = ctx }
    }

    fun contextForUrl(url: String): CIFSContext? = synchronized(urlContexts) { urlContexts[url] }

    /**
     * Android ships a stripped-down "BC" provider without MD4, which NTLM authentication needs.
     * Replace it with the full BouncyCastle provider. Done lazily on first SMB use (instead of
     * in Application.onCreate) to keep cold start fast.
     */
    private fun installFullBouncyCastle() {
        try {
            val provider = java.security.Security.getProvider("BC")
            if (provider?.javaClass?.name != org.bouncycastle.jce.provider.BouncyCastleProvider::class.java.name) {
                java.security.Security.removeProvider("BC")
                java.security.Security.insertProviderAt(org.bouncycastle.jce.provider.BouncyCastleProvider(), 1)
            }
        } catch (e: Exception) {
            android.util.Log.e("SmbContextProvider", "Failed to install BouncyCastle provider", e)
        }
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 5000
    }
}
