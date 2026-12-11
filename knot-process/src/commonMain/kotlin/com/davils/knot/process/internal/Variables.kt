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

import com.davils.knot.environment.Environment
import com.davils.knot.process.ProcessLimits
import com.davils.knot.process.hasNul
import com.davils.kore.core.failure.isolated

private const val ASSIGNMENT: Char = '='

internal fun variablesOf(environment: Environment): Map<String, String>? =
    isolated { readVariables(environment) }.getOrNull()

private fun readVariables(environment: Environment): Map<String, String>? {
    val names = environment.names
    if (names.size > ProcessLimits.MAX_VARIABLES) return null
    val variables = names.mapNotNull { name -> environment.variable(name)?.let { value -> name to value } }
    return variables.toMap().takeIf { variables.all(::isPassable) }
}

private fun isPassable(variable: Pair<String, String>): Boolean {
    val [name, value] = variable
    val isBounded = name.isNotEmpty() && name.length + value.length <= ProcessLimits.MAX_VARIABLE_LENGTH
    val isClean = !hasNul(name) && !hasNul(value) && ASSIGNMENT !in name
    return isBounded && isClean
}
