
package com.example.cache.server

import com.example.cache.api.CacheRequest
import com.example.cache.api.CacheResponse
import com.example.cache.api.CacheResponse.*
import com.example.cache.core.Cache
import com.example.cache.core.CacheKey

class CacheRequestHandler(
    private val cache: Cache
) {

    fun handle(request: CacheRequest): CacheResponse {
        return when (request) {

            is CacheRequest.Put -> {
                cache.put(
                    key = CacheKey(request.key),
                    value = request.value,
                    ttlMillis = request.ttlMillis
                )

                Success
            }

            is CacheRequest.Get -> {
                Value(
                    cache.get(CacheKey(request.key))
                )
            }

            is CacheRequest.Delete -> {
                BooleanResult(
                    cache.delete(CacheKey(request.key))
                )
            }

            is CacheRequest.Exists -> {
                BooleanResult(
                    cache.exists(CacheKey(request.key))
                )
            }

            is CacheRequest.Stats -> {
                val stats = cache.stats()

                Stats(
                    hits = stats.hits,
                    misses = stats.misses,
                    evictions = stats.evictions,
                    size = stats.size
                )
            }

            is CacheRequest.Ping -> Pong


        }
    }
}
