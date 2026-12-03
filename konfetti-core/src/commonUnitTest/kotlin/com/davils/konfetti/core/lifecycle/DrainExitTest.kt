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

package com.davils.konfetti.core.lifecycle

import com.davils.konfetti.core.fixture.DeviceEvent
import com.davils.konfetti.core.fixture.INDEXER
import com.davils.konfetti.core.fixture.Topics
import com.davils.konfetti.core.fixture.attach
import com.davils.konfetti.core.fixture.devices
import com.davils.konfetti.core.fixture.send
import com.davils.konfetti.testing.testEventBus
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.coroutines.backgroundScope
import io.kotest.engine.coroutines.testScheduler
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class DrainExitTest : FunSpec({
    context("a drain").config(coroutineTestScope = true) {
        test("whose caller is cancelled abandons what is left, so a later drain returns at once") {
            val bus = devices()
            bus[Topics.devices].attach(INDEXER) { handle { awaitCancellation() } }
            bus[Topics.devices].send(DeviceEvent.Registered("r1"))

            val first = backgroundScope.launch { bus.drain(1.hours) }
            testScheduler.runCurrent()
            first.cancel()
            testScheduler.runCurrent()

            bus.drain(1.seconds).shouldBeInstanceOf<DrainResult.TimedOut>()
            bus.state.value shouldBe BusState.Closed
        }

        test("that begins while another runs waits no longer than its own timeout") {
            val bus = devices()
            bus[Topics.devices].attach(INDEXER) { handle { awaitCancellation() } }
            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            val first = backgroundScope.async { bus.drain(1.hours) }
            testScheduler.runCurrent()

            val second = bus.drain(1.seconds)

            second.shouldBeInstanceOf<DrainResult.TimedOut>().abandoned shouldBe 1
            first.await() shouldBe second
            bus.state.value shouldBe BusState.Closed
        }

        test("settles what waits in a partition whose pump ended with the scope of the bus") {
            val job = Job()
            val gate = CompletableDeferred<Unit>()
            val scope = CoroutineScope(job + StandardTestDispatcher(testScheduler))
            val bus = testEventBus(scope) { topic(Topics.devices) }
            scope.launch { withContext(NonCancellable) { gate.await() } }
            testScheduler.runCurrent()
            job.cancel()
            testScheduler.runCurrent()

            bus[Topics.devices].publish(DeviceEvent.Registered("r1"))
            bus.drain(1.seconds)

            val metrics = bus[Topics.devices].metrics
            metrics.published shouldBe metrics.dispatched + metrics.dropped
            gate.complete(Unit)
        }
    }
})
