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

package com.davils.konfetti.core.bus

import com.davils.konfetti.core.consume.Consumption
import com.davils.konfetti.core.error.EventViolationCodes
import com.davils.konfetti.core.failure.exponential
import com.davils.konfetti.core.failure.fixed
import com.davils.konfetti.core.failure.retry
import com.davils.konfetti.core.fixture.INDEXER
import com.davils.konfetti.core.fixture.Topics
import com.davils.konfetti.core.fixture.bus
import com.davils.konfetti.core.fixture.devices
import com.davils.konfetti.core.limit.BusLimits
import com.davils.konfetti.core.limit.busLimits
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.first
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val TOO_LARGE_BUFFER: Int = 1_048_577
private const val TOO_MUCH_RETENTION: Int = 65_537
private const val TOO_MANY_ATTEMPTS: Int = 101
private const val SMALL_MAILBOX: Int = 8

class EventBusLimitsTest : FunSpec({
    context("upper limits").config(coroutineTestScope = true) {
        test("refuse a buffer and a dead letter retention beyond what the bus carries") {
            val failure = shouldThrow<ValidationException> {
                bus {
                    deadLetterRetention = TOO_MUCH_RETENTION
                    topic(Topics.devices) { bufferCapacity = TOO_LARGE_BUFFER }
                }
            }

            failure.report.errors.map { violation -> violation.code } shouldContainExactly listOf(
                EventViolationCodes.INVALID_BUFFER,
                EventViolationCodes.INVALID_RETENTION,
            )
        }

        test("report a topic beyond the hard limits once, not again against the limits of the bus") {
            val failure = shouldThrow<ValidationException> {
                bus {
                    topic(Topics.devices) {
                        partitions = BusLimits.HARD_PARTITIONS + 1
                        bufferCapacity = BusLimits.HARD_BUFFER_CAPACITY + 1
                        retain = BusLimits.HARD_RETAIN + 1
                    }
                }
            }

            val codes = failure.report.errors.map { violation -> violation.code }
            codes.count { code -> code == EventViolationCodes.INVALID_PARTITIONS } shouldBe 1
            codes.count { code -> code == EventViolationCodes.INVALID_BUFFER } shouldBe 1
            codes.count { code -> code == EventViolationCodes.INVALID_RETENTION } shouldBe 1
        }

        test("refuse a mailbox, a retry and a growth factor beyond what a consumer can use") {
            val consumption = devices()[Topics.devices].consume(INDEXER) {
                mailboxCapacity = TOO_LARGE_BUFFER
                onFailure = retry(
                    attempts = TOO_MANY_ATTEMPTS,
                    backoff = exponential(initial = 1.seconds, max = 1.seconds, factor = Double.POSITIVE_INFINITY),
                )
                handle { }
            }

            val invalid = consumption.shouldBeInstanceOf<Consumption.Invalid>()
            invalid.report.errors.map { violation -> violation.code } shouldContainExactly listOf(
                EventViolationCodes.INVALID_MAILBOX,
                EventViolationCodes.INVALID_RETRY,
                EventViolationCodes.INVALID_BACKOFF,
            )
        }
    }

    context("consumer defaults").config(coroutineTestScope = true) {
        test("refuse a mailbox, a stall, a timeout and a retry beyond what a consumer can use") {
            val failure = shouldThrow<ValidationException> {
                bus {
                    consumerDefaults {
                        mailboxCapacity = 0
                        maximumStall = Duration.ZERO
                        handlingTimeout = (-1).seconds
                        onFailure = retry(attempts = TOO_MANY_ATTEMPTS, backoff = fixed(1.seconds))
                    }
                }
            }

            failure.report.errors.map { violation -> violation.code } shouldContainExactly listOf(
                EventViolationCodes.INVALID_MAILBOX,
                EventViolationCodes.INVALID_STALL,
                EventViolationCodes.INVALID_TIMEOUT,
                EventViolationCodes.INVALID_RETRY,
            )
        }

        test("are checked against the limits of the bus") {
            val failure = shouldThrow<ValidationException> {
                bus {
                    limits = busLimits {
                        maximumMailboxCapacity = SMALL_MAILBOX
                        maximumHandlingTimeout = 1.seconds
                    }
                    consumerDefaults {
                        mailboxCapacity = SMALL_MAILBOX + 1
                        handlingTimeout = 2.seconds
                    }
                }
            }

            failure.report.errors.map { violation -> violation.code } shouldContainExactly
                listOf(EventViolationCodes.INVALID_MAILBOX, EventViolationCodes.INVALID_TIMEOUT)
        }

        test("reach every consumer when they keep the limits") {
            val bus = devices {
                limits = busLimits { maximumMailboxCapacity = SMALL_MAILBOX }
                consumerDefaults { mailboxCapacity = SMALL_MAILBOX }
            }

            bus[Topics.devices].consume(INDEXER) { handle { } }.shouldBeInstanceOf<Consumption.Attached>()
        }

        test("leave a limit below the initial mailbox capacity to the consumers") {
            val topic = devices { limits = busLimits { maximumMailboxCapacity = SMALL_MAILBOX } }[Topics.devices]

            val inherited = topic.consume(INDEXER) { handle { } }
            val declared = topic.consume(INDEXER) {
                mailboxCapacity = SMALL_MAILBOX
                handle { }
            }

            val invalid = inherited.shouldBeInstanceOf<Consumption.Invalid>()
            invalid.report.errors.map { violation -> violation.code } shouldContainExactly
                listOf(EventViolationCodes.INVALID_MAILBOX)
            declared.shouldBeInstanceOf<Consumption.Attached>()
            shouldThrow<IllegalArgumentException> { topic.events().first() }
        }
    }
})
