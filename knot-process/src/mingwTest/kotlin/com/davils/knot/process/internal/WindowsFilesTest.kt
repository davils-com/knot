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

class WindowsFilesTest : FunSpec({
    test("knows absolute paths by their drive or their server") {
        WindowsFiles.isAbsolute("""C:\Windows""") shouldBe true
        WindowsFiles.isAbsolute("c:/Windows") shouldBe true
        WindowsFiles.isAbsolute("""\\server\share""") shouldBe true
        WindowsFiles.isAbsolute("C:Windows") shouldBe false
        WindowsFiles.isAbsolute("Windows") shouldBe false
    }

    test("joins and splits paths with either separator") {
        WindowsFiles.child("""C:\tools\""", "tool.exe") shouldBe """C:\tools\tool.exe"""
        WindowsFiles.nameOf("""C:\tools/sub\tool.exe""") shouldBe "tool.exe"
        WindowsFiles.nameOf("C:/tools/run.bat") shouldBe "run.bat"
    }

    test("knows a file from a directory and from nothing") {
        WindowsFiles.isFile("""C:\Windows\System32\cmd.exe""") shouldBe true
        WindowsFiles.isExecutable("""C:\Windows\System32\cmd.exe""") shouldBe true
        WindowsFiles.isFile("""C:\Windows""") shouldBe false
        WindowsFiles.isFile("""C:\knot-process-missing""") shouldBe false
    }
})
