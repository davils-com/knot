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

import com.davils.knot.process.StartFailure
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class PosixSpawnerTest : FunSpec({
    val calls = AbsentCalls()
    val files = PosixFiles(calls)
    val spawner = PosixSpawner(calls, ExecutableLookup(isWindows = false, pathSeparator = ':', files = files))

    test("fails closed when the C library offers no posix_spawn") {
        val spawn = spawner.spawn(requestOf(ABSENT_TOOL))

        spawn.shouldBeInstanceOf<Spawn.Failed>().reason shouldBe StartFailure.Failed
        calls.isBrokenPipeIgnored shouldBe true
    }

    test("does not find a file that does not exist") {
        spawner.spawn(requestOf("/opt/missing")).shouldBeInstanceOf<Spawn.Failed>().reason shouldBe
            StartFailure.NotFound
    }

    test("refuses a file that may not be run") {
        spawner.spawn(requestOf(ABSENT_DATA)).shouldBeInstanceOf<Spawn.Failed>().reason shouldBe
            StartFailure.NotExecutable
    }

    test("refuses a working directory when the C library cannot change into one") {
        val request = SpawnRequest(
            executable = ABSENT_TOOL,
            arguments = emptyList(),
            workingDirectory = "/",
            variables = emptyMap(),
        )

        spawner.spawn(request).shouldBeInstanceOf<Spawn.Failed>().reason shouldBe StartFailure.Refused
    }

    test("joins and splits paths with slashes") {
        files.child(directory = "/opt/", name = "tool") shouldBe ABSENT_TOOL
        files.nameOf(ABSENT_TOOL) shouldBe "tool"
        files.isAbsolute(ABSENT_TOOL) shouldBe true
        files.isAbsolute("opt") shouldBe false
    }
})

private fun requestOf(executable: String): SpawnRequest =
    SpawnRequest(executable = executable, arguments = emptyList(), workingDirectory = null, variables = emptyMap())
