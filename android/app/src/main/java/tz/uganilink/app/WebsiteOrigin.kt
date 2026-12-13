package tz.uganilink.app

import java.net.URI
import java.util.Locale

/** A user-supplied origin, never a URL containing credentials, path, query or fragment. */
object WebsiteOrigin {
    fun normalize(input: String, allowEmulatorHttp: Boolean): String? {
        return try {
            val uri = URI(input.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            if (uri.isOpaque || uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null ||
                !(uri.rawPath.isNullOrEmpty() || uri.rawPath == "/") || uri.port > 65535 || uri.port == 0 ||
                uri.rawAuthority?.endsWith(":") == true) return null
            if (scheme != "https" && !(allowEmulatorHttp && scheme == "http" && host == "10.0.2.2")) return null
            URI(scheme, null, host, uri.port, null, null, null).toASCIIString()
        } catch (_: Exception) { null }
    }

    fun contains(origin: String, url: String): Boolean = try {
        val base = URI(origin)
        val target = URI(url)
        fun port(uri: URI): Int = if (uri.port >= 0) uri.port else if (uri.scheme.equals("https", true)) 443 else 80
        target.rawUserInfo == null && target.host != null &&
            base.scheme.equals(target.scheme, true) && base.host.equals(target.host, true) && port(base) == port(target)
    } catch (_: Exception) { false }
}
