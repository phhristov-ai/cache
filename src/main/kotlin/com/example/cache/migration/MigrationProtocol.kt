package com.example.cache.migration

import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

object MigrationProtocol {

    private const val MAX_FRAME_SIZE = 1_048_576

    private val json = Json {
        encodeDefaults = true
    }

    fun readRequest(
        input: InputStream
    ): MigrationRequest? {

        val payload = readFrame(input) ?: return null

        return json.decodeFromString(
            payload.decodeToString()
        )
    }

    fun readResponse(
        input: InputStream
    ): MigrationResponse? {

        val payload = readFrame(input) ?: return null

        return json.decodeFromString(
            payload.decodeToString()
        )
    }

    fun writeRequest(
        output: OutputStream,
        request: MigrationRequest
    ) {
        writeFrame(
            output,
            json.encodeToString(request).encodeToByteArray()
        )
    }

    fun writeResponse(
        output: OutputStream,
        response: MigrationResponse
    ) {
        writeFrame(
            output,
            json.encodeToString(response).encodeToByteArray()
        )
    }

    private fun readFrame(
        input: InputStream
    ): ByteArray? {

        val dataInput = DataInputStream(input)

        val firstByte = dataInput.read()

        if (firstByte == -1) {
            return null
        }

        val length = (firstByte shl 24) or
                (dataInput.readUnsignedByte() shl 16) or
                (dataInput.readUnsignedByte() shl 8) or
                dataInput.readUnsignedByte()

        require(length in 1..MAX_FRAME_SIZE) {
            "Invalid migration frame size: $length"
        }

        return ByteArray(length).also {
            dataInput.readFully(it)
        }
    }

    private fun writeFrame(
        output: OutputStream,
        payload: ByteArray
    ) {

        require(payload.size in 1..MAX_FRAME_SIZE) {
            "Invalid migration frame size: ${payload.size}"
        }

        val dataOutput = DataOutputStream(output)

        dataOutput.writeInt(payload.size)
        dataOutput.write(payload)
        dataOutput.flush()
    }
}