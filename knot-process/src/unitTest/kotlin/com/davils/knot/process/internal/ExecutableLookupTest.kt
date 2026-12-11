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
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Path

private val RUN_BAT: Path = Path.of("run.bat")
private val isPosix: Boolean = File.separatorChar == '/'

class ExecutableLookupTest : FunSpec({
    val posix = ExecutableLookup(isWindows = false, pathSeparator = ':')
    val windows = ExecutableLookup(isWindows = true, pathSeparator = ';')

    context("a bare name") {
        test("is found in the first absolute directory of the path that holds it as an executable file") {
            val empty = tempdir()
            val holding = tempdir()
            val tool = executable(holding, "tool")
            val path = listOf("", "relative", empty.absolutePath, holding.absolutePath).joinToString(":")

            posix.find("tool", mapOf("PATH" to path)) shouldBe tool
        }

        test("is not found without a path, in a relative directory or as a directory") {
            val directory = tempdir()
            File(directory, "folder").mkdir()

            posix.find("tool", emptyMap()) shouldBe null
            posix.find("tool", mapOf("PATH" to "relative")) shouldBe null
            posix.find("folder", mapOf("PATH" to directory.absolutePath)) shouldBe null
            posix.find("a\u0000b", mapOf("PATH" to directory.absolutePath)) shouldBe null
        }

        test("skips a file that may not be run").config(enabled = isPosix) {
            val directory = tempdir()
            File(directory, "tool").writeText("data")

            posix.find("tool", mapOf("PATH" to directory.absolutePath)) shouldBe null
        }
    }

    context("on Windows") {
        test("a bare name gets the extensions of PATHEXT but never those of a batch file") {
            val directory = tempdir()
            executable(directory, "tool.BAT")
            val program = executable(directory, "tool.EXE")
            executable(directory, "script.CMD")

            windows.find("tool", mapOf("Path" to directory.absolutePath)) shouldBe program
            windows.find("script", mapOf("PATH" to directory.absolutePath, "PATHEXT" to ".CMD;.BAT")) shouldBe null
            windows.find("tool.exe", mapOf("PATH" to directory.absolutePath)) shouldBe
                program.takeIf { File(directory, "tool.exe").exists() }
        }

        test("a bare name is not found without a path") {
            windows.find("tool", emptyMap()) shouldBe null
        }

        test("knows batch files") {
            windows.isBatchFile(RUN_BAT) shouldBe true
            windows.isBatchFile(Path.of("run.cmd")) shouldBe true
            windows.isBatchFile(Path.of("run.exe")) shouldBe false
            posix.isBatchFile(RUN_BAT) shouldBe false
        }

        test("an empty extension is ignored") {
            val directory = tempdir()
            val program = executable(directory, "tool.COM")

            windows.find("tool", mapOf("PATH" to directory.absolutePath, "PATHEXT" to ";.COM;")) shouldBe program
        }
    }

    context("an absolute path") {
        test("is found when it names a file") {
            val tool = executable(tempdir(), "tool")

            posix.find(tool.toString(), emptyMap()) shouldBe tool
            posix.find(tool.toString() + "-missing", emptyMap()) shouldBe null
            posix.find(tempdir().absolutePath, emptyMap()) shouldBe null
            posix.find("/a\u0000b", emptyMap()) shouldBe null
        }

        test("the lookup of the running system knows its own conventions") {
            ExecutableLookup.current().isBatchFile(RUN_BAT) shouldBe !isPosix
        }
    }
})

private fun executable(directory: File, name: String): Path {
    val file = File(directory, name)
    file.writeText("binary")
    file.setExecutable(true)
    return file.toPath()
}
