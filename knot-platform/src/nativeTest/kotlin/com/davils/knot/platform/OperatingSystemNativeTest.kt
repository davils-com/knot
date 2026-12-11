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

@file:OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)

package com.davils.knot.platform

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.getpid
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.OsFamily

private val expectedSystems: Map<OsFamily, OperatingSystem> = mapOf(
    OsFamily.LINUX to OperatingSystem.Linux,
    OsFamily.MACOSX to OperatingSystem.MacOs,
    OsFamily.WINDOWS to OperatingSystem.Windows,
)

class OperatingSystemNativeTest : FunSpec({
    context("current system on Kotlin/Native") {
        test("is the system the binary was built for and never wasm") {
            OperatingSystem.current shouldBe expectedSystems[kotlin.native.Platform.osFamily]
            OperatingSystem.current?.isWasm shouldBe false
        }
    }

    context("current host on Kotlin/Native") {
        test("is native, from the platform the binary was built for, without a runtime version") {
            val host = Host.current

            host.runtime shouldBe HostRuntime.Native
            host.runtimeVersion shouldBe null
            host.systemSource shouldBe DetectionSource.NativePlatform
            host.architectureSource shouldBe DetectionSource.NativePlatform
            host.runtime.hasProcess shouldBe true
            host.runtime.isWasm shouldBe false
        }

        test("has the id of this process") {
            Host.current.processId shouldBe getpid().toLong()
        }
    }
})
