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
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File

class JvmSpawnerTest : FunSpec({
    test("refuses a batch file on Windows before it starts anything") {
        val file = File(tempdir(), "run.bat")
        file.writeText("@echo off")
        file.setExecutable(true)
        val spawner = JvmSpawner(ExecutableLookup(isWindows = true, pathSeparator = ';', files = JvmFiles))

        val spawn = spawner.spawn(requestOf(file.absolutePath))

        spawn.shouldBeInstanceOf<Spawn.Failed>().reason shouldBe StartFailure.Refused
    }

    test("does not find a file that does not exist") {
        val spawner = JvmSpawner(jvmLookup())
        val missing = File(tempdir(), "missing").absolutePath

        val spawn = spawner.spawn(requestOf(missing))

        spawn.shouldBeInstanceOf<Spawn.Failed>().reason shouldBe StartFailure.NotFound
    }
})

private fun requestOf(executable: String): SpawnRequest = SpawnRequest(
    executable = executable,
    arguments = emptyList(),
    workingDirectory = null,
    variables = emptyMap(),
)
