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

package com.davils.knot.failure.internal.log

import com.davils.knot.failure.fixture.BROKEN
import com.davils.knot.failure.fixture.RecordingLogger
import com.davils.knot.failure.log.HandlerLogging
import com.davils.knot.shutdown.log.FailureLogging
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class FailureLogTest : FunSpec({
    context("a write of the crash reports that fails") {
        test("is written at Error to the child logger with its type, and with the failure only when it is full") {
            listOf(FailureLogging.Type, FailureLogging.Full).forEach { failures ->
                val logger = RecordingLogger()
                val settings = HandlerLogging(logger = logger, failures = failures, areMessagesLogged = false)
                val log = FailureLog(LogWriter(settings))
                val cause = IllegalStateException(BROKEN)

                log.writingFailed(cause)

                val record = logger.single("Writing the crash reports of a failure failed")
                record.level shouldBe LogLevel.Error
                record.logger shouldBe "app.failure"
                record.text("error.type") shouldBe "IllegalStateException"
                record.cause shouldBe cause.takeIf { failures == FailureLogging.Full }
                record.fields.keys shouldBe setOf("error.type")
            }
        }
    }
})
