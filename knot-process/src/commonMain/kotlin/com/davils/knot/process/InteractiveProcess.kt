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

import kotlinx.io.bytestring.ByteString

/**
 * A process that [ProcessLauncher.open] started, or failed to start, whose standard input stays open while it runs.
 *
 * It is the process of a conversation, such as a language server or another program that answers line by line on its
 * standard output what it reads from its standard input. To end such a process gracefully, close its input with
 * [closeInput], give it time to exit by itself and call [terminate] for one that does not.
 *
 * Implementations are thread-safe.
 *
 * @since 4.1.0
 */
public interface InteractiveProcess : RunningProcess {
    /**
     * Writes [bytes] to the standard input of the process and suspends until the operating system took all of them.
     *
     * Writes are never mixed: the process reads the bytes of one call as a whole, after those of every call that was
     * accepted before it. A process that does not read holds the writer back once the pipe of the operating system is
     * full, until it reads again or ends, so a caller that must not wait puts its call in a timeout. A cancelled call
     * either wrote nothing or its bytes are still written as a whole, so cancelling never leaves half a message.
     *
     * @param bytes the bytes, at most [ProcessLimits.MAX_INPUT_BYTES] of them.
     * @return whether the operating system took the bytes: `false` once the input is closed or broken, the process
     * ended or never started. `true` does not say that the process read them.
     * @throws IllegalArgumentException if [bytes] is larger than the limit.
     * @since 4.1.0
     */
    public suspend fun write(bytes: ByteString): Boolean

    /**
     * Closes the standard input of the process after everything that was accepted before was written, and returns at
     * once. Later calls of [write] return `false`. Does nothing for an input that is closed already.
     *
     * @since 4.1.0
     */
    public fun closeInput()
}
