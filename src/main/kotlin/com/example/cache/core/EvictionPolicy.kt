package com.example.cache.core

interface EvictionPolicy<K> {

    fun recordAccess(key: K)

    fun recordInsertion(key: K)

    fun recordRemoval(key: K)

    fun selectVictim(): K?
}