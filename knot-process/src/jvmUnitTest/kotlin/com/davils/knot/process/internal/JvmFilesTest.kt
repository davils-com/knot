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

private const val NUL: String = "\u0000"
private const val TOOL: String = "tool"

private val isPosix: Boolean = File.separatorChar == '/'

class JvmFilesTest : FunSpec({
    test("knows a file, a directory and a path that names nothing") {
        val directory = tempdir()
        val file = File(directory, TOOL)
        file.writeText("binary")

        JvmFiles.isFile(file.absolutePath) shouldBe true
        JvmFiles.isFile(directory.absolutePath) shouldBe false
        JvmFiles.isFile(File(directory, "missing").absolutePath) shouldBe false
        JvmFiles.isFile("/a${NUL}b") shouldBe false
    }

    test("knows whether a file may be run").config(enabled = isPosix) {
        val directory = tempdir()
        val runnable = File(directory, TOOL)
        runnable.writeText("binary")
        runnable.setExecutable(true)
        val data = File(directory, "data")
        data.writeText("data")

        JvmFiles.isExecutable(runnable.absolutePath) shouldBe true
        JvmFiles.isExecutable(data.absolutePath) shouldBe false
        JvmFiles.isExecutable("/a${NUL}b") shouldBe false
    }

    test("joins and splits paths by the rules of the running system") {
        val directory = tempdir()
        val child = JvmFiles.child(directory = directory.absolutePath, name = TOOL)

        child shouldBe File(directory, TOOL).path
        JvmFiles.nameOf(child.orEmpty()) shouldBe TOOL
        JvmFiles.nameOf(NUL) shouldBe NUL
        JvmFiles.child(directory = directory.absolutePath, name = "a${NUL}b") shouldBe null
        JvmFiles.isAbsolute(directory.absolutePath) shouldBe true
        JvmFiles.isAbsolute("relative") shouldBe false
        JvmFiles.isAbsolute(NUL) shouldBe false
    }

    test("the lookup of the running system knows its own conventions") {
        jvmLookup().isBatchFile("run.bat") shouldBe !isPosix
    }
})
