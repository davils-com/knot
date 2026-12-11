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
    id("knot.host-library")
}

kreate {
    project {
        description = "The child processes of a Davils application: commands without a shell, bounded output, " +
            "timeouts that end the whole process tree, events and meters, for the JVM and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(libs.kore.core)
    commonMainApi(project(":knot-environment"))
    commonMainApi(libs.konfetti.core)
    commonMainApi(libs.kollect.core)
    commonMainApi(libs.kotlinx.coroutines.core)
    commonMainApi(libs.kotlinx.io.bytestring)
}

val testConfigurations: Set<String> = setOf("commonUnitTestImplementation", "nativeTestImplementation")

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.konfetti.testing.get()))
}
