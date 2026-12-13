package tz.uganilink.app

import org.junit.Assert.*
import org.junit.Test

class WebsiteOriginTest {
    @Test fun validatesTrustedOrigins() {
        assertEquals("https://example.org", WebsiteOrigin.normalize(" HTTPS://Example.org/ ", false))
        assertEquals("https://example.org:8443", WebsiteOrigin.normalize("https://example.org:8443", false))
        listOf("http://example.org", "https://user:pass@example.org", "https://example.org/path",
            "https://example.org/?x=1", "https://example.org/#fragment", "javascript:alert(1)",
            "https://example.org:99999", "https://example.org:0", "https://example.org:").forEach {
            assertNull(it, WebsiteOrigin.normalize(it, false))
        }
    }
    @Test fun debugHttpIsLimitedToTheEmulatorHost() {
        assertEquals("http://10.0.2.2:5173", WebsiteOrigin.normalize("http://10.0.2.2:5173", true))
        assertNull(WebsiteOrigin.normalize("http://10.0.2.2:5173", false))
        assertNull(WebsiteOrigin.normalize("http://localhost:5173", true))
    }
    @Test fun sameOriginRequiresSchemeHostAndPort() {
        assertTrue(WebsiteOrigin.contains("https://example.org", "https://example.org:443/courses?q=1"))
        assertFalse(WebsiteOrigin.contains("https://example.org", "https://example.org.evil.test/courses"))
        assertFalse(WebsiteOrigin.contains("https://example.org", "https://evil@example.org/courses"))
        assertFalse(WebsiteOrigin.contains("https://example.org", "http://example.org/courses"))
        assertFalse(WebsiteOrigin.contains("https://example.org", "https://example.org:444/courses"))
        assertFalse(WebsiteOrigin.contains("https://example.org", "file:///etc/passwd"))
    }
}
