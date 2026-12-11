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

import com.davils.knot.process.ProcessOutcome
import com.davils.kollect.core.Family
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.declare.FamilyBuilder
import com.davils.kollect.core.meter.Counter
import com.davils.kollect.core.meter.Gauge
import com.davils.kollect.core.meter.Timer
import kotlin.time.Duration

private const val NAME: String = "name"
private const val OUTCOME: String = "outcome"
private const val NOT_STARTED: String = "not_started"

internal class ProcessMeters(registry: MeterRegistry, private val name: String) {
    private val runs: Family<Counter> = counterOf(
        registry = registry,
        metric = "knot.process.runs",
        text = RUNS_TEXT,
        labels = { labelKeys(NAME, OUTCOME) },
    )
    private val durations: Family<Timer> = timerOf(registry)
    private val running: Gauge = gaugeOf(registry).with(name)
    private val rejectedEvents: Counter = counterOf(
        registry = registry,
        metric = "knot.process.rejected_events",
        text = REJECTED_TEXT,
        labels = { labelKeys(NAME) },
    ).with(name)

    fun running(count: Int) {
        running.set(count.toDouble())
    }

    fun ended(outcome: ProcessOutcome, elapsed: Duration) {
        val counter = runs.with(name, outcome.label)
        counter.increment()
        val timer = durations.with(name, outcome.label)
        timer.record(elapsed)
    }

    fun notStarted() {
        val counter = runs.with(name, NOT_STARTED)
        counter.increment()
    }

    fun rejectedEvent() {
        rejectedEvents.increment()
    }

    private companion object {
        const val RUNS_TEXT: String = "The processes a launcher started or refused, by how they ended."
        const val REJECTED_TEXT: String = "The events of a launcher that its event bus did not take."

        fun counterOf(
            registry: MeterRegistry,
            metric: String,
            text: String,
            labels: FamilyBuilder.() -> Unit,
        ): Family<Counter> {
            val registration = registry.counter(metric) {
                description = text
                labels()
            }
            return registration.family
        }

        fun timerOf(registry: MeterRegistry): Family<Timer> {
            val registration = registry.timer("knot.process.duration") {
                description = "How long the processes of a launcher ran, by how they ended."
                labelKeys(NAME, OUTCOME)
            }
            return registration.family
        }

        fun gaugeOf(registry: MeterRegistry): Family<Gauge> {
            val registration = registry.gauge("knot.process.running") {
                description = "The processes of a launcher that are running."
                labelKeys(NAME)
            }
            return registration.family
        }
    }
}
