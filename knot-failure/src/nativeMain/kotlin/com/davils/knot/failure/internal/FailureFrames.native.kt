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

@file:OptIn(ExperimentalNativeApi::class)

package com.davils.knot.failure.internal

import kotlin.experimental.ExperimentalNativeApi

private const val UNKNOWN_TYPE: String = "Throwable"
private const val SYMBOL_PREFIX: String = "kfun:"
private const val OFFSET_SEPARATOR: String = " + "
private const val FRAME_PREFIX: String = "at "

internal actual fun qualifiedTypeOf(cause: Throwable): String = cause::class.qualifiedName ?: UNKNOWN_TYPE

internal actual fun framesOf(cause: Throwable): List<String> = cause.getStackTrace().mapNotNull(::symbolOf)

internal actual fun currentThreadName(): String? = null

internal actual fun stackLinesOf(cause: Throwable): List<String> =
    cause.getStackTrace().map { line -> line.trim().removePrefix(FRAME_PREFIX) }

internal actual fun isPlatformFatal(cause: Throwable): Boolean = cause is OutOfMemoryError

private fun symbolOf(line: String): String? {
    val start = line.indexOf(SYMBOL_PREFIX)
    if (start < 0) return null
    val symbol = line.substring(start + SYMBOL_PREFIX.length).substringBefore(OFFSET_SEPARATOR)
    return symbol.trim().takeIf(String::isNotEmpty)
}
