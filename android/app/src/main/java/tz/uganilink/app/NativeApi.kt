package tz.uganilink.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.net.URL

class ApiFailure(val status: Int, message: String) : Exception(message)

/** Cookies stay in memory and are scoped to this trusted API origin; redirects are never followed. */
class NativeApi(private val origin: String) {
    private val cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)

    suspend fun get(path: String): JSONObject = request(path, "GET", null)
    suspend fun post(path: String, body: JSONObject = JSONObject()): JSONObject = request(path, "POST", body)
    suspend fun patch(path: String, body: JSONObject): JSONObject = request(path, "PATCH", body)
    suspend fun put(path: String, body: JSONObject): JSONObject = request(path, "PUT", body)
    suspend fun delete(path: String, body: JSONObject? = null): JSONObject = request(path, "DELETE", body)

    fun clearSession() = synchronized(cookies) { cookies.cookieStore.removeAll() }
    fun recoveryToken(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.matches(Regex("[a-f0-9]{64}"))) return trimmed
        return try {
            val uri = URI(trimmed)
            if (!ServiceOrigin.contains(origin, trimmed) || uri.path != "/reset-password" || uri.rawFragment != null) return null
            val tokens = (uri.rawQuery ?: "").split('&').mapNotNull { entry ->
                val parts = entry.split('=', limit = 2)
                if (parts.size == 2 && parts[0] == "token") java.net.URLDecoder.decode(parts[1], "UTF-8") else null
            }
            tokens.singleOrNull()?.takeIf { it.matches(Regex("[a-f0-9]{64}")) }
        } catch (_: Exception) { null }
    }


    private suspend fun request(path: String, method: String, body: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        val uri = URI(origin + path)
        require(path.startsWith("/api/") && !path.contains('\\') && uri.rawUserInfo == null &&
            uri.rawFragment == null && ServiceOrigin.contains(origin, uri.toString()) &&
            !uri.path.split('/').contains("..")) { "Invalid API path" }
        val conn = URL(uri.toString()).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.requestMethod = method
            conn.setRequestProperty("Accept", "application/json")
            synchronized(cookies) {
                cookies.get(uri, emptyMap())["Cookie"]?.takeIf { it.isNotEmpty() }?.let {
                    conn.setRequestProperty("Cookie", it.joinToString("; "))
                }
            }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val headers = conn.headerFields.entries.filter { it.key != null }.associate { it.key!! to it.value }
            synchronized(cookies) { cookies.put(uri, headers) }
            val input = if (status in 200..299) conn.inputStream else conn.errorStream
            val result = input?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val text = StringBuilder(); val buf = CharArray(8192)
                while (true) { val n = reader.read(buf); if (n < 0) break; text.append(buf, 0, n); if (text.length > 2_000_000) throw ApiFailure(status, "Response is too large.") }
                text.toString()
            }.orEmpty()
            val json = try { if (result.isBlank()) JSONObject() else JSONObject(result) } catch (_: Exception) { JSONObject() }
            if (status !in 200..299) throw ApiFailure(status, json.optString("error", "Request failed. Please try again."))
            json
        } finally { conn.disconnect() }
    }

    private fun protectedGet(path: String, method: String = "GET"): HttpURLConnection {
        val uri = URI(origin + path)
        require(path.startsWith("/api/") && !path.contains('\\') && uri.rawFragment == null &&
            ServiceOrigin.contains(origin, uri.toString()) && !uri.path.split('/').contains(".."))
        val conn = URL(uri.toString()).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.requestMethod = method
        synchronized(cookies) { cookies.get(uri, emptyMap())["Cookie"]?.takeIf { it.isNotEmpty() }?.let { conn.setRequestProperty("Cookie", it.joinToString("; ")) } }
        return conn
    }

    suspend fun upload(video: Boolean, open: () -> java.io.InputStream?): JSONObject = withContext(Dispatchers.IO) {
        val path = if (video) "/api/course-media" else "/api/media"
        val conn = protectedGet(path, "POST")
        val boundary = "Ugani" + java.util.UUID.randomUUID().toString().replace("-", "")
        val limit = if (video) 250L * 1024 * 1024 else 5L * 1024 * 1024
        try {
            conn.doOutput = true
            conn.setChunkedStreamingMode(32768)
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val source = open() ?: throw ApiFailure(0, "Unable to open selected file.")
            source.use { input -> conn.outputStream.use { output ->
                val name = if (video) "video.mp4" else "resource"
                output.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$name\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray(Charsets.UTF_8))
                val buf = ByteArray(32768); var total = 0L
                while (true) { kotlinx.coroutines.currentCoroutineContext().ensureActive(); val n = input.read(buf); if (n < 0) break; total += n; if (total > limit) throw ApiFailure(0, "Selected file is too large."); output.write(buf, 0, n) }
                output.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            } }
            val status = conn.responseCode
            val input = if (status in 200..299) conn.inputStream else conn.errorStream
            val raw = input?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val result = StringBuilder(); val buf = CharArray(4096)
                while (true) { val n = reader.read(buf); if (n < 0) break; result.append(buf, 0, n); if (result.length > 100000) throw ApiFailure(status, "Response is too large.") }
                result.toString()
            }.orEmpty()
            val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
            if (status !in 200..299) throw ApiFailure(status, json.optString("error", "Upload failed."))
            json
        } finally { conn.disconnect() }
    }

    suspend fun mediaType(id: Int): String = withContext(Dispatchers.IO) {
        require(id > 0)
        val conn = protectedGet("/api/media/$id", "HEAD")
        try {
            if (conn.responseCode !in 200..299) throw ApiFailure(conn.responseCode, "Resource is unavailable.")
            conn.contentType?.substringBefore(';') ?: "application/octet-stream"
        } finally { conn.disconnect() }
    }

    suspend fun videoSize(id: Int): Long = withContext(Dispatchers.IO) {
        require(id > 0)
        val conn = protectedGet("/api/media/$id", "HEAD")
        try {
            if (conn.responseCode != 200 || conn.contentType?.substringBefore(';') != "video/mp4") throw ApiFailure(conn.responseCode, "Video is unavailable.")
            conn.contentLengthLong.takeIf { it in 1..(250L * 1024 * 1024) } ?: throw ApiFailure(0, "Invalid video size.")
        } finally { conn.disconnect() }
    }

    // Called by MediaPlayer's worker thread; never follows redirects or sends cookies to another origin.
    fun readVideoRange(id: Int, offset: Long, length: Int): ByteArray {
        require(id > 0 && offset >= 0 && length in 1..(512 * 1024) && offset <= Long.MAX_VALUE - length)
        val conn = protectedGet("/api/media/$id")
        try {
            conn.setRequestProperty("Range", "bytes=$offset-${offset + length - 1}")
            conn.setRequestProperty("Accept-Encoding", "identity")
            if (conn.responseCode != 206 || conn.contentType?.substringBefore(';') != "video/mp4") throw ApiFailure(conn.responseCode, "Video range is unavailable.")
            val header = conn.getHeaderField("Content-Range") ?: throw ApiFailure(0, "Invalid video range.")
            val range = Regex("bytes (\\d+)-(\\d+)/(\\d+)").matchEntire(header) ?: throw ApiFailure(0, "Invalid video range.")
            val start = range.groupValues[1].toLongOrNull() ?: throw ApiFailure(0, "Invalid video range.")
            val end = range.groupValues[2].toLongOrNull() ?: throw ApiFailure(0, "Invalid video range.")
            val total = range.groupValues[3].toLongOrNull() ?: throw ApiFailure(0, "Invalid video range.")
            if (start != offset || end < start || end - start >= length || end >= total || total > 250L * 1024 * 1024) throw ApiFailure(0, "Invalid video range.")
            val expected = (end - start + 1).toInt()
            val output = java.io.ByteArrayOutputStream(expected)
            conn.inputStream.use { input ->
                val buffer = ByteArray(32768); var remaining = expected
                while (remaining > 0) { val n = input.read(buffer, 0, minOf(buffer.size, remaining)); if (n < 0) throw ApiFailure(0, "Incomplete video range."); output.write(buffer, 0, n); remaining -= n }
            }
            return output.toByteArray()
        } finally { conn.disconnect() }
    }

    suspend fun saveMedia(id: Int, open: () -> java.io.OutputStream?) = withContext(Dispatchers.IO) {
        require(id > 0)
        val conn = protectedGet("/api/media/$id")
        try {
            if (conn.responseCode !in 200..299) throw ApiFailure(conn.responseCode, "Resource is unavailable.")
            val limit = 250L * 1024 * 1024
            if (conn.contentLengthLong > limit) throw ApiFailure(0, "Resource is too large.")
            val output = open() ?: throw ApiFailure(0, "Cannot open destination.")
            output.use { target -> conn.inputStream.use { input ->
                val buffer = ByteArray(32768); var total = 0L
                while (true) { val n = input.read(buffer); if (n < 0) break; total += n; if (total > limit) throw ApiFailure(0, "Resource is too large."); target.write(buffer, 0, n) }
            } }
        } finally { conn.disconnect() }
    }

    suspend fun captions(courseId: Int, lessonId: Int, language: String): String = withContext(Dispatchers.IO) {
        require(courseId > 0 && lessonId > 0 && language in listOf("en", "sw"))
        val conn = protectedGet("/api/lms/courses/$courseId/lessons/$lessonId/captions/$language")
        try {
            if (conn.responseCode !in 200..299) throw ApiFailure(conn.responseCode, "Captions are unavailable.")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val text = StringBuilder(); val buffer = CharArray(4096)
                while (true) { val n = reader.read(buffer); if (n < 0) break; text.append(buffer, 0, n); if (text.length > 110_000) throw ApiFailure(0, "Captions are too large.") }
                text.toString()
            }
        } finally { conn.disconnect() }
    }

    companion object {
        fun query(value: String): String = URLEncoder.encode(value, "UTF-8")
        fun dpoUrl(value: String): Boolean = try {
            val uri = URI(value)
            uri.scheme == "https" && uri.host == "secure.3gdirectpay.com" && uri.port == -1 &&
                uri.rawUserInfo == null && uri.path == "/payv3.php" && uri.rawFragment == null
        } catch (_: Exception) { false }
    }
}
