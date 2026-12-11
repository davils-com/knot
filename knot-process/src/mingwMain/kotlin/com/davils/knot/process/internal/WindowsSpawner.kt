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
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import kotlinx.cinterop.wcstr
import platform.posix.memset
import platform.windows.AssignProcessToJobObject
import platform.windows.CREATE_NO_WINDOW
import platform.windows.CREATE_SUSPENDED
import platform.windows.CREATE_UNICODE_ENVIRONMENT
import platform.windows.CloseHandle
import platform.windows.CreateJobObjectW
import platform.windows.CreatePipe
import platform.windows.CreateProcessW
import platform.windows.DeleteProcThreadAttributeList
import platform.windows.EXTENDED_STARTUPINFO_PRESENT
import platform.windows.HANDLE
import platform.windows.HANDLEVar
import platform.windows.HANDLE_FLAG_INHERIT
import platform.windows.InitializeProcThreadAttributeList
import platform.windows.PROCESS_INFORMATION
import platform.windows.PROC_THREAD_ATTRIBUTE_HANDLE_LIST
import platform.windows.ResumeThread
import platform.windows.SECURITY_ATTRIBUTES
import platform.windows.SIZE_TVar
import platform.windows.STARTF_USESTDHANDLES
import platform.windows.STARTUPINFOEXW
import platform.windows.SetHandleInformation
import platform.windows.TRUE
import platform.windows.TerminateProcess
import platform.windows.UpdateProcThreadAttribute

private const val STREAMS: Int = 3
private const val ONE_ATTRIBUTE: UInt = 1u
private const val NOT_RESUMED: UInt = UInt.MAX_VALUE
private const val FAILED_START: UInt = 1u

internal class WindowsSpawner(private val lookup: ExecutableLookup) : Spawner {
    private val lock: Guard = guard()

    override fun spawn(request: SpawnRequest): Spawn {
        val executable = lookup.find(request.executable, request.variables)
        val refusal = executable?.let { found -> StartFailure.Refused.takeIf { lookup.isBatchFile(found) } }
        if (executable == null || refusal != null) return Spawn.Failed(refusal ?: StartFailure.NotFound)
        return lock.locked { spawnWith(executable, request) }
    }

    private fun spawnWith(executable: String, request: SpawnRequest): Spawn {
        val pipes = openPipes() ?: return Spawn.Failed(StartFailure.Failed)
        val spawn = memScoped { start(executable, request, pipes) }
        pipes.childEnds.forEach(::closeHandle)
        if (spawn is Spawn.Failed) pipes.parentEnds.forEach(::closeHandle)
        return spawn
    }

    private fun openPipes(): StandardPipes? {
        val input = openPipe(isParentReading = false)
        val output = openPipe(isParentReading = true)
        val error = openPipe(isParentReading = true)
        val opened = listOfNotNull(input, output, error)
        if (input != null && output != null && error != null) return StandardPipes(input, output, error)
        opened.forEach { [reading, writing] ->
            closeHandle(reading)
            closeHandle(writing)
        }
        return null
    }

    private fun openPipe(isParentReading: Boolean): Pair<COpaquePointer, COpaquePointer>? = memScoped {
        val attributes = alloc<SECURITY_ATTRIBUTES>()
        attributes.nLength = sizeOf<SECURITY_ATTRIBUTES>().convert()
        attributes.lpSecurityDescriptor = null
        attributes.bInheritHandle = TRUE
        val reading = alloc<HANDLEVar>()
        val writing = alloc<HANDLEVar>()
        val isOpen = CreatePipe(reading.ptr, writing.ptr, attributes.ptr, 0u) != 0
        val pair = reading.value?.let { readEnd -> writing.value?.let { writeEnd -> Pair(readEnd, writeEnd) } }
        val opened = pair?.takeIf { isOpen }
        val parentEnd = opened?.first?.takeIf { isParentReading } ?: opened?.second
        parentEnd?.let { end -> val _ = SetHandleInformation(end, HANDLE_FLAG_INHERIT.convert(), 0u) }
        opened
    }

    private fun MemScope.start(executable: String, request: SpawnRequest, pipes: StandardPipes): Spawn {
        val size = alloc<SIZE_TVar>()
        val _ = InitializeProcThreadAttributeList(null, ONE_ATTRIBUTE, 0u, size.ptr)
        val list = allocArray<ByteVar>(
            size.value.convert<Int>(),
        ).reinterpret<cnames.structs._PROC_THREAD_ATTRIBUTE_LIST>()
        val isInitialized = InitializeProcThreadAttributeList(list, ONE_ATTRIBUTE, 0u, size.ptr) != 0
        if (!isInitialized) return Spawn.Failed(StartFailure.Failed)
        try {
            val handles = allocArray<HANDLEVar>(STREAMS)
            pipes.childEnds.forEachIndexed { index, handle -> handles[index] = handle }
            val isRestricted = UpdateProcThreadAttribute(
                list,
                0u,
                PROC_THREAD_ATTRIBUTE_HANDLE_LIST.convert(),
                handles,
                (sizeOf<HANDLEVar>() * STREAMS).convert(),
                null,
                null,
            ) != 0
            return Spawn.Failed(StartFailure.Failed).takeUnless { isRestricted }
                ?: create(executable, request, pipes, list)
        } finally {
            DeleteProcThreadAttributeList(list)
        }
    }

    private fun MemScope.create(
        executable: String,
        request: SpawnRequest,
        pipes: StandardPipes,
        list: COpaquePointer,
    ): Spawn {
        val startup = alloc<STARTUPINFOEXW>()
        val _ = memset(startup.ptr, 0, sizeOf<STARTUPINFOEXW>().convert())
        startup.StartupInfo.cb = sizeOf<STARTUPINFOEXW>().convert()
        startup.StartupInfo.dwFlags = STARTF_USESTDHANDLES.convert()
        startup.StartupInfo.hStdInput = pipes.input.first
        startup.StartupInfo.hStdOutput = pipes.output.second
        startup.StartupInfo.hStdError = pipes.error.second
        startup.lpAttributeList = list.reinterpret()
        val information = alloc<PROCESS_INFORMATION>()
        val flags = CREATE_SUSPENDED or CREATE_UNICODE_ENVIRONMENT or CREATE_NO_WINDOW or EXTENDED_STARTUPINFO_PRESENT
        val isCreated = CreateProcessW(
            lpApplicationName = executable,
            lpCommandLine = commandLineOf(executable, request.arguments).wcstr.ptr,
            lpProcessAttributes = null,
            lpThreadAttributes = null,
            bInheritHandles = TRUE,
            dwCreationFlags = flags.convert(),
            lpEnvironment = environmentBlockOf(request.variables).wcstr.ptr,
            lpCurrentDirectory = request.workingDirectory,
            lpStartupInfo = startup.StartupInfo.ptr,
            lpProcessInformation = information.ptr,
        ) != 0
        val process = information.hProcess?.takeIf { isCreated } ?: return Spawn.Failed(StartFailure.Failed)
        return resumed(process, information.hThread, pipes)
    }

    private fun resumed(process: COpaquePointer, thread: HANDLE?, pipes: StandardPipes): Spawn {
        val job = CreateJobObjectW(null, null)
        val isAssigned = job != null && AssignProcessToJobObject(job, process) != 0
        if (!isAssigned) job?.let(::closeHandle)
        val isResumed = thread != null && ResumeThread(thread) != NOT_RESUMED
        thread?.let(::closeHandle)
        if (!isResumed) {
            val _ = TerminateProcess(process, FAILED_START)
            closeHandle(process)
            job?.takeIf { isAssigned }?.let(::closeHandle)
            return Spawn.Failed(StartFailure.Failed)
        }
        val windowsProcess = WindowsProcess(
            process = process,
            job = job?.takeIf { isAssigned },
            input = pipes.input.second,
            output = pipes.output.first,
            error = pipes.error.first,
        )
        return Spawn.Spawned(windowsProcess)
    }

    private class StandardPipes(
        val input: Pair<COpaquePointer, COpaquePointer>,
        val output: Pair<COpaquePointer, COpaquePointer>,
        val error: Pair<COpaquePointer, COpaquePointer>,
    ) {
        val childEnds: List<COpaquePointer> = listOf(input.first, output.second, error.second)
        val parentEnds: List<COpaquePointer> = listOf(input.second, output.first, error.first)
    }
}

internal fun closeHandle(handle: COpaquePointer) {
    val _ = CloseHandle(handle)
}
