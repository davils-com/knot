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

package com.davils.knot.process.internal

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.reinterpret

private const val SPAWN: String = "posix_spawn"
private const val INIT_ACTIONS: String = "posix_spawn_file_actions_init"
private const val DESTROY_ACTIONS: String = "posix_spawn_file_actions_destroy"
private const val ADD_DUPLICATE: String = "posix_spawn_file_actions_adddup2"
private const val ADD_CLOSE_FROM: String = "posix_spawn_file_actions_addclosefrom_np"
private const val ADD_DIRECTORY: String = "posix_spawn_file_actions_addchdir"
private const val ADD_DIRECTORY_NP: String = "posix_spawn_file_actions_addchdir_np"
private const val INIT_ATTRIBUTES: String = "posix_spawnattr_init"
private const val DESTROY_ATTRIBUTES: String = "posix_spawnattr_destroy"
private const val SET_FLAGS: String = "posix_spawnattr_setflags"
private const val SET_GROUP: String = "posix_spawnattr_setpgroup"
private const val SET_MASK: String = "posix_spawnattr_setsigmask"
private const val SET_DEFAULTS: String = "posix_spawnattr_setsigdefault"

private val requiredSymbols: List<String> = listOf(
    SPAWN,
    INIT_ACTIONS,
    DESTROY_ACTIONS,
    ADD_DUPLICATE,
    INIT_ATTRIBUTES,
    DESTROY_ATTRIBUTES,
    SET_FLAGS,
    SET_GROUP,
    SET_MASK,
    SET_DEFAULTS,
)

internal class SpawnFunctions(
    val spawn: CPointer<
        CFunction<
            (
                CPointer<IntVar>?,
                CPointer<ByteVar>?,
                COpaquePointer?,
                COpaquePointer?,
                CPointer<CPointerVar<ByteVar>>?,
                CPointer<CPointerVar<ByteVar>>?,
            ) -> Int,
            >,
        >,
    val initActions: CPointer<CFunction<(COpaquePointer?) -> Int>>,
    val destroyActions: CPointer<CFunction<(COpaquePointer?) -> Int>>,
    val addDuplicate: CPointer<CFunction<(COpaquePointer?, Int, Int) -> Int>>,
    val addCloseFrom: CPointer<CFunction<(COpaquePointer?, Int) -> Int>>?,
    val addDirectory: CPointer<CFunction<(COpaquePointer?, CPointer<ByteVar>?) -> Int>>?,
    val initAttributes: CPointer<CFunction<(COpaquePointer?) -> Int>>,
    val destroyAttributes: CPointer<CFunction<(COpaquePointer?) -> Int>>,
    val setFlags: CPointer<CFunction<(COpaquePointer?, Short) -> Int>>,
    val setGroup: CPointer<CFunction<(COpaquePointer?, Int) -> Int>>,
    val setMask: CPointer<CFunction<(COpaquePointer?, COpaquePointer?) -> Int>>,
    val setDefaults: CPointer<CFunction<(COpaquePointer?, COpaquePointer?) -> Int>>,
) {
    companion object {
        fun resolve(calls: PosixCalls): SpawnFunctions? {
            val symbols = requiredSymbols.associateWith(calls::symbol)
            val isComplete = symbols.values.all { symbol -> symbol != null }
            if (!isComplete) return null
            val directory = calls.symbol(ADD_DIRECTORY) ?: calls.symbol(ADD_DIRECTORY_NP)
            return SpawnFunctions(
                spawn = symbols.named(SPAWN).reinterpret(),
                initActions = symbols.named(INIT_ACTIONS).reinterpret(),
                destroyActions = symbols.named(DESTROY_ACTIONS).reinterpret(),
                addDuplicate = symbols.named(ADD_DUPLICATE).reinterpret(),
                addCloseFrom = calls.symbol(ADD_CLOSE_FROM)?.reinterpret(),
                addDirectory = directory?.reinterpret(),
                initAttributes = symbols.named(INIT_ATTRIBUTES).reinterpret(),
                destroyAttributes = symbols.named(DESTROY_ATTRIBUTES).reinterpret(),
                setFlags = symbols.named(SET_FLAGS).reinterpret(),
                setGroup = symbols.named(SET_GROUP).reinterpret(),
                setMask = symbols.named(SET_MASK).reinterpret(),
                setDefaults = symbols.named(SET_DEFAULTS).reinterpret(),
            )
        }

        private fun Map<String, COpaquePointer?>.named(name: String): COpaquePointer = checkNotNull(get(name))
    }
}
