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

private const val NUL: Char = '\u0000'
private const val SLASH: Char = '/'
private const val BACKSLASH: Char = '\\'
private const val COLON: Char = ':'
private const val DRIVE_PREFIX_LENGTH: Int = 3
private val namePunctuation: Set<Char> = setOf('.', '_', ':', '-')

internal fun isValidName(name: String): Boolean {
    val first = name.firstOrNull()
    val isBounded = name.length <= ProcessLimits.MAX_NAME_LENGTH
    return isBounded && first != null && isAsciiAlphanumeric(first) && name.all(::isNameCharacter)
}

internal fun isValidPath(path: String): Boolean {
    val isBounded = path.length in 1..ProcessLimits.MAX_PATH_LENGTH
    return isBounded && !hasNul(path)
}

internal fun isValidExecutable(executable: String): Boolean {
    if (!isValidPath(executable)) return false
    return isBareName(executable) || isAbsolutePath(executable)
}

internal fun isBareName(executable: String): Boolean =
    executable.none { character -> character == SLASH || character == BACKSLASH || character == COLON }

internal fun programOf(executable: String): String {
    val separator = executable.lastIndexOfAny(charArrayOf(SLASH, BACKSLASH))
    return executable.substring(separator + 1)
}

internal fun hasNul(text: String): Boolean = text.any { character -> character == NUL }

private fun isAbsolutePath(path: String): Boolean {
    val first = path.first()
    val isRooted = first == SLASH || path.startsWith("$BACKSLASH$BACKSLASH")
    return isRooted || isDrivePath(path)
}

private fun isDrivePath(path: String): Boolean {
    if (path.length < DRIVE_PREFIX_LENGTH) return false
    val isDrive = isAsciiLetter(path[0]) && path[1] == COLON
    return isDrive && (path[2] == SLASH || path[2] == BACKSLASH)
}

private fun isNameCharacter(character: Char): Boolean = isAsciiAlphanumeric(character) || character in namePunctuation

private fun isAsciiAlphanumeric(character: Char): Boolean = isAsciiLetter(character) || character in '0'..'9'

private fun isAsciiLetter(character: Char): Boolean = character in 'a'..'z' || character in 'A'..'Z'
