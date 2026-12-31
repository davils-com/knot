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

import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.process.command
import com.davils.knot.process.internal.fixture.FakeProcess
import com.davils.knot.process.internal.fixture.launcherOf
import com.davils.knot.process.internal.fixture.withScope
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext

private const val GIT: String = "git"

private val calls: Map<String, suspend (ProcessLauncher) -> Any> = mapOf(
    "run" to { launcher -> launcher.run(command(GIT)) },
    "start" to { launcher -> launcher.start(command(GIT)) },
    "open" to { launcher -> launcher.open(command(GIT)) },
)

class CancelledStartTest : FunSpec({
    coroutineTestScope = true

    calls.forEach { [name, call] ->
        test("$name leaves no process behind when its caller is cancelled while the process starts") {
            withScope { scope ->
                val process = FakeProcess(exitCode = null)
                val callers = mutableListOf<Job>()
                val spawner = Spawner {
                    callers.forEach { caller -> caller.cancel() }
                    Spawn.Spawned(process)
                }
                val launcher = launcherOf(scope, spawner, testCoroutineScheduler.timeSource)
                val calling = async(start = CoroutineStart.LAZY) { call(launcher) }
                callers += calling

                shouldThrow<CancellationException> { calling.await() }

                process.destroyed shouldBe listOf(false)
            }
        }
    }

    test("a caller that is cancelled already starts nothing") {
        withScope { scope ->
            val requests = mutableListOf<SpawnRequest>()
            val spawner = Spawner { request ->
                requests += request
                Spawn.Spawned(FakeProcess())
            }
            val launcher = launcherOf(scope, spawner, testCoroutineScheduler.timeSource)
            val calling = async<InteractiveProcess>(start = CoroutineStart.UNDISPATCHED) {
                currentCoroutineContext().cancel()
                launcher.open(command(GIT))
            }

            shouldThrow<CancellationException> { calling.await() }

            requests.shouldBeEmpty()
        }
    }
})
