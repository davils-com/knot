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

import com.davils.knot.process.ProcessStream

internal interface SpawnedProcess {
    suspend fun read(stream: ProcessStream, buffer: ByteArray): Int

    fun writeInput(bytes: ByteArray)

    fun closeInput()

    suspend fun awaitExit(): Int

    fun destroy(isForcible: Boolean)

    fun close()

    fun release()
}
