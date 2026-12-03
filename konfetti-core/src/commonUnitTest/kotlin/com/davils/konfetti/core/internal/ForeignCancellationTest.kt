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

package com.davils.konfetti.core.internal

import com.davils.konfetti.core.EventBus
import com.davils.konfetti.core.bus.Entropy
import com.davils.konfetti.core.consume.Consumer
import com.davils.konfetti.core.consume.ConsumerState
import com.davils.konfetti.core.failure.exponential
import com.davils.konfetti.core.failure.retry
import com.davils.konfetti.core.fixture.AuditEvent
import com.davils.konfetti.core.fixture.DeviceEvent
import com.davils.konfetti.core.fixture.INDEXER
import com.davils.konfetti.core.fixture.RecordingLogger
import com.davils.konfetti.core.fixture.Topics
import com.davils.konfetti.core.fixture.attach
import com.davils.konfetti.core.fixture.devices
import com.davils.konfetti.core.fixture.send
import com.davils.konfetti.core.fixture.settle
import com.davils.konfetti.core.header.HeaderCodec
import com.davils.konfetti.core.header.HeaderKey
import com.davils.konfetti.core.header.HeaderName
import com.davils.konfetti.core.header.headersOf
import com.davils.konfetti.core.lifecycle.DrainResult
import com.davils.konfetti.core.observe.BusObservation
import com.davils.konfetti.core.observe.BusObserver
import com.davils.konfetti.core.publish.Emitter
import com.davils.konfetti.core.publish.PublishResult
import com.davils.konfetti.core.publish.Rejection
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

private const val EVENTS: Int = 5
private const val FOREIGN: String = "a cancellation that is not the caller's"

private val cancelling = HeaderKey(
    name = HeaderName("cancelling"),
    codec = object : HeaderCodec<String> {
        override fun encode(value: String): String = value

        override fun decode(text: String): String = throw CancellationException(FOREIGN)
    },
)

private suspend fun EventBus.sendAll(): Unit = repeat(EVENTS) { index ->
    get(Topics.devices).send(DeviceEvent.Registered("r$index"))
}

private suspend fun EventBus.shouldStayWhole(consumer: Consumer) {
    consumer.metrics.delivered shouldBe EVENTS.toLong()
    consumer.metrics.dropped shouldBe 0
    consumer.metrics.received shouldBe consumer.metrics.settled
    consumer.state.value shouldBe ConsumerState.Running
    drain(1.seconds) shouldBe DrainResult.Completed
    abort() shouldBe false
}

class ForeignCancellationTest : FunSpec({
    context("a callback that throws a cancellation which is not its caller's").config(coroutineTestScope = true) {
        test("in an observer counts as a failure and leaves every envelope accounted for") {
            val bus = devices { observe { throw CancellationException(FOREIGN) } }
            val consumer = bus[Topics.devices].attach(INDEXER) {
                mailboxCapacity = 1
                handle { }
            }

            bus.sendAll()
            settle()

            (bus.snapshot().observerFailures > 0) shouldBe true
            bus.shouldStayWhole(consumer)
        }

        test("in isObserving counts as a failure and leaves every envelope accounted for") {
            val bus = devices {
                observe(
                    object : BusObserver {
                        override val isObserving: Boolean get() = throw CancellationException(FOREIGN)

                        override fun observe(observation: BusObservation) = Unit
                    },
                )
            }
            val consumer = bus[Topics.devices].attach(INDEXER) { handle { } }

            bus.sendAll()
            settle()

            (bus.snapshot().observerFailures > 0) shouldBe true
            bus.shouldStayWhole(consumer)
        }

        test("in the logger counts as a logging failure and leaves every envelope accounted for") {
            val logger = RecordingLogger { CancellationException(FOREIGN) }
            val bus = devices { logging { this.logger = logger } }
            val consumer = bus[Topics.devices].attach(INDEXER) {
                mailboxCapacity = 1
                handle { }
            }

            bus.sendAll()
            settle()

            (bus.snapshot().loggingFailures > 0) shouldBe true
            bus.shouldStayWhole(consumer)
        }

        test("in the entropy gives no jitter and keeps the worker alive") {
            val bus = devices { entropy = Entropy { throw CancellationException(FOREIGN) } }
            val consumer = bus[Topics.devices].attach(INDEXER) {
                onFailure = retry(attempts = 2, backoff = exponential(1.seconds, 1.seconds, jitter = true))
                handle { error("fails") }
            }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            settle()

            consumer.metrics.retried shouldBe 1
            consumer.metrics.deadLettered shouldBe 1
            consumer.state.value shouldBe ConsumerState.Running
        }

        test("in a publish interceptor publishes with the headers it had") {
            val bus = devices { enrich { throw CancellationException(FOREIGN) } }

            val result = bus[Topics.devices].publish(DeviceEvent.Registered("r1"))

            result.shouldBeInstanceOf<PublishResult.Published<DeviceEvent>>()
            bus.snapshot().interceptorFailures shouldBe 1
        }

        test("in orderBy rejects the publication as one without a valid ordering key") {
            val bus = devices { topic(Topics.audits) { orderBy { throw CancellationException(FOREIGN) } } }

            val result = bus[Topics.audits].publish(AuditEvent("a"))

            result.shouldBeInstanceOf<PublishResult.Rejected>().reason shouldBe Rejection.InvalidOrderingKey
        }

        test("in a codec reads no value") {
            val headers = headersOf(cancelling("value"))

            headers[cancelling].shouldBeNull()
        }

        test("in the builder of an emitter publishes nothing and counts the event") {
            val bus = devices()
            bus[Topics.devices].attach(INDEXER) { handle { } }
            val emitter = Emitter(bus, Topics.devices)

            emitter.emit { throw CancellationException(FOREIGN) } shouldBe false
            emitter.rejected shouldBe 1
        }
    }
})
