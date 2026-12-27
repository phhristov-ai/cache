
package com.example.cache.server

import com.example.cache.api.CacheRequest
import com.example.cache.api.CacheResponse
import com.example.cache.core.CacheKey
import com.example.cache.storage.InMemoryCache
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CacheRequestHandlerTest {

    @Test
    fun `should handle PUT and GET requests`() {
        val cache = InMemoryCache(maxSize = 10)

        cache.use {
            val handler = CacheRequestHandler(it)

            assertEquals(
                CacheResponse.Success,
                handler.handle(
                    CacheRequest.Put("user:1", "John")
                )
            )

            assertEquals(
                CacheResponse.Value("John"),
                handler.handle(
                    CacheRequest.Get("user:1")
                )
            )
        }
    }

    @Test
    fun `should return null for missing key`() {
        val cache = InMemoryCache(maxSize = 10)

        cache.use {
            val handler = CacheRequestHandler(it)

            assertEquals(
                CacheResponse.Value(null),
                handler.handle(
                    CacheRequest.Get("missing")
                )
            )
        }
    }

    @Test
    fun `should handle DELETE requests`() {
        val cache = InMemoryCache(maxSize = 10)

        cache.use {
            val handler = CacheRequestHandler(it)

            it.put(CacheKey("user:1"), "John")

            assertEquals(
                CacheResponse.BooleanResult(true),
                handler.handle(
                    CacheRequest.Delete("user:1")
                )
            )

            assertEquals(
                CacheResponse.BooleanResult(false),
                handler.handle(
                    CacheRequest.Delete("user:1")
                )
            )
        }
    }

    @Test
    fun `should handle EXISTS requests`() {
        val cache = InMemoryCache(maxSize = 10)

        cache.use {
            val handler = CacheRequestHandler(it)

            it.put(CacheKey("user:1"), "John")

            assertEquals(
                CacheResponse.BooleanResult(true),
                handler.handle(
                    CacheRequest.Exists("user:1")
                )
            )

            assertEquals(
                CacheResponse.BooleanResult(false),
                handler.handle(
                    CacheRequest.Exists("missing")
                )
            )
        }
    }

    @Test
    fun `should forward TTL in PUT request`() {
        val cache = InMemoryCache(maxSize = 10)

        cache.use {
            val handler = CacheRequestHandler(it)

            handler.handle(
                CacheRequest.Put(
                    key = "temporary",
                    value = "value",
                    ttlMillis = 60_000
                )
            )

            assertEquals(
                "value",
                it.get(CacheKey("temporary"))
            )
        }
    }
}
