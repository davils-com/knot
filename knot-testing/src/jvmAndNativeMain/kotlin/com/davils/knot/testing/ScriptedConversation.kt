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

package com.davils.knot.testing

import com.davils.knot.process.ProcessStream
import kotlinx.coroutines.flow.Flow
import kotlinx.io.bytestring.ByteString

/**
 * The inside of a process that a [ScriptedLauncher] opened: what a behaviour set with [ScriptedLauncher.onOpen] reads
 * from its standard input and writes to its standard output and its standard error.
 *
 * @since 4.1.0
 */
public interface ScriptedConversation {
    /**
     * What the code under test writes to the process, one element per write, ending when it closes the input. It is
     * collected once.
     *
     * @since 4.1.0
     */
    public val input: Flow<ByteString>

    /**
     * Writes [bytes] as the process and suspends while the code under test does not read them.
     *
     * @param bytes the bytes.
     * @param stream the stream the process writes to, its standard output by default.
     * @since 4.1.0
     */
    public suspend fun write(bytes: ByteString, stream: ProcessStream = ProcessStream.Output)
}
