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

package com.davils.knot.failure

import com.davils.knot.failure.fixture.RecordingRuntime
import com.davils.kore.core.identity.generator.UuidGenerator
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

private const val BROKEN: String = "broken"

private val background: CoroutineScope = CoroutineScope(Dispatchers.Default)

class UncaughtFatalTest : FunSpec({
    test("hands the exception on even when the failure handler throws a virtual machine error") {
        val runtime = RecordingRuntime()
        val seen = mutableListOf<Throwable>()
        runtime.installUncaughtHandler { _, cause -> seen += cause }
        val handler = failures(background) { ids = UuidGenerator { throw OutOfMemoryError(BROKEN) } }
        handler.installUncaughtHandler(runtime)
        val cause = IllegalArgumentException(BROKEN)

        shouldThrow<OutOfMemoryError> { runtime.crash(cause) }

        seen shouldBe listOf(cause)
    }
})
