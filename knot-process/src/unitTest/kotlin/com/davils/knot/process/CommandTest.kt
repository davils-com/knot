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

package com.davils.knot.process

import com.davils.knot.environment.Environment
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import com.davils.kore.testing.HostileFragments
import com.davils.kore.testing.isSafeToShow
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

private const val SECRET: String = "hunter2"
private const val USR_GIT: String = "/usr/bin/git"
private const val LIMIT: Int = 1_024

class CommandTest : FunSpec({
    context("declaration") {
        test("keeps what it declares") {
            val input = "in".encodeToByteString()
            val command = command(USR_GIT) {
                argument("log")
                arguments("--max-count", "5")
                arguments(listOf("--", "src"))
                workingDirectory = "/srv"
                environment = Environment.SYSTEM
                this.input = input
                timeout = 3.seconds
                outputLimit = LIMIT
            }

            command.executable shouldBe USR_GIT
            command.program shouldBe "git"
            command.arguments shouldBe listOf("log", "--max-count", "5", "--", "src")
            command.workingDirectory shouldBe "/srv"
            command.environment shouldBe Environment.SYSTEM
            command.input shouldBe input
            command.timeout shouldBe 3.seconds
            command.outputLimit shouldBe LIMIT
        }

        test("has defaults") {
            val command = command("git")

            command.arguments shouldBe emptyList()
            command.workingDirectory shouldBe null
            command.environment shouldBe Environment.EMPTY
            command.input shouldBe null
            command.timeout shouldBe CommandBuilder.DEFAULT_TIMEOUT
            command.outputLimit shouldBe CommandBuilder.DEFAULT_OUTPUT_LIMIT
        }

        test("cannot change once evaluated") {
            val builder = CommandBuilder("git")
            builder.build()

            shouldThrow<IllegalStateException> { builder.argument("late") }
            shouldThrow<IllegalStateException> { builder.workingDirectory = "/" }
            shouldThrow<IllegalStateException> { builder.environment = Environment.EMPTY }
            shouldThrow<IllegalStateException> { builder.input = null }
            shouldThrow<IllegalStateException> { builder.timeout = 1.seconds }
            shouldThrow<IllegalStateException> { builder.outputLimit = 1 }
        }
    }

    context("executable") {
        test("is a bare name or an absolute path") {
            listOf("git", "git.exe", USR_GIT, """C:\Git\git.exe""", "c:/git/git.exe", """\\server\share\git""")
                .forEach { executable -> command(executable).executable shouldBe executable }
        }

        test("refuses a relative path, an empty name, NUL and an overlong path") {
            val refused = listOf(
                "bin/git",
                "./git",
                "..\\git",
                "C:git",
                "C:",
                "",
                "g\u0000it",
                "/" + "x".repeat(ProcessLimits.MAX_PATH_LENGTH),
            )

            refused.forEach { executable ->
                codesOf { command(executable) } shouldContain ProcessViolationCodes.INVALID_EXECUTABLE
            }
        }

        test("accepts a path at the limit") {
            val path = "/" + "x".repeat(ProcessLimits.MAX_PATH_LENGTH - 1)

            command(path).program.length shouldBe ProcessLimits.MAX_PATH_LENGTH - 1
        }
    }

    context("arguments") {
        test("refuses NUL and an overlong argument") {
            codesOf { command("git") { argument("a\u0000b") } } shouldContain ProcessViolationCodes.INVALID_ARGUMENT
            val long = "x".repeat(ProcessLimits.MAX_ARGUMENT_LENGTH + 1)
            codesOf { command("git") { argument(long) } } shouldContain ProcessViolationCodes.INVALID_ARGUMENT
        }

        test("accepts an argument at the limit") {
            val long = "x".repeat(ProcessLimits.MAX_ARGUMENT_LENGTH)

            command("git") { argument(long) }.arguments.single().length shouldBe ProcessLimits.MAX_ARGUMENT_LENGTH
        }

        test("refuses more arguments than the limit and keeps none beyond it") {
            val full = CommandBuilder("git")
            repeat(ProcessLimits.MAX_ARGUMENTS) { full.argument("a") }
            val beyond = CommandBuilder("git")
            repeat(ProcessLimits.MAX_ARGUMENTS) { beyond.argument("a") }

            beyond.argument("b")
            beyond.argument("c")

            full.build().arguments.size shouldBe ProcessLimits.MAX_ARGUMENTS
            beyond.arguments.size shouldBe ProcessLimits.MAX_ARGUMENTS
            beyond.validate().violations.map { violation -> violation.code } shouldBe
                listOf(ProcessViolationCodes.TOO_MANY_ARGUMENTS)
        }

        test("refuses arguments that are too long together") {
            val chunk = "x".repeat(ProcessLimits.MAX_ARGUMENT_LENGTH)
            val count = ProcessLimits.MAX_COMMAND_LENGTH / ProcessLimits.MAX_ARGUMENT_LENGTH

            command("git") { repeat(count) { argument(chunk) } }.arguments.size shouldBe count
            codesOf { command("git") { repeat(count + 1) { argument(chunk) } } } shouldContain
                ProcessViolationCodes.COMMAND_TOO_LONG
        }
    }

    context("bounds") {
        test("refuse an invalid working directory") {
            listOf("", "/a\u0000b", "/" + "x".repeat(ProcessLimits.MAX_PATH_LENGTH)).forEach { directory ->
                codesOf { command("git") { workingDirectory = directory } } shouldContain
                    ProcessViolationCodes.INVALID_WORKING_DIRECTORY
            }
        }

        test("refuse a timeout that is not positive or too long") {
            listOf(Duration.ZERO, (-1).seconds, ProcessLimits.MAX_TIMEOUT + 1.nanoseconds, Duration.INFINITE)
                .forEach { span ->
                    codesOf { command("git") { timeout = span } } shouldContain ProcessViolationCodes.INVALID_TIMEOUT
                }
            command("git") { timeout = ProcessLimits.MAX_TIMEOUT }.timeout shouldBe ProcessLimits.MAX_TIMEOUT
        }

        test("refuse an output limit outside its range") {
            listOf(0, -1, ProcessLimits.MAX_OUTPUT_LIMIT + 1).forEach { limit ->
                codesOf { command("git") { outputLimit = limit } } shouldContain
                    ProcessViolationCodes.INVALID_OUTPUT_LIMIT
            }
            command("git") { outputLimit = ProcessLimits.MAX_OUTPUT_LIMIT }.outputLimit shouldBe
                ProcessLimits.MAX_OUTPUT_LIMIT
        }
    }

    context("values") {
        test("are equal when they declare the same") {
            val first = command("git") { argument("status") }
            val second = command("git") { argument("status") }

            first shouldBe second
            first.hashCode() shouldBe second.hashCode()
            first shouldNotBe command("git") { argument("log") }
            first shouldNotBe "git"
        }

        test("show the program but never the arguments") {
            val command = command("git") { arguments("-c", "http.extraHeader=$SECRET") }

            command.toString() shouldBe "Command(program=\"git\", arguments=2, timeout=1m)"
            command.toString() shouldNotContain SECRET
        }

        test("escape a hostile program") {
            val separators = setOf('\u0000', '/', '\\')
            val fragments = HostileFragments.all.filter { fragment -> fragment.none { it in separators } }

            fragments.forEach { fragment -> isSafeToShow(command("/bin/$fragment").toString()) shouldBe true }
        }
    }
})

private fun codesOf(block: () -> Unit): List<ViolationCode> {
    val failure = shouldThrow<ValidationException>(block)
    return failure.report.violations.map { violation -> violation.code }
}
