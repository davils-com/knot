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

plugins {
    id("knot.serialization-library")
}

kreate {
    project {
        description = "The store of configurations: live values, atomic and journaled writes, history and " +
            "rollback, on files of the file system of Knot, on key-value storage such as Web Storage or in memory."
    }
}

dependencies {
    commonMainApi(project(":knot-configuration:knot-configuration-core"))
    commonMainApi(project(":knot-filesystem:knot-filesystem-core"))
    commonMainApi(project(":knot-filesystem:knot-filesystem-web"))
    commonMainApi(project(":knot-shutdown"))
    commonMainApi(libs.konfetti.core)
    commonMainApi(libs.kollect.core)
}

val testConfigurations: Set<String> = setOf("commonUnitTestImplementation", "wasmJsTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.konfetti.testing.get()))
}
