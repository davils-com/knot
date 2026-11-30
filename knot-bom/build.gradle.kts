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
    id("knot.bom")
}

kreate {
    project {
        description = "The bill of materials of Knot: one version for every Knot module."
    }
}

dependencies {
    constraints {
        api(project(":knot-platform"))
        api(project(":knot-environment"))
        api(project(":knot-shutdown"))
        api(project(":knot-failure"))
        api(project(":knot-telemetry"))
        api(project(":knot-testing"))
        api(project(":knot-filesystem:knot-filesystem-directories"))
        api(project(":knot-filesystem:knot-filesystem-core"))
        api(project(":knot-filesystem:knot-filesystem-local"))
        api(project(":knot-filesystem:knot-filesystem-archive"))
        api(project(":knot-filesystem:knot-filesystem-web"))
        api(project(":knot-filesystem:knot-filesystem-testing"))
        api(project(":knot-configuration:knot-configuration-core"))
        api(project(":knot-configuration:knot-configuration-store"))
        api(project(":knot-configuration:knot-configuration-catalog"))
        api(project(":knot-configuration:knot-configuration-testing"))
    }
}
