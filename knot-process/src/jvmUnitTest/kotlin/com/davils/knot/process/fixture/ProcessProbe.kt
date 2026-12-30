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

package com.davils.knot.process.fixture

import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

private const val FLOOD_CHUNK: Int = 65_536
private const val LONG_SLEEP: Long = 600_000L
private const val FAILED: String = "failed"
private const val NONE: String = "none"

private val modes: Map<String, (List<String>) -> Unit> = mapOf(
    "echo" to { _ -> echo() },
    "answer" to { _ -> answer() },
    "exit" to { arguments -> exit(arguments.first().toInt()) },
    "variable" to { arguments -> print(System.getenv(arguments.first()) ?: NONE) },
    "flood" to { _ -> flood() },
    "sleep" to { arguments -> Thread.sleep(arguments.first().toLong()) },
    "tree" to { arguments -> tree(Path.of(arguments.first())) },
)

fun main(arguments: Array<String>) {
    val mode = modes.getValue(arguments.first())
    mode(arguments.drop(1))
}

private fun echo() {
    System.`in`.copyTo(System.out)
    System.out.flush()
}

private fun answer() {
    val lines = generateSequence(::readlnOrNull)
    lines.forEach { line ->
        System.out.write("answer $line\n".encodeToByteArray())
        System.out.flush()
    }
}

private fun exit(code: Int) {
    System.err.print(FAILED)
    System.err.flush()
    exitProcess(code)
}

private fun flood() {
    val chunk = ByteArray(FLOOD_CHUNK) { 'x'.code.toByte() }
    repeat(Int.MAX_VALUE) { System.out.write(chunk) }
}

private fun tree(pidFile: Path) {
    val info = ProcessHandle.current().info()
    val java = info.command().orElseThrow()
    val classPath = System.getProperty("java.class.path")
    val child = ProcessBuilder(java, "-cp", classPath, PROBE_CLASS, "sleep", LONG_SLEEP.toString()).start()
    Files.writeString(pidFile, child.pid().toString())
    Thread.sleep(LONG_SLEEP)
}
