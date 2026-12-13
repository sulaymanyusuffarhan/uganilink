package tz.uganilink.app

import org.junit.Assert.*
import org.junit.Test

class ServiceOriginTest {
    @Test fun validatesTrustedOrigins() {
        assertEquals("https://example.org", ServiceOrigin.normalize(" HTTPS://Example.org/ ", false))
        assertEquals("https://example.org:8443", ServiceOrigin.normalize("https://example.org:8443", false))
        listOf("http://example.org", "https://user:pass@example.org", "https://example.org/path",
            "https://example.org/?x=1", "https://example.org/#fragment", "javascript:alert(1)",
            "https://example.org:99999", "https://example.org:0", "https://example.org:").forEach {
            assertNull(it, ServiceOrigin.normalize(it, false))
        }
    }
    @Test fun debugHttpIsLimitedToTheEmulatorHost() {
        assertEquals("http://10.0.2.2:5173", ServiceOrigin.normalize("http://10.0.2.2:5173", true))
        assertNull(ServiceOrigin.normalize("http://10.0.2.2:5173", false))
        assertNull(ServiceOrigin.normalize("http://localhost:5173", true))
    }
    @Test fun sameOriginRequiresSchemeHostAndPort() {
        assertTrue(ServiceOrigin.contains("https://example.org", "https://example.org:443/courses?q=1"))
        assertFalse(ServiceOrigin.contains("https://example.org", "https://example.org.evil.test/courses"))
        assertFalse(ServiceOrigin.contains("https://example.org", "https://evil@example.org/courses"))
        assertFalse(ServiceOrigin.contains("https://example.org", "http://example.org/courses"))
        assertFalse(ServiceOrigin.contains("https://example.org", "https://example.org:444/courses"))
        assertFalse(ServiceOrigin.contains("https://example.org", "file:///etc/passwd"))
    }
    @Test fun paymentAndRecoveryDestinationsAreRestricted() {
        val api = NativeApi("https://example.org")
        val token = "a".repeat(64)
        assertEquals(token, api.recoveryToken(token))
        assertEquals(token, api.recoveryToken("https://example.org/reset-password?token=$token"))
        assertNull(api.recoveryToken("https://example.org.evil.test/reset-password?token=$token"))
        assertNull(api.recoveryToken("https://example.org/reset-password?token=$token&token=$token"))
        assertTrue(NativeApi.dpoUrl("https://secure.3gdirectpay.com/payv3.php?ID=abc"))
        assertFalse(NativeApi.dpoUrl("https://secure.3gdirectpay.com.evil.test/payv3.php?ID=abc"))
    }
}
