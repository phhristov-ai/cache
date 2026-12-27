
package com.example.cache.api

import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

object CacheProtocol {

    private const val MAX_FRAME_SIZE = 1_048_576 // 1 MB

    private val json = Json {
        encodeDefaults = true
    }

    fun readRequest(input: InputStream): CacheRequest? {
        val payload = readFrame(input) ?: return null

        return json.decodeFromString(
            payload.decodeToString()
        )
    }

    fun readResponse(input: InputStream): CacheResponse? {
        val payload = readFrame(input) ?: return null

        return json.decodeFromString(
            payload.decodeToString()
        )
    }

    fun writeRequest(
        output: OutputStream,
        request: CacheRequest
    ) {
        writeFrame(
            output,
            json.encodeToString(request).encodeToByteArray()
        )
    }

    fun writeResponse(
        output: OutputStream,
        response: CacheResponse
    ) {
        writeFrame(
            output,
            json.encodeToString(response).encodeToByteArray()
        )
    }

    private fun readFrame(input: InputStream): ByteArray? {
        val dataInput = DataInputStream(input)

        // EOF before the first length byte means a clean connection close.
        val firstByte = dataInput.read()

        if (firstByte == -1) {
            return null
        }

        // Read the remaining three bytes of the length header.
        val length = (firstByte shl 24) or
                (dataInput.readUnsignedByte() shl 16) or
                (dataInput.readUnsignedByte() shl 8) or
                dataInput.readUnsignedByte()

        require(length in 1..MAX_FRAME_SIZE) {
            "Invalid frame size: $length"
        }

        val payload = ByteArray(length)

        dataInput.readFully(payload)

        return payload
    }

    private fun writeFrame(
        output: OutputStream,
        payload: ByteArray
    ) {
        require(payload.size in 1..MAX_FRAME_SIZE) {
            "Invalid frame size: ${payload.size}"
        }

        val dataOutput = DataOutputStream(output)

        dataOutput.writeInt(payload.size)
        dataOutput.write(payload)
        dataOutput.flush()
    }
}
