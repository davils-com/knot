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

import com.davils.knot.failure.render.CrashReportRenderer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.time.Clock

private const val BROKEN: String = "broken"

private val background: CoroutineScope = CoroutineScope(Dispatchers.Default)

class CauseCycleTest : FunSpec({
    context("the text report on the JVM") {
        test("survives a cycle of causes") {
            val first = IllegalStateException(BROKEN)
            val second = IllegalArgumentException(BROKEN, first)
            first.initCause(second)
            val failure = UnexpectedFailure(
                id = FailureId(BROKEN),
                cause = first,
                origin = FailureOrigin.Thread(BROKEN),
                severity = FailureSeverity.Fatal,
                fingerprint = FailureFingerprint.of(first),
                at = Clock.System.now(),
                thread = null,
                suppressed = 0,
            )

            val text = CrashReportRenderer.text().render(failure)

            text.lines().count { line -> line.startsWith("caused by") } shouldBe 1
            val classifying = failures(background) { classify { fatal<UnsupportedOperationException>() } }
            val classification = classifying.configuration.classification
            classification.isFatal(first) shouldBe false
        }
    }
})
