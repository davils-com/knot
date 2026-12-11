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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.knot.process.internal

import com.davils.knot.process.ProcessEvent
import com.davils.knot.process.ProcessLauncherConfiguration
import com.davils.knot.process.ProcessOutcome
import com.davils.knot.process.StartFailure
import com.davils.konfetti.core.EventBus
import com.davils.konfetti.core.Topic
import com.davils.konfetti.core.publish.PublishResult
import com.davils.kore.core.failure.isolated
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.Duration

internal class LauncherTelemetry(configuration: ProcessLauncherConfiguration) {
    private val name: String = configuration.name
    private val topic: Topic<ProcessEvent>? = configuration.events?.let { bus -> topicOf(bus) }
    private val meters: ProcessMeters? = configuration.meters?.let { registry -> ProcessMeters(registry, name) }
    private val running: AtomicInt = AtomicInt(0)

    fun started(program: String) {
        val count = running.incrementAndFetch()
        meters?.running(count)
        emit(ProcessEvent.Started(name, program))
    }

    fun ended(program: String, outcome: ProcessOutcome, elapsed: Duration) {
        val count = running.decrementAndFetch()
        meters?.running(count)
        meters?.ended(outcome, elapsed)
        emit(ProcessEvent.Ended(launcher = name, program = program, outcome = outcome, elapsed = elapsed))
    }

    fun notStarted(program: String, reason: StartFailure) {
        meters?.notStarted()
        emit(ProcessEvent.NotStarted(launcher = name, program = program, reason = reason))
    }

    private fun emit(event: ProcessEvent) {
        val target = topic?.takeIf { listened -> listened.hasConsumers } ?: return
        val result = isolated { target.offer(event) }.getOrNull()
        if (result is PublishResult.Published) return
        meters?.rejectedEvent()
    }

    private companion object {
        fun topicOf(bus: EventBus): Topic<ProcessEvent> {
            if (ProcessEvent.TOPIC !in bus) bus.declare(ProcessEvent.TOPIC)
            return bus[ProcessEvent.TOPIC]
        }
    }
}
