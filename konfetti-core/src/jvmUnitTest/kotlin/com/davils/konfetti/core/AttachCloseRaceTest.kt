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

package com.davils.konfetti.core

import com.davils.konfetti.core.consume.Consumer
import com.davils.konfetti.core.consume.ConsumerState
import com.davils.konfetti.core.consume.Consumption
import com.davils.konfetti.core.consume.StartPosition
import com.davils.konfetti.core.fixture.Reading
import com.davils.konfetti.core.fixture.Readings
import com.davils.konfetti.core.fixture.onThreads
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

private const val ROUNDS: Int = 100
private const val RETAINED: Int = 4
private const val ATTACHERS: Int = 16
private const val PUBLICATIONS: Int = 2_000

class AttachCloseRaceTest : FunSpec({
    test("never leaves a consumer running or an envelope unsettled when it attaches while the bus closes") {
        onThreads { dispatcher ->
            repeat(ROUNDS) {
                val scope = CoroutineScope(SupervisorJob() + dispatcher)
                val bus = eventBus(scope) { topic(Readings.topic) { retain = RETAINED } }
                repeat(RETAINED) { sequence -> bus[Readings.topic].publish(Reading("sensor", sequence)) }
                val attached = ConcurrentLinkedQueue<Consumer>()

                coroutineScope {
                    repeat(ATTACHERS) { index ->
                        launch(dispatcher) {
                            val consumption = bus[Readings.topic].consume("telemetry.c$index") {
                                start = StartPosition.Retained
                                handle { yield() }
                            }
                            if (consumption is Consumption.Attached) attached += consumption.getOrThrow()
                        }
                    }
                    launch(dispatcher) {
                        yield()
                        bus.close()
                    }
                }
                bus.close()
                scope.cancel()

                attached.forEach { consumer ->
                    val metrics = consumer.metrics
                    withClue("state of ${consumer.name}") { consumer.state.value shouldNotBe ConsumerState.Running }
                    withClue("identity of ${consumer.name}: $metrics") { metrics.settled shouldBe metrics.received }
                }
            }
        }
    }

    test("never counts an envelope dispatched or dropped before it counts it published") {
        onThreads { dispatcher ->
            repeat(ROUNDS) {
                val scope = CoroutineScope(SupervisorJob() + dispatcher)
                val bus = eventBus(scope) { topic(Readings.topic) }
                bus[Readings.topic].consume("telemetry.indexer") { handle { } }.getOrThrow()
                val isOrdered = AtomicBoolean(true)

                coroutineScope {
                    launch(dispatcher) {
                        repeat(PUBLICATIONS) { sequence -> bus[Readings.topic].publish(Reading("sensor", sequence)) }
                    }
                    launch(dispatcher) {
                        repeat(PUBLICATIONS) {
                            val metrics = bus[Readings.topic].metrics
                            if (metrics.dispatched + metrics.dropped > metrics.published) isOrdered.set(false)
                            yield()
                        }
                    }
                }
                bus.close()
                scope.cancel()

                isOrdered.get().shouldBeTrue()
            }
        }
    }
})
