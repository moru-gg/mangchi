package gg.moru.mangchi.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** A moment after which nobody waits any more. */
internal class Deadline private constructor(private val at: Long) {
    val left: Long get() = maxOf(0, (at - System.nanoTime()) / 1_000_000)

    fun orIn(millis: Long) = if (left < millis) this else after(millis)

    companion object {
        fun after(millis: Long) = Deadline(System.nanoTime() + millis * 1_000_000)
    }
}

/** What the site said. [body] is null when it is what was there the last time. */
internal class Answer(val body: ByteArray?, val tag: String?)

/**
 * The one address the mod talks to. Names of files are made from hashes, never from what an answer says, and
 * an answer that sends elsewhere is not followed.
 */
internal class Site(private val address: String) {
    /**
     * @param tag the last answer's, to be told when nothing changed
     * @return null when the site has nothing there
     */
    fun get(path: String, most: Int, until: Deadline, tag: String? = null): Answer? {
        val connection = URL(address + path).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.connectTimeout = minOf(CONNECT, until.left).toInt().coerceAtLeast(1)
        connection.readTimeout = minOf(QUIET, until.left).toInt().coerceAtLeast(1)
        connection.setRequestProperty("User-Agent", "${About.ID}-mod/${About.VERSION}")
        // The files are packed already, and their hash is that of the packed bytes.
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (tag != null) connection.setRequestProperty("If-None-Match", tag)
        return when (val status = connection.responseCode) {
            HttpURLConnection.HTTP_OK -> {
                if (connection.contentLengthLong > most) throw IOException("$path is too large")
                val body = connection.inputStream.use { read(it, most, until) }
                // Java takes a connection that breaks off for the end.
                if (connection.contentLengthLong !in listOf(-1L, body.size.toLong())) throw IOException("$path broke off")
                Answer(body, connection.getHeaderField("ETag"))
            }
            HttpURLConnection.HTTP_NOT_MODIFIED -> Answer(null, tag)
            HttpURLConnection.HTTP_NOT_FOUND -> {
                // Read to its end, a connection serves the next request.
                connection.errorStream?.use { read(it, most, until) }
                null
            }
            else -> throw IOException("HTTP $status for $path")
        }
    }

    /** @return the file, or null when it is not there or not what its name says */
    fun file(ref: Ref, most: Int, until: Deadline): ByteArray? {
        val body = get(ref.path, minOf(most, ref.size), until)?.body ?: return null
        return body.takeIf { it.size == ref.size && sha256(it) == ref.hash }
    }

    private companion object {
        const val CONNECT = 3_000L
        const val QUIET = 5_000L
    }
}

/**
 * What the site says to what it is told.
 *
 * @property pause how long it wants to hear nothing more, in milliseconds; null when it does not say
 */
internal class Reply(val status: Int, val pause: Long?)

/**
 * Tells the site something that somebody wants it to know.
 *
 * @throws IOException when there is no answer. Whether it was heard nobody knows then
 */
internal fun post(address: String, json: String): Reply {
    val bytes = json.toByteArray()
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.requestMethod = "POST"
    // What is said here is for nobody else.
    connection.instanceFollowRedirects = false
    connection.connectTimeout = 10_000
    connection.readTimeout = 30_000
    connection.doOutput = true
    // Else Java says it once more by itself when a connection breaks off.
    connection.setFixedLengthStreamingMode(bytes.size)
    connection.setRequestProperty("Content-Type", "application/json")
    connection.setRequestProperty("X-Moru-Client", CLIENT)
    // Java's own would say which Java this is.
    connection.setRequestProperty("User-Agent", CLIENT)
    connection.outputStream.use { it.write(bytes) }
    val status = connection.responseCode
    try {
        // Read to its end, a connection serves the next one.
        (if (status < 400) connection.inputStream else connection.errorStream)?.use { read(it, MOST_REPLY) }
    } catch (cut: IOException) {
        // The status has said all there is to know.
    }
    return Reply(status, connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 3600)?.times(1000))
}

private const val CLIENT = "moru-mod/${About.VERSION}"
private const val MOST_REPLY = 1 shl 17

internal fun sha256(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

internal fun hex(bytes: ByteArray): String {
    val digits = StringBuilder(bytes.size * 2)
    for (byte in bytes) {
        digits.append(Character.forDigit(byte.toInt() shr 4 and 15, 16)).append(Character.forDigit(byte.toInt() and 15, 16))
    }
    return digits.toString()
}

/**
 * Reads to the end, or throws when there is more than [most] bytes or it takes too long: whoever sends a byte
 * now and then keeps every single read alive, but not the whole.
 */
internal fun read(from: InputStream, most: Int, until: Deadline? = null): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = from.read(buffer)
        if (count < 0) return out.toByteArray()
        out.write(buffer, 0, count)
        if (out.size() > most) throw IOException("too large")
        if (until != null && until.left == 0L) throw IOException("too slow")
    }
}

/** What is in a gzip. */
internal fun unpacked(packed: ByteArray, most: Int): ByteArray =
    GZIPInputStream(ByteArrayInputStream(packed), 16 * 1024).use { read(it, most) }

internal fun unpack(packed: ByteArray, most: Int) = String(unpacked(packed, most), Charsets.UTF_8)

internal fun pack(lines: Map<String, String>): ByteArray = pack(StringBuilder().also { Json.write(lines, it) })

internal fun pack(text: CharSequence): ByteArray {
    val bytes = ByteArrayOutputStream()
    GZIPOutputStream(bytes).bufferedWriter().use { it.append(text) }
    return bytes.toByteArray()
}
