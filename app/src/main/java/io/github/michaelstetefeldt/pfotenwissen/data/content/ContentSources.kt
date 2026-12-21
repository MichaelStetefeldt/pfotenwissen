package io.github.michaelstetefeldt.pfotenwissen.data.content

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Downloads content files. Abstracted so tests can run without network. */
fun interface ContentFetcher {
    suspend fun fetch(url: String, maxBytes: Int): ByteArray
}

class ContentFetchException(message: String, cause: Throwable? = null) : IOException(message, cause)

class HttpContentFetcher(private val userAgent: String) : ContentFetcher {
    override suspend fun fetch(url: String, maxBytes: Int): ByteArray = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "Nur https-Adressen sind erlaubt." }
        try {
            download(url, maxBytes)
        } catch (e: ContentFetchException) {
            throw e
        } catch (e: UnknownHostException) {
            throw ContentFetchException("Keine Internetverbindung.", e)
        } catch (e: SocketTimeoutException) {
            throw ContentFetchException("Zeitüberschreitung – die Verbindung ist zu langsam.", e)
        } catch (e: SSLException) {
            throw ContentFetchException("Sichere Verbindung fehlgeschlagen.", e)
        } catch (e: IOException) {
            throw ContentFetchException("Verbindungsfehler: ${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    private fun download(url: String, maxBytes: Int): ByteArray {
        var current = URL(url)
        repeat(MAX_REDIRECTS + 1) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
                useCaches = false
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: throw ContentFetchException("Weiterleitung ohne Ziel.")
                    val next = URL(current, location)
                    if (next.protocol != "https") throw ContentFetchException("Unsichere Weiterleitung abgelehnt.")
                    current = next
                    return@repeat
                }
                if (code != HttpURLConnection.HTTP_OK) throw ContentFetchException(messageFor(code))
                val declared = conn.contentLengthLong
                if (declared > maxBytes) throw ContentFetchException("Datei zu groß (${formatBytes(declared)}).")
                return conn.inputStream.use { it.readLimited(maxBytes) }
            } finally {
                conn.disconnect()
            }
        }
        throw ContentFetchException("Zu viele Weiterleitungen.")
    }

    private fun messageFor(code: Int): String = when (code) {
        404 -> "Nicht gefunden (404). Stimmt die Adresse, und ist das Repository öffentlich?"
        401, 403 -> "Zugriff verweigert ($code)."
        429 -> "Zu viele Anfragen – bitte später erneut versuchen."
        in 500..599 -> "Der Server hat ein Problem ($code)."
        else -> "Unerwartete Antwort des Servers ($code)."
    }

    private companion object {
        const val MAX_REDIRECTS = 5
    }
}

internal fun InputStream.readLimited(maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        if (total > maxBytes) throw ContentFetchException("Datei zu groß (über ${formatBytes(maxBytes.toLong())}).")
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

/** "512 KB", "10 MB": whole units, so a limit never reads as "0 MB". */
internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "${bytes / (1024L * 1024)} MB"
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes Bytes"
}

/** Read access to the packs shipped inside the APK. */
interface BundledAssets {
    fun packFiles(): List<String>
    fun read(name: String): ByteArray
}

class AndroidBundledAssets(private val assets: AssetManager) : BundledAssets {
    override fun packFiles(): List<String> =
        (assets.list(DIR) ?: emptyArray()).filter { it.endsWith(".json") }.sorted()

    override fun read(name: String): ByteArray = assets.open("$DIR/$name").use { it.readBytes() }

    companion object {
        const val DIR = "content/packs"
    }
}
