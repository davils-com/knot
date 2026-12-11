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

import com.davils.knot.process.internal.fixture.FakeFiles
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val DATA: String = "/etc/data.bat"
private const val TOOLS: String = "/opt/tools"
private const val TOOL: String = "/opt/tools/tool"
private const val WINDOWS_TOOLS: String = """C:\tools"""
private const val WINDOWS_TOOL: String = """C:\tools\tool.EXE"""

class ExecutableLookupTest : FunSpec({
    context("a bare name") {
        test("is found in the first absolute directory of the path that holds it as an executable file") {
            val files = FakeFiles(separator = '/', executables = setOf(TOOL, "relative/tool", "/late/tool"))
            val lookup = ExecutableLookup(isWindows = false, pathSeparator = ':', files = files)
            val path = listOf("", "relative", "/empty", TOOLS, "/late").joinToString(":")

            lookup.find("tool", mapOf("PATH" to path)) shouldBe TOOL
        }

        test("is not found without a path, in a relative directory or as something that is no file") {
            val files = FakeFiles(separator = '/', executables = setOf("relative/tool"))
            val lookup = ExecutableLookup(isWindows = false, pathSeparator = ':', files = files)

            lookup.find("tool", emptyMap()) shouldBe null
            lookup.find("tool", mapOf("PATH" to "relative")) shouldBe null
            lookup.find("folder", mapOf("PATH" to TOOLS)) shouldBe null
        }

        test("skips a file that may not be run") {
            val files = FakeFiles(separator = '/', executables = emptySet(), plainFiles = setOf(TOOL))
            val lookup = ExecutableLookup(isWindows = false, pathSeparator = ':', files = files)

            lookup.find("tool", mapOf("PATH" to TOOLS)) shouldBe null
        }

        test("reads the path by its exact name outside Windows") {
            val files = FakeFiles(separator = '/', executables = setOf(TOOL))
            val lookup = ExecutableLookup(isWindows = false, pathSeparator = ':', files = files)

            lookup.find("tool", mapOf("Path" to TOOLS)) shouldBe null
        }
    }

    context("on Windows") {
        val files = FakeFiles(
            separator = '\\',
            executables = setOf(
                """C:\tools\tool.BAT""",
                WINDOWS_TOOL,
                """C:\tools\script.CMD""",
                """C:\tools\app.COM""",
            ),
        )
        val windows = ExecutableLookup(isWindows = true, pathSeparator = ';', files = files)

        test("a bare name gets the extensions of PATHEXT but never those of a batch file") {
            windows.find("tool", mapOf("Path" to WINDOWS_TOOLS)) shouldBe WINDOWS_TOOL
            windows.find("script", mapOf("PATH" to WINDOWS_TOOLS, "PATHEXT" to ".CMD;.BAT")) shouldBe null
            windows.find("tool.EXE", mapOf("PATH" to WINDOWS_TOOLS)) shouldBe WINDOWS_TOOL
        }

        test("a bare name is not found without a path") {
            windows.find("tool", emptyMap()) shouldBe null
        }

        test("an empty extension is ignored") {
            windows.find("app", mapOf("PATH" to WINDOWS_TOOLS, "pathext" to ";.COM;")) shouldBe """C:\tools\app.COM"""
        }

        test("knows batch files by their extension in any case") {
            windows.isBatchFile("""C:\tools\run.bat""") shouldBe true
            windows.isBatchFile("""C:\tools\run.Cmd""") shouldBe true
            windows.isBatchFile("""C:\tools\run.exe""") shouldBe false
        }
    }

    context("an absolute path") {
        val files = FakeFiles(separator = '/', executables = setOf(TOOL), plainFiles = setOf(DATA))
        val posix = ExecutableLookup(isWindows = false, pathSeparator = ':', files = files)

        test("is found when it names a file") {
            posix.find(TOOL, emptyMap()) shouldBe TOOL
            posix.find("$TOOL-missing", emptyMap()) shouldBe null
            posix.find(DATA, emptyMap()) shouldBe DATA
        }

        test("is runnable only when the file may be run") {
            posix.isRunnable(TOOL) shouldBe true
            posix.isRunnable(DATA) shouldBe false
        }

        test("is never a batch file outside Windows") {
            posix.isBatchFile(DATA) shouldBe false
        }
    }
})
