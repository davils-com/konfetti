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

package com.davils.konfetti.core.consume

import com.davils.konfetti.core.EventBus
import com.davils.konfetti.core.failure.FailurePolicy
import com.davils.konfetti.core.failure.HandlingTimeoutException
import com.davils.konfetti.core.fixture.DeviceEvent
import com.davils.konfetti.core.fixture.INDEXER
import com.davils.konfetti.core.fixture.Topics
import com.davils.konfetti.core.fixture.attach
import com.davils.konfetti.core.fixture.bus
import com.davils.konfetti.core.fixture.send
import com.davils.konfetti.core.fixture.settle
import com.davils.konfetti.core.observe.BusObservation
import com.davils.konfetti.core.observe.DropReason
import com.davils.konfetti.testing.RecordingObserver
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestScope
import io.kotest.engine.coroutines.backgroundScope
import io.kotest.engine.coroutines.testScheduler
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainOnly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val RETAINED: Int = 3

private suspend fun retaining(test: TestScope, observer: RecordingObserver): EventBus {
    val bus = test.bus {
        observe(observer)
        topic(Topics.devices) { retain = RETAINED }
    }
    repeat(RETAINED) { index -> bus[Topics.devices].send(DeviceEvent.Registered("r$index")) }
    test.testScheduler.runCurrent()
    return bus
}

private fun Consumer.shouldHaveDroppedEverything(observer: RecordingObserver, reason: DropReason) {
    metrics.received shouldBe RETAINED.toLong()
    metrics.dropped shouldBe RETAINED.toLong()
    metrics.received shouldBe metrics.settled
    observer.only<BusObservation.Dropped>().map { dropped -> dropped.reason } shouldContainOnly listOf(reason)
}

class EarlyEndTest : FunSpec({
    context("a consumer that starts from the retained envelopes").config(coroutineTestScope = true) {
        test("drops them when it is detached before its workers ran") {
            val observer = RecordingObserver()
            val bus = retaining(this, observer)
            val consumer = bus[Topics.devices].attach(INDEXER) {
                start = StartPosition.Retained
                handle { }
            }

            consumer.detach()
            testScheduler.runCurrent()

            consumer.shouldHaveDroppedEverything(observer, DropReason.Detached)
        }

        test("drops them when its owner had ended already") {
            val observer = RecordingObserver()
            val bus = retaining(this, observer)
            val ended = Job().apply { complete() }

            val consumption = bus[Topics.devices].consume(INDEXER, owner = CoroutineScope(ended)) {
                start = StartPosition.Retained
                handle { }
            }
            testScheduler.runCurrent()

            consumption.getOrThrow().shouldHaveDroppedEverything(observer, DropReason.Detached)
        }

        test("drops them when the bus closes before its workers ran") {
            val observer = RecordingObserver()
            val bus = retaining(this, observer)
            val consumer = bus[Topics.devices].attach(INDEXER) {
                start = StartPosition.Retained
                handle { }
            }

            bus.close()

            consumer.shouldHaveDroppedEverything(observer, DropReason.Closed)
        }
    }

    context("a drain of a consumer whose caller is cancelled").config(coroutineTestScope = true) {
        test("abandons what is left, detaches the consumer and settles every envelope") {
            val bus = bus { topic(Topics.devices) }
            val gate = CompletableDeferred<Unit>()
            val consumer = bus[Topics.devices].attach(INDEXER) { handle { gate.await() } }
            listOf("r1", "r2", "r3").forEach { id -> bus[Topics.devices].send(DeviceEvent.Registered(id)) }
            testScheduler.runCurrent()

            val draining = backgroundScope.launch { consumer.drain(1.minutes) }
            testScheduler.runCurrent()
            draining.cancel()
            testScheduler.runCurrent()
            bus.close()

            consumer.state.value shouldBe ConsumerState.Detached
            consumer.metrics.received shouldBe consumer.metrics.settled
        }
    }

    context("consume interceptors").config(coroutineTestScope = true) {
        test("are bound by the handling timeout of the consumer") {
            val observer = RecordingObserver()
            val bus = bus {
                observe(observer)
                intercept { _, _, _ -> awaitCancellation() }
                topic(Topics.devices)
            }
            val consumer = bus[Topics.devices].attach(INDEXER) {
                handlingTimeout = 1.seconds
                onFailure = FailurePolicy.Skip
                handle { }
            }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            settle()

            consumer.metrics.skipped shouldBe 1
            val failed = observer.only<BusObservation.Failed>().single()
            failed.cause.shouldBeInstanceOf<HandlingTimeoutException>()
        }

        test("cannot proceed once they returned") {
            val late = mutableListOf<suspend () -> Unit>()
            val handled = mutableListOf<DeviceEvent>()
            val bus = bus {
                intercept { _, _, proceed -> late += proceed }
                topic(Topics.devices)
            }
            val consumer = bus[Topics.devices].attach(INDEXER) { handle { envelope -> handled += envelope.payload } }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            settle()
            val proceed = late.single()

            shouldThrow<IllegalStateException> { proceed() }
            handled.shouldBeEmpty()
            consumer.metrics.filtered shouldBe 1
        }
    }
})
