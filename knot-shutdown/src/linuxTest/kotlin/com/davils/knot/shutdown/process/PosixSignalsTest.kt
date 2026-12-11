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

@file:OptIn(ExperimentalForeignApi::class)

package com.davils.knot.shutdown.process

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import platform.posix.SIGHUP
import platform.posix.SIGINT
import platform.posix.SIGTERM
import platform.posix.SIG_IGN
import platform.posix.raise
import platform.posix.signal
import kotlin.time.Duration.Companion.seconds

class PosixSignalsTest : FunSpec({
    test("relays every termination signal to the listener on a thread of its own") {
        listOf(SIGTERM, SIGINT, SIGHUP).forEach { number ->
            val received = CompletableDeferred<Int>()
            val listening = processSignals().listen { signal -> received.complete(signal) }
            try {
                raise(number)

                withTimeout(10.seconds) { received.await() } shouldBe number
            } finally {
                listening.close()
            }
        }
    }

    test("leaves an ignored signal ignored and gives every other handler back") {
        val previous = signal(SIGHUP, SIG_IGN)
        try {
            val listening = processSignals().listen { error("SIGHUP was ignored") }
            listening.close()

            signal(SIGHUP, SIG_IGN) shouldBe SIG_IGN
        } finally {
            signal(SIGHUP, previous)
        }
    }
})
