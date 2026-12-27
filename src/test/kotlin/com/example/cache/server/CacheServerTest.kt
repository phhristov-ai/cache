
package com.example.cache.server

import com.example.cache.api.CacheProtocol
import com.example.cache.api.CacheRequest
import com.example.cache.api.CacheResponse
import com.example.cache.storage.InMemoryCache
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.net.Socket

class CacheServerTest {

    @Test
    fun `should process requests over TCP`() {
        val cache = InMemoryCache(maxSize = 100)

        cache.use {
            val server = CacheServer(
                requestHandler = CacheRequestHandler(it),
                port = 0
            )

            server.use {
                server.start()

                Socket("127.0.0.1", server.boundPort).use { client ->
                    client.soTimeout = 3_000

                    val input = client.getInputStream()
                    val output = client.getOutputStream()

                    // PUT
                    CacheProtocol.writeRequest(
                        output,
                        CacheRequest.Put("user:1", "John")
                    )

                    assertEquals(
                        CacheResponse.Success,
                        CacheProtocol.readResponse(input)
                    )

                    // GET
                    CacheProtocol.writeRequest(
                        output,
                        CacheRequest.Get("user:1")
                    )

                    assertEquals(
                        CacheResponse.Value("John"),
                        CacheProtocol.readResponse(input)
                    )

                    // EXISTS
                    CacheProtocol.writeRequest(
                        output,
                        CacheRequest.Exists("user:1")
                    )

                    assertEquals(
                        CacheResponse.BooleanResult(true),
                        CacheProtocol.readResponse(input)
                    )

                    // DELETE
                    CacheProtocol.writeRequest(
                        output,
                        CacheRequest.Delete("user:1")
                    )

                    assertEquals(
                        CacheResponse.BooleanResult(true),
                        CacheProtocol.readResponse(input)
                    )

                    // GET after DELETE
                    CacheProtocol.writeRequest(
                        output,
                        CacheRequest.Get("user:1")
                    )

                    assertEquals(
                        CacheResponse.Value(null),
                        CacheProtocol.readResponse(input)
                    )
                }
            }
        }
    }

    @Test
    fun `should accept multiple client connections`() {
        val cache = InMemoryCache(maxSize = 100)

        cache.use {
            val server = CacheServer(
                requestHandler = CacheRequestHandler(it),
                port = 0
            )

            server.use {
                server.start()

                repeat(2) { index ->
                    Socket("127.0.0.1", server.boundPort).use { client ->
                        client.soTimeout = 3_000

                        CacheProtocol.writeRequest(
                            client.getOutputStream(),
                            CacheRequest.Put(
                                "user:$index",
                                "User $index"
                            )
                        )

                        assertEquals(
                            CacheResponse.Success,
                            CacheProtocol.readResponse(
                                client.getInputStream()
                            )
                        )
                    }
                }

                assertEquals(
                    2,
                    cache.stats().size
                )
            }
        }
    }

    @Test
    fun `should return error when cache operation fails`() {
        val cache = InMemoryCache(maxSize = 10)

        cache.use {
            val server = CacheServer(
                requestHandler = CacheRequestHandler(it),
                port = 0
            )

            server.use {
                server.start()

                Socket("127.0.0.1", server.boundPort).use { client ->
                    client.soTimeout = 3_000

                    CacheProtocol.writeRequest(
                        client.getOutputStream(),
                        CacheRequest.Put(
                            key = "invalid",
                            value = "value",
                            ttlMillis = -1
                        )
                    )

                    val response = CacheProtocol.readResponse(
                        client.getInputStream()
                    )

                    org.junit.jupiter.api.Assertions.assertTrue(
                        response is CacheResponse.Error
                    )
                }
            }
        }
    }
}
