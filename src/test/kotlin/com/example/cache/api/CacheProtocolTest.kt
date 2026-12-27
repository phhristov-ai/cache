
package com.example.cache.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class CacheProtocolTest {

    @Test
    fun `should serialize and deserialize PUT request`() {
        val output = ByteArrayOutputStream()

        val request = CacheRequest.Put(
            key = "user:1",
            value = "John",
            ttlMillis = 30_000
        )

        CacheProtocol.writeRequest(output, request)

        val restored = CacheProtocol.readRequest(
            ByteArrayInputStream(output.toByteArray())
        )

        assertEquals(request, restored)
    }

    @Test
    fun `should serialize and deserialize GET request`() {
        val output = ByteArrayOutputStream()

        val request = CacheRequest.Get("user:1")

        CacheProtocol.writeRequest(output, request)

        val restored = CacheProtocol.readRequest(
            ByteArrayInputStream(output.toByteArray())
        )

        assertEquals(request, restored)
    }

    @Test
    fun `should serialize and deserialize response`() {
        val output = ByteArrayOutputStream()

        val response = CacheResponse.Value("John")

        CacheProtocol.writeResponse(output, response)

        val restored = CacheProtocol.readResponse(
            ByteArrayInputStream(output.toByteArray())
        )

        assertEquals(response, restored)
    }

    @Test
    fun `should support multiple messages in same stream`() {
        val output = ByteArrayOutputStream()

        CacheProtocol.writeRequest(
            output,
            CacheRequest.Get("A")
        )

        CacheProtocol.writeRequest(
            output,
            CacheRequest.Delete("B")
        )

        val input = ByteArrayInputStream(output.toByteArray())

        assertEquals(
            CacheRequest.Get("A"),
            CacheProtocol.readRequest(input)
        )

        assertEquals(
            CacheRequest.Delete("B"),
            CacheProtocol.readRequest(input)
        )

        assertNull(CacheProtocol.readRequest(input))
    }

    @Test
    fun `should support values containing newlines`() {
        val output = ByteArrayOutputStream()

        val request = CacheRequest.Put(
            key = "message",
            value = "Hello\nDistributed\nCache"
        )

        CacheProtocol.writeRequest(output, request)

        val restored = CacheProtocol.readRequest(
            ByteArrayInputStream(output.toByteArray())
        )

        assertEquals(request, restored)
    }

    @Test
    fun `should reject invalid frame size`() {
        val invalidHeader = byteArrayOf(
            0x7F,
            0xFF.toByte(),
            0xFF.toByte(),
            0xFF.toByte()
        )

        assertThrows(IllegalArgumentException::class.java) {
            CacheProtocol.readRequest(
                ByteArrayInputStream(invalidHeader)
            )
        }
    }
}
