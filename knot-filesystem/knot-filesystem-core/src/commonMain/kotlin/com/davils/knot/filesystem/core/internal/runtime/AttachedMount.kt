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

package com.davils.knot.filesystem.core.internal.runtime

import com.davils.knot.filesystem.core.ignore.IgnoreRules
import com.davils.knot.filesystem.core.internal.layer.Lease
import com.davils.knot.filesystem.core.internal.watch.MountWatcher
import com.davils.knot.filesystem.core.limit.FileLimits
import com.davils.knot.filesystem.core.mount.MountConfiguration
import com.davils.knot.filesystem.core.path.CaseSensitivity
import com.davils.knot.filesystem.core.path.Scheme
import com.davils.knot.filesystem.core.provider.FileProvider

internal class AttachedMount(
    val configuration: MountConfiguration,
    val provider: FileProvider,
    val limits: FileLimits,
    val ignore: IgnoreRules,
    val resilience: Resilience,
    val archive: Lease?,
) {
    var watcher: MountWatcher? = null

    val scheme: Scheme get() = configuration.scheme

    val sensitivity: CaseSensitivity get() = configuration.caseSensitivity
}
