/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.knot.process.internal

import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch

internal class Lease<T>(private val value: T, private val closing: (T) -> Unit) {
    private val users: AtomicInt = AtomicInt(0)
    private val isRetired: AtomicBoolean = AtomicBoolean(false)
    private val isClosed: AtomicBoolean = AtomicBoolean(false)

    fun <R> using(absent: R, block: (T) -> R): R {
        val _ = users.incrementAndFetch()
        try {
            if (isRetired.load()) return absent
            return block(value)
        } finally {
            val remaining = users.decrementAndFetch()
            if (remaining == 0 && isRetired.load()) closeOnce()
        }
    }

    fun retire() {
        isRetired.store(true)
        if (users.load() == 0) closeOnce()
    }

    private fun closeOnce() {
        if (isClosed.compareAndSet(expectedValue = false, newValue = true)) closing(value)
    }
}
