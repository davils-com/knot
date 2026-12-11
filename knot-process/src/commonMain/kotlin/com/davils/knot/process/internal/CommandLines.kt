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

private const val QUOTE: Char = '"'
private const val BACKSLASH: Char = '\\'
private const val SEPARATOR: String = " "
private val separating: Set<Char> = setOf(' ', '\t', '\n', '\u000B', QUOTE)

internal fun commandLineOf(executable: String, arguments: List<String>): String {
    val program = "$QUOTE$executable$QUOTE"
    return (listOf(program) + arguments.map(::quotedArgument)).joinToString(SEPARATOR)
}

internal fun quotedArgument(argument: String): String {
    val isPlain = argument.isNotEmpty() && argument.none { character -> character in separating }
    if (isPlain) return argument
    val quoted = StringBuilder().append(QUOTE)
    var backslashes = 0
    argument.forEach { character ->
        val isBackslash = character == BACKSLASH
        val escapes = (backslashes * 2 + 1).takeIf { character == QUOTE } ?: backslashes
        if (!isBackslash) quoted.append(BACKSLASH.toString().repeat(escapes)).append(character)
        backslashes = (backslashes + 1).takeIf { isBackslash } ?: 0
    }
    quoted.append(BACKSLASH.toString().repeat(backslashes * 2)).append(QUOTE)
    return quoted.toString()
}
