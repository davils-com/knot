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

import com.davils.knot.process.fixture.Probes
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf

class JvmProcessTest : FunSpec({
    test("a forcible end kills the process, and closing and ending it again is harmless") {
        val command = Probes.probe("sleep", "600000")
        val spawner = JvmSpawner(ExecutableLookup.current())
        val request = SpawnRequest(
            executable = command.executable,
            arguments = command.arguments,
            workingDirectory = null,
            variables = emptyMap(),
        )
        val process = spawner.spawn(request).shouldBeInstanceOf<Spawn.Spawned>().process

        process.destroy(isForcible = true)
        val exitCode = process.awaitExit()
        process.close()
        process.destroy(isForcible = false)

        exitCode shouldNotBe 0
    }
})
