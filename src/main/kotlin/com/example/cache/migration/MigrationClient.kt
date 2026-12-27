package com.example.cache.migration

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class MigrationClient(
    host: String,
    port: Int,
    connectTimeoutMillis: Int = 3_000,
    socketTimeoutMillis: Int = 5_000
) : AutoCloseable {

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

    fun ping(): Boolean {
        return execute(MigrationRequest.Ping) {
            it is MigrationResponse.Pong
        }
    }

    fun exportEntries(
        afterKey: String? = null,
        limit: Int = 100
    ): List<CacheEntryTransfer> {

        return execute(
            MigrationRequest.ExportEntries(
                afterKey = afterKey,
                limit = limit
            )
        ) {
            val response = it as? MigrationResponse.Entries
                ?: throw unexpectedResponse(it)

            response.entries
        }
    }

    fun importEntries(
        entries: List<CacheEntryTransfer>
    ): Int {

        return execute(
            MigrationRequest.ImportEntries(entries)
        ) {
            val response = it as? MigrationResponse.ImportResult
                ?: throw unexpectedResponse(it)

            response.imported
        }
    }

    private fun <T> execute(
        request: MigrationRequest,
        transform: (MigrationResponse) -> T
    ): T = lock.withLock {

        check(!closed) {
            "MigrationClient is closed"
        }

        try {
            MigrationProtocol.writeRequest(output, request)

            val response = MigrationProtocol.readResponse(input)
                ?: throw EOFException(
                    "Migration server closed the connection"
                )

            if (response is MigrationResponse.Error) {
                throw MigrationServerException(response.message)
            }

            transform(response)

        } catch (exception: MigrationServerException) {
            throw exception
        } catch (exception: Exception) {
            throw MigrationClientException(
                "Communication with migration server failed",
                exception
            )
        }
    }

    private fun unexpectedResponse(
        response: MigrationResponse
    ): IllegalStateException {
        return IllegalStateException(
            "Unexpected migration response: $response"
        )
    }

    override fun close() {
        lock.withLock {
            if (closed) return

            closed = true
            socket.close()
        }
    }
}

class MigrationClientException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

class MigrationServerException(
    message: String
) : RuntimeException(message)