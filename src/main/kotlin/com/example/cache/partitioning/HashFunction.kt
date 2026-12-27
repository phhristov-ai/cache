package com.example.cache.partitioning

fun interface HashFunction {
    fun hash(value: String): Long
}