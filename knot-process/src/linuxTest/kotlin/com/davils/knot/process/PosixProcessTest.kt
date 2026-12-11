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

@file:OptIn(ExperimentalForeignApi::class)

package com.davils.knot.process

import com.davils.knot.process.internal.LinuxCalls
import com.davils.knot.process.internal.SpawnFunctions
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.io.bytestring.decodeToString
import platform.posix.fclose
import platform.posix.fgets
import platform.posix.fopen
import platform.posix.getpid
import platform.posix.kill
import platform.posix.remove
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val TERMINATED_BY_SIGTERM: Int = 143
private const val TREE: String = "/bin/sleep 600 & echo \$!; wait"

class PosixProcessTest : FunSpec({
    val scope = shellScope()
    val launcher = shellLauncher(scope)

    afterSpec { scope.cancel() }

    test("terminate ends the process and its descendants") {
        val process = launcher.start(script(posix = TREE, windows = TREE) { timeout = 2.minutes })
        val grandchild = pidIn(process.output)

        process.terminate()

        process.await().shouldBeInstanceOf<ProcessResult.Exited>().isSuccess shouldBe false
        hasEnded(grandchild) shouldBe true
    }

    test("cancelling run ends the process and its descendants") {
        val file = "/tmp/knot-process-${getpid()}-tree"
        val tree = "/bin/sleep 600 & echo \$! > $file; wait"
        val running = async { launcher.run(script(posix = tree, windows = tree) { timeout = 2.minutes }) }
        val grandchild = pidInFile(file)

        running.cancelAndJoin()

        hasEnded(grandchild) shouldBe true
        val _ = remove(file)
    }

    test("reports a process that a signal ended with 128 and the number of the signal") {
        val result = launcher.run(script(posix = "kill -TERM \$\$", windows = ""))

        result.shouldBeInstanceOf<ProcessResult.Exited>().exitCode shouldBe TERMINATED_BY_SIGTERM
    }

    test("refuses a file that may not be run and does not find a directory") {
        launcher.run(command("/etc/passwd")) shouldBe ProcessResult.NotStarted(StartFailure.NotExecutable)
        launcher.run(command("/tmp")) shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
    }

    test("the C library offers every function the spawner needs") {
        val functions = SpawnFunctions.resolve(LinuxCalls).shouldNotBeNull()

        functions.addDirectory.shouldNotBeNull()
    }
})

private suspend fun pidIn(output: Flow<ProcessOutput>): Int = withTimeout(30.seconds) {
    val first = output.first { chunk -> chunk.stream == ProcessStream.Output }
    val text = first.bytes.decodeToString()
    text
        .trim()
        .toInt()
}

private suspend fun pidInFile(path: String): Int = withTimeout(30.seconds) {
    var pid = textOf(path).toIntOrNull()
    while (pid == null) {
        delay(50.milliseconds)
        pid = textOf(path).toIntOrNull()
    }
    pid
}

private fun textOf(path: String): String {
    val file = fopen(path, "r") ?: return ""
    val buffer = ByteArray(32)
    val line = buffer.usePinned { pinned -> fgets(pinned.addressOf(0), buffer.size, file)?.toKString() }
    val _ = fclose(file)
    val complete = line?.takeIf { text -> text.endsWith('\n') }
    return complete?.trim().orEmpty()
}

private suspend fun hasEnded(pid: Int): Boolean = withTimeout(30.seconds) {
    while (kill(pid, 0) == 0) delay(50.milliseconds)
    true
}
