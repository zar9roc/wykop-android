package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlacklistInputTest {
    @Test
    fun `key strips prefix, whitespace and case`() {
        assertEquals("kroguc", blacklistNameKey("  @Kroguc "))
        assertEquals("heheszki", blacklistNameKey("#HeHeSzki"))
        assertEquals("nick-z-myslnikiem", blacklistNameKey("Nick-z-myslnikiem"))
        assertEquals("", blacklistNameKey(" @ "))
    }

    @Test
    fun `already blocked ignores case and prefixes`() {
        assertTrue(isOnBlacklist("@kroguc", listOf("Kroguc", "inny")))
        assertTrue(isOnBlacklist("POLITYKA", listOf("#polityka")))
        assertTrue(isOnBlacklist("Example.com", listOf("example.com")))
    }

    @Test
    fun `not blocked for partial match or empty input`() {
        assertFalse(isOnBlacklist("krog", listOf("kroguc")))
        assertFalse(isOnBlacklist("kroguc", emptyList()))
        assertFalse(isOnBlacklist("@", listOf("")))
    }

    @Test
    fun `typed name is not offered when a suggestion matches it`() {
        assertFalse(shouldOfferTypedBlacklistName("kroguc", listOf("Kroguc", "kroguc2")))
        assertFalse(shouldOfferTypedBlacklistName("@Kroguc", listOf("kroguc")))
        assertFalse(shouldOfferTypedBlacklistName("HeHeSzki", listOf("#heheszki")))
    }

    @Test
    fun `typed name is offered when no suggestion matches it`() {
        assertTrue(shouldOfferTypedBlacklistName("krog", listOf("kroguc", "krogulec")))
        assertTrue(shouldOfferTypedBlacklistName("kroguc", emptyList()))
    }

    @Test
    fun `domain strips scheme, www and path`() {
        assertEquals("example.com", normalizeBlacklistDomain("https://www.example.com/a/b?c=d#e"))
        assertEquals("example.com", normalizeBlacklistDomain("  HTTP://Example.COM  "))
        assertEquals("sub.example.co.uk", normalizeBlacklistDomain("sub.example.co.uk/"))
        assertEquals("example.com", normalizeBlacklistDomain("example.com:8080/x"))
        assertEquals("example.com", normalizeBlacklistDomain("www.example.com."))
        assertEquals("example.com", normalizeBlacklistDomain("https://user:pass@example.com/x"))
        assertEquals("żółw.pl", normalizeBlacklistDomain("Żółw.pl"))
        assertEquals("my-site.pl", normalizeBlacklistDomain("my-site.pl?x=1"))
    }

    @Test
    fun `invalid domains are rejected`() {
        assertNull(normalizeBlacklistDomain(""))
        assertNull(normalizeBlacklistDomain("   "))
        assertNull(normalizeBlacklistDomain("example"))
        assertNull(normalizeBlacklistDomain("https://"))
        assertNull(normalizeBlacklistDomain("exa mple.com"))
        assertNull(normalizeBlacklistDomain("-example.com"))
        assertNull(normalizeBlacklistDomain("example-.com"))
        assertNull(normalizeBlacklistDomain("example..com"))
        assertNull(normalizeBlacklistDomain("example.c"))
        assertNull(normalizeBlacklistDomain("192.168.0.1"))
        assertNull(normalizeBlacklistDomain("exa_mple.com"))
    }
}
