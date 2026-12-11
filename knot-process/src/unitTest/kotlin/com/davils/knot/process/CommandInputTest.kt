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

package com.davils.knot.process

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

class CommandInputTest : FunSpec({
    test("accepts input at the limit and refuses input beyond it") {
        val limit = ByteString(ByteArray(ProcessLimits.MAX_INPUT_BYTES))
        val beyond = ByteString(ByteArray(ProcessLimits.MAX_INPUT_BYTES + 1))

        val accepted = command("git") { input = limit }
        accepted.input?.size shouldBe ProcessLimits.MAX_INPUT_BYTES
        val failure = shouldThrow<ValidationException> { command("git") { input = beyond } }
        val violation = failure.report.violations.single()
        violation.code shouldBe ProcessViolationCodes.INPUT_TOO_LARGE
    }
})
