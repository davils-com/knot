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

package com.davils.knot.process.internal.fixture

import com.davils.knot.process.ProcessLauncherBuilder
import com.davils.knot.process.internal.Spawner
import com.davils.knot.process.internal.SpawningLauncher
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.GaugePoint
import com.davils.kollect.core.snapshot.Point
import com.davils.kollect.core.snapshot.SumPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.ContinuationInterceptor
import kotlin.time.TimeSource

internal fun launcherOf(
    scope: CoroutineScope,
    spawner: Spawner,
    timeSource: TimeSource.WithComparableMarks,
    block: ProcessLauncherBuilder.() -> Unit = {},
): SpawningLauncher {
    val builder = ProcessLauncherBuilder()
    builder.timeSource = timeSource
    builder.block()
    return SpawningLauncher(
        configuration = builder.build(),
        scope = scope,
        dispatcher = dispatcherOf(scope),
        spawner = spawner,
    )
}

internal fun dispatcherOf(scope: CoroutineScope): CoroutineDispatcher =
    requireNotNull(scope.coroutineContext[ContinuationInterceptor]) as CoroutineDispatcher

internal suspend fun withScope(block: suspend (CoroutineScope) -> Unit) {
    val scope = CoroutineScope(currentCoroutineContext() + Job())
    try {
        block(scope)
    } finally {
        scope.cancel()
    }
}

internal fun MeterRegistry.sum(name: String, vararg labels: String): Double {
    val point = pointOf(name, labels.toList()) as? SumPoint
    return point?.value ?: 0.0
}

internal fun MeterRegistry.gauge(name: String, vararg labels: String): Double? {
    val point = pointOf(name, labels.toList()) as? GaugePoint
    return point?.value
}

private fun MeterRegistry.pointOf(name: String, labels: List<String>): Point? {
    val family = snapshot().family(MetricName.of(name)) ?: return null
    return family.points.firstOrNull { point -> point.labels.values == labels }
}
