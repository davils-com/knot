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

package com.davils.knot.shutdown.process

/**
 * Takes an exception that ended a thread and that nobody caught, for [ShutdownRuntime.installUncaughtHandler].
 *
 * It runs on the thread the exception ended and must not throw; a handler of Knot contains what it calls.
 *
 * @since 4.0.0
 */
public fun interface UncaughtHandler {
    /**
     * Takes [cause], which ended a thread at [origin].
     *
     * @param origin where the exception ended: the name of the thread on the JVM, `native` on Kotlin/Native, which
     * names no threads.
     * @param cause the exception.
     * @since 4.0.0
     */
    public fun uncaught(origin: String, cause: Throwable)
}
