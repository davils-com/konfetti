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

package com.davils.konfetti.core.log

import com.davils.konfetti.core.bus.Entropy
import com.davils.konfetti.core.error.EventViolationCodes
import com.davils.konfetti.core.failure.exponential
import com.davils.konfetti.core.failure.retry
import com.davils.konfetti.core.fixture.AuditEvent
import com.davils.konfetti.core.fixture.Broken
import com.davils.konfetti.core.fixture.DeviceEvent
import com.davils.konfetti.core.fixture.INDEXER
import com.davils.konfetti.core.fixture.RecordingLogger
import com.davils.konfetti.core.fixture.Topics
import com.davils.konfetti.core.fixture.attach
import com.davils.konfetti.core.fixture.bus
import com.davils.konfetti.core.fixture.checkValue
import com.davils.konfetti.core.fixture.devices
import com.davils.konfetti.core.fixture.send
import com.davils.konfetti.core.fixture.settle
import com.davils.konfetti.core.fixture.text
import com.davils.konfetti.core.header.HeaderKey
import com.davils.konfetti.core.header.headersOf
import com.davils.konfetti.core.limit.BusLimits
import com.davils.konfetti.testing.EventRecorder
import com.davils.konfetti.testing.testEventBus
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.LoggerName
import com.davils.kore.kheck.record.LogEvent
import com.davils.kore.kheck.record.LogValue
import com.davils.kore.testing.HostileFragments
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.coroutines.testScheduler
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private const val SECRET: String = "hunter2"
private const val HOOK_TYPE: String = "konfetti.hook.type"
private const val FAILURE_TYPE: String = "konfetti.failure.type"
private const val CHILDREN: Long = 6
private const val INSECURE_ENTROPY: String = "The bus does not use the secure entropy of the platform"
private const val THREE: Long = 3

private val throwingChildren = object : Logger {
    override val name: LoggerName get() = LoggerName("broken")

    override fun isEnabled(level: LogLevel): Boolean = true

    override fun emit(level: LogLevel, event: LogEvent): Unit = error("must not be called")

    override fun child(name: String): Logger = throw Broken("no children")
}

private fun settings(block: BusLoggingBuilder.() -> Unit): BusLogging {
    val builder = BusLoggingBuilder()
    builder.block()
    return builder.build()
}

class LoggingSafetyTest : FunSpec({
    context("a logger that throws").config(coroutineTestScope = true) {
        test("never disturbs publishing or delivery, and the bus counts its failures") {
            val logger = RecordingLogger { Broken("logger down") }
            val bus = devices { logging { this.logger = logger } }
            val recorder = EventRecorder<DeviceEvent>()
            val consumer = bus[Topics.devices].attach(INDEXER) { handle(recorder::record) }

            listOf("r1", "r2", "r3").forEach { id -> bus[Topics.devices].send(DeviceEvent.Registered(id)) }
            recorder.awaitCount(THREE.toInt())
            bus.drain(1.hours)

            val snapshot = bus.snapshot()
            (snapshot.loggingFailures > 0) shouldBe true
            val topic = snapshot.topics.first { metrics -> metrics.name == Topics.devices.name }
            topic.metrics.published shouldBe topic.metrics.dispatched + topic.metrics.dropped
            consumer.metrics.received shouldBe THREE
            consumer.metrics.received shouldBe consumer.metrics.settled
        }

        test("for its children leaves the bus without a log and counts each refusal") {
            val bus = devices { logging { logger = throwingChildren } }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))

            bus.snapshot().loggingFailures shouldBe CHILDREN
        }
    }

    context("foreign code that fails").config(coroutineTestScope = true) {
        test("is logged under hooks with the type of the hook") {
            val logger = RecordingLogger()
            val bus = devices {
                logging { this.logger = logger }
                observe { error("broken observer") }
                enrich { throw Broken("broken interceptor") }
            }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))

            val observer = logger.of("An observer of the bus failed").first()
            observer.level shouldBe LogLevel.Warn
            observer.logger shouldBe "konfetti.hooks"
            observer.text(FAILURE_TYPE) shouldBe "IllegalStateException"
            val interceptor = logger.single("A publish interceptor of the bus failed")
            interceptor.text(FAILURE_TYPE) shouldBe "Broken"
            interceptor.text("messaging.destination.name") shouldBe Topics.devices.name.value
            (interceptor.text(HOOK_TYPE) == null) shouldBe false
        }

        test("includes randomness that throws") {
            val logger = RecordingLogger()
            val bus = devices {
                logging { this.logger = logger }
                entropy = Entropy { throw Broken("no randomness") }
            }
            bus[Topics.devices].attach(INDEXER) {
                onFailure = retry(attempts = 2, backoff = exponential(1.seconds, 1.seconds, jitter = true))
                handle { error("fails") }
            }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            settle()

            val failed = logger.of("The entropy of the bus failed")
            (failed.size >= 2) shouldBe true
            failed.first().text(FAILURE_TYPE) shouldBe "Broken"
        }
    }

    context("the logging block").config(coroutineTestScope = true) {
        test("refuses invalid topic names to silence") {
            val failure = shouldThrow<ValidationException> {
                bus { logging { silence("not a topic name") } }
            }

            failure.report.errors.map { violation -> violation.code } shouldContainExactly
                listOf(EventViolationCodes.INVALID_NAME)
        }

        test("holds as many silenced topics as a bus may declare, not one more") {
            val names = (0 until BusLimits.HARD_TOPICS).map { index -> "silenced.t$index" }
            val atLimit = bus {
                logging {
                    unsilence("kheck.logging")
                    names.forEach { name -> silence(name) }
                }
            }
            atLimit.snapshot().loggingFailures shouldBe 0

            val failure = shouldThrow<ValidationException> {
                bus {
                    logging {
                        unsilence("kheck.logging")
                        names.forEach { name -> silence(name) }
                        silence("silenced.one-more")
                    }
                }
            }
            failure.report.errors.map { violation -> violation.code } shouldContainExactly
                listOf(EventViolationCodes.TOO_MANY_TOPICS)
        }

        test("is refused a second time") {
            val failure = shouldThrow<ValidationException> {
                bus {
                    logging { headers = HeaderLogging.None }
                    logging { headers = HeaderLogging.Values }
                }
            }

            failure.report.errors.map { violation -> violation.code } shouldContain ViolationCode.DUPLICATE
        }

        test("builds settings with value semantics") {
            val logger = RecordingLogger()
            val settings = settings { this.logger = logger }
            checkValue(
                value = settings,
                equal = settings { this.logger = logger },
                different = listOf(
                    settings {},
                    settings {
                        this.logger = logger
                        areOrderingKeysLogged = true
                    },
                    settings {
                        this.logger = logger
                        arePrincipalsLogged = true
                    },
                    settings {
                        this.logger = logger
                        headers = HeaderLogging.None
                    },
                    settings {
                        this.logger = logger
                        failures = FailureLogging.Full
                    },
                    settings {
                        this.logger = logger
                        silence(Topics.devices)
                    },
                ),
            )
            settings.toString() shouldContain "logger=konfetti"
        }
    }

    context("text from callers").config(coroutineTestScope = true) {
        test("reaches the log only as field values, never in a message, and payloads never at all") {
            val logger = RecordingLogger()
            val note = HeaderKey.text("note")
            val bus = devices {
                logging {
                    this.logger = logger
                    headers = HeaderLogging.Values
                }
                topic(Topics.audits)
            }

            HostileFragments.all.forEach { fragment ->
                bus[Topics.audits].publish(AuditEvent(SECRET), headersOf(note(fragment)))
            }
            settle()

            logger.messages.toSet() shouldBe setOf(INSECURE_ENTROPY, "A topic was declared", "Published an envelope")
            val values = logger.records.flatMap { record -> record.fields.values }
            values shouldNotContain LogValue.Text(SECRET)
            val shown = logger.of("Published an envelope").map { record -> record.fields["konfetti.headers"] }
            shown shouldContain LogValue.Entries(mapOf("note" to LogValue.Text(HostileFragments.all.first())))
        }
    }

    context("a bus that ends with its scope").config(coroutineTestScope = true) {
        test("warns that it closed") {
            val logger = RecordingLogger()
            val job = Job()
            testEventBus(CoroutineScope(job + StandardTestDispatcher(testScheduler))) {
                logging { this.logger = logger }
            }

            job.cancel()
            testScheduler.runCurrent()

            logger.single("The bus closed because its scope ended").level shouldBe LogLevel.Warn
        }
    }
})
