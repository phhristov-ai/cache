
package com.example.cache.persistence

import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

class FileSnapshotStore(
    private val path: Path
) : SnapshotStore {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    override fun save(snapshot: CacheSnapshot) {
        val parent = path.toAbsolutePath().parent

        Files.createDirectories(parent)

        val temporaryPath = parent.resolve(
            "${path.fileName}.tmp"
        )

        val content = json.encodeToString(snapshot)

        Files.writeString(
            temporaryPath,
            content,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE
        )

        try {
            Files.move(
                temporaryPath,
                path,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(
                temporaryPath,
                path,
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    override fun load(): CacheSnapshot? {
        if (!Files.exists(path)) {
            return null
        }

        val content = Files.readString(path)

        return json.decodeFromString<CacheSnapshot>(content)
    }
}
