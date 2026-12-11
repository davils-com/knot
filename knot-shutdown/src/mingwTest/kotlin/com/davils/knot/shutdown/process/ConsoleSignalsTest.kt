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

package com.davils.knot.shutdown.process

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import platform.posix.SIGINT
import platform.posix.SIGTERM
import platform.windows.CTRL_BREAK_EVENT
import platform.windows.CTRL_CLOSE_EVENT
import platform.windows.CTRL_C_EVENT
import platform.windows.CTRL_SHUTDOWN_EVENT
import platform.windows.FALSE
import platform.windows.TRUE

class ConsoleSignalsTest : FunSpec({
    test("relays an interruption as SIGINT and the end of the console or the system as SIGTERM") {
        val received = mutableListOf<Int>()
        val listening = processSignals().listen { signal -> received += signal }
        try {
            consoleControlled(CTRL_C_EVENT.toUInt()) shouldBe TRUE
            consoleControlled(CTRL_BREAK_EVENT.toUInt()) shouldBe TRUE
            consoleControlled(CTRL_CLOSE_EVENT.toUInt()) shouldBe TRUE
            consoleControlled(CTRL_SHUTDOWN_EVENT.toUInt()) shouldBe TRUE
        } finally {
            listening.close()
        }

        received shouldBe listOf(SIGINT, SIGINT, SIGTERM, SIGTERM)
    }

    test("leaves an event to the next handler while nobody listens") {
        consoleControlled(CTRL_C_EVENT.toUInt()) shouldBe FALSE
    }
})
