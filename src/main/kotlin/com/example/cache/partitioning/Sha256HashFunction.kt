package com.example.cache.partitioning

import java.nio.ByteBuffer
import java.security.MessageDigest

class Sha256HashFunction : HashFunction {

    override fun hash(value: String): Long {
        val digest = MessageDigest
            .getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))

        return ByteBuffer.wrap(digest, 0, 8).long
    }
}