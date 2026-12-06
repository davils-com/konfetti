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

package com.davils.konfetti.core.publish

import com.davils.konfetti.core.Envelope
import com.davils.konfetti.core.fixture.AuditEvent
import com.davils.konfetti.core.fixture.Broken
import com.davils.konfetti.core.fixture.DeviceEvent
import com.davils.konfetti.core.fixture.RecordingLogger
import com.davils.konfetti.core.fixture.Topics
import com.davils.konfetti.core.fixture.attach
import com.davils.konfetti.core.fixture.devices
import com.davils.konfetti.core.fixture.text
import com.davils.kore.core.identity.UuidV7
import com.davils.kore.core.identity.generator.UuidGenerator
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.coroutines.backgroundScope
import io.kotest.engine.coroutines.testScheduler
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first

private const val HOOK_TYPE: String = "konfetti.hook.type"

private val brokenIds = UuidGenerator<UuidV7> { throw Broken("no ids") }

class HookFailureTest : FunSpec({
    context("an id generator that throws").config(coroutineTestScope = true) {
        test("falls back to the generator of Kore and is logged") {
            val logger = RecordingLogger()
            val bus = devices {
                identifiers = brokenIds
                logging { this.logger = logger }
            }

            val result = bus[Topics.devices].publish(DeviceEvent.Registered("r1"))

            result.shouldBeInstanceOf<PublishResult.Published<DeviceEvent>>()
            val failed = logger.single("The id generator of the bus failed")
            failed.level shouldBe LogLevel.Warn
            failed.logger shouldBe "konfetti.hooks"
            failed.text("konfetti.failure.type") shouldBe "Broken"
            (failed.text(HOOK_TYPE) == null) shouldBe false
        }
    }

    context("an ordering key that cannot be computed").config(coroutineTestScope = true) {
        test("rejects the publication and is logged with its topic") {
            val logger = RecordingLogger()
            val bus = devices {
                logging { this.logger = logger }
                topic(Topics.audits) { orderBy { throw Broken("no key") } }
            }

            bus[Topics.audits].publish(AuditEvent("a"))

            val failed = logger.single("The ordering key of an event could not be computed")
            failed.text("messaging.destination.name") shouldBe Topics.audits.name.value
            failed.text("konfetti.failure.type") shouldBe "Broken"
        }
    }

    context("the flow of a topic").config(coroutineTestScope = true) {
        test("finds a free name when configuration took the one it would use") {
            val bus = devices()
            bus[Topics.devices].attach("konfetti.flow-1") { handle { } }
            val first = backgroundScope.async { bus[Topics.devices].events().first() }
            testScheduler.runCurrent()

            bus[Topics.devices].publish(DeviceEvent.Registered("r1"))

            val envelope: Envelope<DeviceEvent> = first.await()
            envelope.payload shouldBe DeviceEvent.Registered("r1")
        }
    }
})
