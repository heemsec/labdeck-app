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
        assertEquals(emptyList<OkHttpClient>(), cache.put(a, 1, first))
        assertEquals(emptyList<OkHttpClient>(), cache.put(b, 1, second))
        assertSame(first, cache.get(a, 1))
        val evicted = cache.put(c, 1, third)
        assertSame(second, evicted.single())
        assertSame(first, cache.get(a, 1))
        assertEquals(null, cache.get(b, 1))
    }

    @Test
    fun replacingAStaleVersionReturnsTheOldClient() {
        val cache = PinnedClientCache(maxSize = 2)
        val key = HostKey.of("nas.example.lab", 443)
        val first = OkHttpClient()
        val newer = OkHttpClient()
        cache.put(key, 1, first)
        assertSame(first, cache.put(key, 2, newer).single())
        assertSame(newer, cache.get(key, 2))
        assertEquals(null, cache.get(key, 1))
    }
}
