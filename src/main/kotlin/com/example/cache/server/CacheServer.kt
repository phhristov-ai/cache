
package com.example.cache.server

import com.example.cache.api.CacheProtocol
import com.example.cache.api.CacheResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

class CacheServer(
    private val requestHandler: CacheRequestHandler,
    private val host: String = "127.0.0.1",
    private val port: Int = 9000
) : AutoCloseable {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO
    )

    private val activeSockets =
        ConcurrentHashMap.newKeySet<Socket>()

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private var started = false
    private var stopped = false

    @Synchronized
    fun start() {
        check(!started && !stopped) {
            "Server has already been started or stopped"
        }

        require(port in 0..65535) {
            "Invalid port: $port"
        }

        val socket = ServerSocket()

        try {
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(host, port))

            serverSocket = socket
            started = true

            acceptJob = scope.launch {
                acceptConnections(socket)
            }
        } catch (exception: Exception) {
            socket.close()
            throw exception
        }
    }

    val boundPort: Int
        get() = checkNotNull(serverSocket) {
            "Server has not been started"
        }.localPort

    private suspend fun acceptConnections(
        server: ServerSocket
    ) {
        while (scope.isActive) {
            try {
                val clientSocket = server.accept()

                activeSockets.add(clientSocket)
                if (!scope.isActive) {
                    activeSockets.remove(clientSocket)
                    clientSocket.close()
                    break
                }

                scope.launch {
                    handleClient(clientSocket)
                }

            } catch (_: Exception) {
                if (!scope.isActive || server.isClosed) {
                    break
                }

                // A failed accept must not terminate the server.
                continue
            }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.use { socket ->
                val input = BufferedInputStream(
                    socket.getInputStream()
                )

                val output = BufferedOutputStream(
                    socket.getOutputStream()
                )

                while (!socket.isClosed) {
                    val request = try {
                        CacheProtocol.readRequest(input)
                    } catch (_: EOFException) {
                        break
                    } catch (_: Exception) {
                        // Invalid or incomplete protocol frame.
                        break
                    } ?: break

                    val response = try {
                        requestHandler.handle(request)
                    } catch (exception: Exception) {
                        CacheResponse.Error(
                            exception.message ?: "Request failed"
                        )
                    }

                    try {
                        CacheProtocol.writeResponse(
                            output,
                            response
                        )
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        } finally {
            activeSockets.remove(client)
        }
    }

    @Synchronized
    fun stop() {
        if (stopped) return

        stopped = true

        serverSocket?.close()

        activeSockets.forEach { socket ->
            runCatching { socket.close() }
        }

        scope.cancel()
    }

    override fun close() {
        stop()
    }
}
