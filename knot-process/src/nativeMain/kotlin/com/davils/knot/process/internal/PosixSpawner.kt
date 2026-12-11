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

@file:OptIn(ExperimentalForeignApi::class, DavilsInternal::class)

package com.davils.knot.process.internal

import com.davils.knot.process.StartFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import kotlinx.cinterop.value
import platform.posix.close

private const val OPAQUE_WORDS: Int = 64
private const val STANDARD_INPUT: Int = 0
private const val STANDARD_OUTPUT: Int = 1
private const val STANDARD_ERROR: Int = 2
private const val FIRST_INHERITED: Int = 3
private const val SET_GROUP: Int = 0x02
private const val SET_SIGNAL_DEFAULTS: Int = 0x04
private const val SET_SIGNAL_MASK: Int = 0x08
private const val OWN_GROUP: Int = 0
private const val SUCCESS: Int = 0
private const val NOT_PREPARED: Int = -1
private const val STREAMS: Int = 3

internal class PosixSpawner(private val calls: PosixCalls, private val lookup: ExecutableLookup) : Spawner {
    private val lock: Guard = guard()
    private val functions: SpawnFunctions? by lazy {
        calls.ignoreBrokenPipes()
        SpawnFunctions.resolve(calls)
    }

    override fun spawn(request: SpawnRequest): Spawn {
        val executable = lookup.find(request.executable, request.variables)
        val resolved = functions
        val failure = refusalOf(executable, request)
            ?: StartFailure.NotFound.takeIf { executable == null }
            ?: StartFailure.Failed.takeIf { resolved == null }
        if (failure != null || executable == null || resolved == null) {
            return Spawn.Failed(
                failure ?: StartFailure.Failed,
            )
        }
        return lock.locked { spawnWith(resolved, executable, request) }
    }

    private fun refusalOf(executable: String?, request: SpawnRequest): StartFailure? {
        val found = executable ?: return null
        val hasNoDirectory = request.workingDirectory != null && functions?.addDirectory == null
        val refusal = StartFailure.Refused.takeIf { hasNoDirectory }
        return refusal ?: StartFailure.NotExecutable.takeIf { !lookup.isRunnable(found) }
    }

    private fun spawnWith(functions: SpawnFunctions, executable: String, request: SpawnRequest): Spawn {
        val pipes = openPipes() ?: return Spawn.Failed(StartFailure.Failed)
        val streams = StandardStreams(pipes)
        val launched = memScoped { launch(functions, executable, request, streams) }
        streams.childEnds.forEach(::close)
        if (launched < 0) streams.parentEnds.forEach(::close)
        return Spawn.Failed(StartFailure.Failed).takeIf { launched < 0 } ?: spawned(launched, streams)
    }

    private fun spawned(pid: Int, streams: StandardStreams): Spawn {
        val process = PosixProcess(
            pid = pid,
            input = streams.input.second,
            output = streams.output.first,
            error = streams.error.first,
            calls = calls,
        )
        return Spawn.Spawned(process)
    }

    private fun openPipes(): List<Pair<Int, Int>>? {
        val opened = List(size = STREAMS) { calls.openPipe() }
        val complete = opened.filterNotNull()
        if (complete.size == opened.size) return complete
        complete.forEach { [reading, writing] ->
            close(reading)
            close(writing)
        }
        return null
    }

    private fun MemScope.launch(
        functions: SpawnFunctions,
        executable: String,
        request: SpawnRequest,
        streams: StandardStreams,
    ): Int {
        val actions = allocArray<LongVar>(OPAQUE_WORDS)
        val attributes = allocArray<LongVar>(OPAQUE_WORDS)
        val initialized = functions.initActions(actions) == SUCCESS && functions.initAttributes(attributes) == SUCCESS
        if (!initialized) return NOT_PREPARED
        try {
            val prepared = prepareActions(functions, actions, request, streams) &&
                prepareAttributes(functions, attributes)
            return NOT_PREPARED.takeUnless { prepared } ?: spawnProcess(
                functions = functions,
                executable = executable,
                request = request,
                actions = actions,
                attributes = attributes,
            )
        } finally {
            val _ = functions.destroyAttributes(attributes)
            val _ = functions.destroyActions(actions)
        }
    }

    private fun MemScope.prepareActions(
        functions: SpawnFunctions,
        actions: COpaquePointer,
        request: SpawnRequest,
        streams: StandardStreams,
    ): Boolean {
        val duplicated = listOf(
            functions.addDuplicate(actions, streams.input.first, STANDARD_INPUT),
            functions.addDuplicate(actions, streams.output.second, STANDARD_OUTPUT),
            functions.addDuplicate(actions, streams.error.second, STANDARD_ERROR),
        )
        val closing = functions.addCloseFrom?.invoke(actions, FIRST_INHERITED) ?: SUCCESS
        val directory = request.workingDirectory?.let { path ->
            functions.addDirectory?.invoke(actions, path.cstr.ptr)
        } ?: SUCCESS
        return (duplicated + closing + directory).all { code -> code == SUCCESS }
    }

    private fun MemScope.prepareAttributes(functions: SpawnFunctions, attributes: COpaquePointer): Boolean {
        val blocked = allocArray<LongVar>(calls.signalSetWords)
        val defaults = allocArray<LongVar>(calls.signalSetWords)
        calls.prepareSignals(blocked = blocked, defaults = defaults)
        val flags = SET_GROUP or SET_SIGNAL_DEFAULTS or SET_SIGNAL_MASK or calls.spawnFlags
        val codes = listOf(
            functions.setFlags(attributes, flags.toShort()),
            functions.setGroup(attributes, OWN_GROUP),
            functions.setMask(attributes, blocked),
            functions.setDefaults(attributes, defaults),
        )
        return codes.all { code -> code == SUCCESS }
    }

    private fun MemScope.spawnProcess(
        functions: SpawnFunctions,
        executable: String,
        request: SpawnRequest,
        actions: COpaquePointer,
        attributes: COpaquePointer,
    ): Int {
        val pid = alloc<IntVar>()
        val arguments = stringsOf(listOf(executable) + request.arguments)
        val variables = stringsOf(request.variables.map { [name, value] -> "$name=$value" })
        val code = functions.spawn(pid.ptr, executable.cstr.ptr, actions, attributes, arguments, variables)
        return pid.value.takeIf { code == SUCCESS } ?: NOT_PREPARED
    }

    private fun MemScope.stringsOf(texts: List<String>): CPointer<CPointerVar<ByteVar>> {
        val strings = allocArray<CPointerVar<ByteVar>>(texts.size + 1)
        texts.forEachIndexed { index, text -> strings[index] = text.cstr.ptr }
        strings[texts.size] = null
        return strings
    }

    private class StandardStreams(pipes: List<Pair<Int, Int>>) {
        val input: Pair<Int, Int> = pipes[STANDARD_INPUT]
        val output: Pair<Int, Int> = pipes[STANDARD_OUTPUT]
        val error: Pair<Int, Int> = pipes[STANDARD_ERROR]
        val childEnds: List<Int> = listOf(input.first, output.second, error.second)
        val parentEnds: List<Int> = listOf(input.second, output.first, error.first)
    }
}
