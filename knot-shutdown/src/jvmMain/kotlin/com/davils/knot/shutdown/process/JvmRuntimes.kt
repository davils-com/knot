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
 * The runtime of the real JVM, [ShutdownRuntime.Platform] on the JVM.
 *
 * Since 4.0.0 an extension of the companion of [ShutdownRuntime], which keeps the sources of 3.x compiling; the
 * binary of 3.x needs a new build.
 *
 * @since 1.0.0
 */
@Deprecated(
    message = "The runtime of the process is the same on the JVM and on Kotlin/Native.",
    replaceWith = ReplaceWith("ShutdownRuntime.Platform"),
)
public val ShutdownRuntime.Companion.Jvm: ShutdownRuntime get() = ShutdownRuntime.Platform
