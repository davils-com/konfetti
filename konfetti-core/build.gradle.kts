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
    id("konfetti.kotlin-library")
}

kreate {
    project {
        description = "The in-process event bus of konfetti: typed topics with partitions that keep the order of a key, " +
            "bounded mailboxes, retries with backoff, dead letters, interceptors, observations and an exact account " +
            "of every envelope."
    }
}

dependencies {
    commonMainApi(libs.kore.core)
    commonMainApi(libs.kore.kheck)
    commonMainApi(libs.kotlinx.coroutines.core)
}

val testConfigurations: Set<String> = setOf(
    "commonUnitTestImplementation",
    "wasmJsTestImplementation",
    "linuxX64TestImplementation",
    "macosArm64TestImplementation",
    "mingwX64TestImplementation",
)

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.project(":konfetti-testing"))
}
