package dev.heems.labdeck.net.tls

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PinnedClientCacheTest {
    @Test
    fun leastRecentlyUsedClientIsEvicted() {
        val cache = PinnedClientCache(maxSize = 2)
        val first = OkHttpClient()
        val second = OkHttpClient()
        val third = OkHttpClient()
        val a = HostKey.of("a.example.lab", 443)
        val b = HostKey.of("b.example.lab", 443)
        val c = HostKey.of("c.example.lab", 443)
        assertEquals(null, cache.put(a, 1, first))
        assertEquals(null, cache.put(b, 1, second))
        assertSame(first, cache.get(a, 1))
        val evicted = cache.put(c, 1, third)
        assertSame(second, evicted)
        assertSame(first, cache.get(a, 1))
        assertEquals(null, cache.get(b, 1))
    }
}
