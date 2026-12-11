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

import com.davils.knot.process.StartFailure
import com.davils.knot.process.internal.Spawn
import com.davils.knot.process.internal.SpawnRequest
import com.davils.knot.process.internal.Spawner

internal class FakeSpawner(private val spawn: Spawn) : Spawner {
    val requests: MutableList<SpawnRequest> = mutableListOf()

    override fun spawn(request: SpawnRequest): Spawn {
        requests += request
        return spawn
    }

    companion object {
        fun of(process: FakeProcess): FakeSpawner = FakeSpawner(Spawn.Spawned(process))

        fun failing(reason: StartFailure): FakeSpawner = FakeSpawner(Spawn.Failed(reason))
    }
}
