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

package com.davils.konfetti.core.internal.log

import com.davils.konfetti.core.consume.ConsumerName
import com.davils.konfetti.core.fixture.DisabledLogger
import com.davils.konfetti.core.fixture.Ping
import com.davils.konfetti.core.log.BusLoggingBuilder
import com.davils.konfetti.core.observe.DropReason
import com.davils.konfetti.testing.testEnvelope
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L
private const val EVENTS_PER_CALL: Long = 5

class LoggingCostTest : FunSpec({
    test("a disabled level costs a level check and allocates nothing on the hot path") {
        val checks = AtomicLong()
        val builder = BusLoggingBuilder()
        builder.logger = DisabledLogger(checks)
        val logs = BusLogs(builder.build())
        val envelope = testEnvelope(Ping(1))
        val consumer = ConsumerName("bench.consumer")
        val cause = IllegalStateException("failed")
        val tick = 1.milliseconds
        val run = { calls: Int ->
            repeat(calls) { attempt ->
                logs.publish.published(envelope)
                logs.delivery.delivered(envelope = envelope, consumer = consumer, attempt = attempt, duration = tick)
                logs.delivery.failed(envelope = envelope, consumer = consumer, attempt = attempt, cause = cause)
                logs.delivery.retrying(envelope = envelope, consumer = consumer, attempt = attempt, delay = tick)
                logs.delivery.dropped(envelope, consumer, DropReason.Overflow)
            }
        }
        val bean = ManagementFactory.getThreadMXBean() as AllocationBean
        val thread = Thread.currentThread().threadId()
        run(WARM_UP)
        checks.set(0)

        val before = bean.getThreadAllocatedBytes(thread)
        run(CALLS)
        val allocated = bean.getThreadAllocatedBytes(thread) - before

        checks.get() shouldBe CALLS * EVENTS_PER_CALL
        allocated shouldBeLessThan BUDGET_BYTES
    }
})
