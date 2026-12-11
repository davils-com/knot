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

import kotlinx.cinterop.ExperimentalForeignApi
import platform.windows.FILE_ATTRIBUTE_DIRECTORY
import platform.windows.GetFileAttributesW
import platform.windows.INVALID_FILE_ATTRIBUTES

private const val SEPARATOR: Char = '\\'
private const val ALTERNATIVE_SEPARATOR: Char = '/'
private const val DRIVE_MARK: Char = ':'
private const val UNC_PREFIX: String = "\\\\"
private const val DRIVE_PREFIX_LENGTH: Int = 3

internal object WindowsFiles : ExecutableFiles {
    override fun isAbsolute(path: String): Boolean {
        val hasDrive = path.length >= DRIVE_PREFIX_LENGTH && path[0].isLetter() && path[1] == DRIVE_MARK
        val isDrivePath = hasDrive && isSeparator(path[2])
        return isDrivePath || path.startsWith(UNC_PREFIX)
    }

    override fun child(directory: String, name: String): String =
        directory.trimEnd(SEPARATOR, ALTERNATIVE_SEPARATOR) + SEPARATOR + name

    override fun nameOf(path: String): String {
        val name = path.substringAfterLast(SEPARATOR)
        return name.substringAfterLast(ALTERNATIVE_SEPARATOR)
    }

    override fun isFile(path: String): Boolean {
        val attributes = GetFileAttributesW(path)
        val directory = attributes and FILE_ATTRIBUTE_DIRECTORY.toUInt()
        return attributes != INVALID_FILE_ATTRIBUTES && directory == 0u
    }

    override fun isExecutable(path: String): Boolean = isFile(path)

    private fun isSeparator(character: Char): Boolean = character == SEPARATOR || character == ALTERNATIVE_SEPARATOR
}
