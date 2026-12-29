package com.breakthebarriers.unbar.data.logs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Share/Copy export scrubbing (1.1.0): links, credentials and
 * keys never leave the phone; hosts and IPs stay for debugging.
 */
class LogStoreExportTest {

    private fun exportOf(message: String): String {
        val store = LogStore()
        store.error("Test", message)
        return store.formatForExport()
    }

    @Test
    fun subscriptionLinkPathIsRedactedHostKept() {
        val out = exportOf("Added https://sub.example.com:2053/secretpath?token=abc123: 8 servers")
        assertTrue(out.contains("https://sub.example.com:2053/[redacted]"))
        assertFalse(out.contains("secretpath"))
        assertFalse(out.contains("abc123"))
    }

    @Test
    fun configLinkAndCredentialsAreRedacted() {
        val out = exportOf("Imported unbar://eyJ6b25lIjoiYSJ9 password=hunter2 a@b.com")
        assertTrue(out.contains("unbar://[redacted]"))
        assertTrue(out.contains("password=[redacted]"))
        assertFalse(out.contains("hunter2"))
        assertFalse(out.contains("a@b.com"))
    }

    @Test
    fun longBase64KeyIsRedacted() {
        val key = "A".repeat(43) + "="
        val out = exportOf("key $key")
        assertFalse(out.contains(key))
    }

    @Test
    fun psiphonUpstreamProxyUrlIsRedacted() {
        val out = exportOf("upstream socks5://user1:pass1@127.0.0.1:1080 region=DE")
        assertTrue(out.contains("socks5://[redacted]"))
        assertFalse(out.contains("user1"))
        assertFalse(out.contains("pass1"))
    }

    @Test
    fun queryAndFragmentWithoutPathAreRedacted() {
        val out = exportOf(
            "GET https://sub.example.com?token=abc123 failed, " +
                "see https://example.com#session=xyz789 and https://example.com/?a=b"
        )
        assertTrue(out.contains("https://sub.example.com/[redacted]"))
        assertTrue(out.contains("https://example.com/[redacted]"))
        assertFalse(out.contains("abc123"))
        assertFalse(out.contains("xyz789"))
        assertFalse(out.contains("a=b"))
    }

    @Test
    fun ipv6HostUrlIsRedactedHostKept() {
        val out = exportOf(
            "fetch https://[2001:db8::1]:2053/secretpath?token=abc123 " +
                "and https://[2001:db8::2]?key=xyz789 and https://[2001:db8::3]:8443 ok"
        )
        assertTrue(out.contains("https://[2001:db8::1]:2053/[redacted]"))
        assertTrue(out.contains("https://[2001:db8::2]/[redacted]"))
        assertTrue(out.contains("https://[2001:db8::3]:8443"))
        assertFalse(out.contains("secretpath"))
        assertFalse(out.contains("abc123"))
        assertFalse(out.contains("xyz789"))
    }

    @Test
    fun zoneAndIpsStay() {
        val out = exportOf("Connected to r.example.net (203.0.113.7) resolver 5.200.14.3")
        assertTrue(out.contains("r.example.net"))
        assertTrue(out.contains("203.0.113.7"))
        assertTrue(out.contains("5.200.14.3"))
    }

    @Test
    fun telegramProxyLinkIsRedacted() {
        val out = exportOf("share tg://socks?server=192.168.1.1&port=8090&user=u1&pass=secretpw")
        assertTrue(out.contains("tg://[redacted]"))
        assertFalse(out.contains("secretpw"))
        assertFalse(out.contains("u1"))
    }

    @Test
    fun authorizationHeadersAreRedacted() {
        val out = exportOf(
            "Proxy-Authorization: Basic dXNlcjpwYXNz Authorization: Bearer abc.def.ghi"
        )
        assertFalse(out.contains("dXNlcjpwYXNz"))
        assertFalse(out.contains("abc.def.ghi"))
        assertTrue(out.contains("Proxy-Authorization: [redacted]"))
        assertTrue(out.contains("Authorization: [redacted]"))
    }

    @Test
    fun base64UrlAndJwtAreRedacted() {
        val urlKey = "Ab3-_xY9".repeat(6) // 48 chars, URL-safe alphabet
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.signaturepart"
        val out = exportOf("key $urlKey token $jwt")
        assertFalse(out.contains(urlKey))
        assertFalse(out.contains(jwt))
        assertFalse(out.contains("eyJzdWIiOiIxMjM0NTY3ODkwIn0"))
    }

    @Test
    fun quotedJsonCredentialsAreRedacted() {
        val out = exportOf(
            "body {\"password\":\"hunter2\",\"user\":\"u\"} and 'pass': 's3cr3t' and \"token\" : \"tk-123\""
        )
        assertFalse(out.contains("hunter2"))
        assertFalse(out.contains("s3cr3t"))
        assertFalse(out.contains("tk-123"))
        assertTrue(out.contains("password=[redacted]"))
    }

    @Test
    fun bearerWithoutColonIsRedacted() {
        val out = exportOf("Authorization Bearer abcdefgh12345 and bearer zyxwvut987654321")
        assertFalse(out.contains("abcdefgh12345"))
        assertFalse(out.contains("zyxwvut987654321"))
        assertTrue(out.contains("Authorization: [redacted]"))
        // A plain status line without a scheme stays readable.
        assertTrue(exportOf("Authorization failed for user").contains("Authorization failed"))
    }

    @Test
    fun schemelessSubscriptionPathIsRedacted() {
        val out = exportOf("fetching sub.example.com/secret-path-123 and sub.example.com:8443/abc?x=1")
        assertFalse(out.contains("secret-path-123"))
        assertFalse(out.contains("abc?x=1"))
        assertTrue(out.contains("sub.example.com/[redacted]"))
        assertTrue(out.contains("sub.example.com:8443/[redacted]"))
        // CIDRs and file paths are not hosts with a path.
        val keep = exportOf("Skipped 10.0.0.0/16: 65536 addresses; file /data/user/0/x/files/hev.log")
        assertTrue(keep.contains("10.0.0.0/16"))
        assertTrue(keep.contains("/data/user/0/x/files/hev.log"))
    }

    @Test
    fun anySchemeLinkIsRedacted() {
        val out = exportOf(
            "import vless://uuid@host:443?security=reality#name vmess://eyJhZGQiOiJ4In0= " +
                "trojan://pw@h:443 ss://YWVz@h:8388 hy2://pw@h:443"
        )
        assertTrue(out.contains("vless://[redacted]"))
        assertTrue(out.contains("vmess://[redacted]"))
        assertTrue(out.contains("trojan://[redacted]"))
        assertTrue(out.contains("ss://[redacted]"))
        assertTrue(out.contains("hy2://[redacted]"))
        assertFalse(out.contains("uuid@host"))
        assertFalse(out.contains("pw@h"))
        assertFalse(out.contains("YWVz"))
    }
}
