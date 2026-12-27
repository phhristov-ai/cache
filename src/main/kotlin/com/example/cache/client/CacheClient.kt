
package com.example.cache.client

import com.example.cache.api.CacheProtocol
import com.example.cache.api.CacheRequest
import com.example.cache.api.CacheResponse
import com.example.cache.core.Cache
import com.example.cache.core.CacheKey
import com.example.cache.core.CacheStats
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class CacheClient(
    host: String,
    port: Int,
    connectTimeoutMillis: Int = 3_000,
    socketTimeoutMillis: Int = 5_000
) : Cache, AutoCloseable {

    private val lock = ReentrantLock()

    private val socket = Socket()

    private val input: BufferedInputStream
    private val output: BufferedOutputStream

    private var closed = false

    init {
        require(port in 1..65535) {
            "Invalid port: $port"
        }

        require(connectTimeoutMillis > 0) {
            "Connection timeout must be positive"
        }

        require(socketTimeoutMillis > 0) {
            "Socket timeout must be positive"
        }

        socket.connect(
            InetSocketAddress(host, port),
            connectTimeoutMillis
        )

        socket.soTimeout = socketTimeoutMillis

        input = BufferedInputStream(
            socket.getInputStream()
        )

        output = BufferedOutputStream(
            socket.getOutputStream()
        )
    }

    override fun put(
        key: CacheKey,
        value: String,
        ttlMillis: Long?
    ) {
        execute(
            CacheRequest.Put(
                key = key.value,
                value = value,
                ttlMillis = ttlMillis
            )
        ) {
            it is CacheResponse.Success
        }
    }

    override fun get(key: CacheKey): String? {
        return execute(
            CacheRequest.Get(key.value)
        ) {
            (it as? CacheResponse.Value)?.value
                ?: if (it is CacheResponse.Value) {
                    null
                } else {
                    throw unexpectedResponse(it)
                }
        }
    }

    override fun delete(key: CacheKey): Boolean {
        return execute(
            CacheRequest.Delete(key.value)
        ) {
            (it as? CacheResponse.BooleanResult)?.result
                ?: throw unexpectedResponse(it)
        }
    }

    override fun exists(key: CacheKey): Boolean {
        return execute(
            CacheRequest.Exists(key.value)
        ) {
            (it as? CacheResponse.BooleanResult)?.result
                ?: throw unexpectedResponse(it)
        }
    }

    override fun stats(): CacheStats {
        return execute(CacheRequest.Stats) {
            val response = it as? CacheResponse.Stats
                ?: throw unexpectedResponse(it)

            CacheStats(
                hits = response.hits,
                misses = response.misses,
                evictions = response.evictions,
                size = response.size
            )
        }
    }

    private fun <T> execute(
        request: CacheRequest,
        transform: (CacheResponse) -> T
    ): T = lock.withLock {
        check(!closed) {
            "CacheClient is closed"
        }

        try {
            CacheProtocol.writeRequest(output, request)

            val response = CacheProtocol.readResponse(input)
                ?: throw EOFException(
                    "Server closed the connection"
                )

            if (response is CacheResponse.Error) {
                throw CacheServerException(response.message)
            }

            transform(response)

        } catch (exception: CacheServerException) {
            throw exception
        } catch (exception: Exception) {
            throw CacheClientException(
                "Communication with cache server failed",
                exception
            )
        }
    }

    private fun unexpectedResponse(
        response: CacheResponse
    ): IllegalStateException {
        return IllegalStateException(
            "Unexpected server response: $response"
        )
    }

    fun ping(): Boolean {
        return execute(CacheRequest.Ping) {
            it is CacheResponse.Pong
        }
    }

    override fun close() {
        lock.withLock {
            if (closed) return

            closed = true
            socket.close()
        }
    }
}


class CacheClientException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

class CacheServerException(
    message: String
) : RuntimeException(message)
