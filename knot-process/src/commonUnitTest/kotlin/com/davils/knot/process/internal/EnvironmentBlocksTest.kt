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

package com.davils.knot.process.internal

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class EnvironmentBlocksTest : FunSpec({
    test("sorts the variables by name without regard to case and ends every entry and the block with NUL") {
        val block = environmentBlockOf(mapOf("path" to "C:\\bin", "ALPHA" to "1", "Beta" to "2"))

        block shouldBe "ALPHA=1\u0000Beta=2\u0000path=C:\\bin\u0000\u0000"
    }

    test("an empty environment is one NUL that the terminator of the string completes") {
        environmentBlockOf(emptyMap()) shouldBe "\u0000"
    }
})
