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

import com.davils.konfetti.core.TopicKey
import com.davils.konfetti.core.consume.OverflowPolicy
import com.davils.konfetti.core.eventBus
import com.davils.konfetti.core.failure.FailurePolicy
import com.davils.konfetti.core.failure.fixed
import com.davils.konfetti.core.failure.retry
import com.davils.konfetti.core.fixture.AuditEvent
import com.davils.konfetti.core.fixture.Broken
import com.davils.konfetti.core.fixture.DeviceEvent
import com.davils.konfetti.core.fixture.INDEXER
import com.davils.konfetti.core.fixture.RecordingLogger
import com.davils.konfetti.core.fixture.Topics
import com.davils.konfetti.core.fixture.attach
import com.davils.konfetti.core.fixture.devices
import com.davils.konfetti.core.fixture.send
import com.davils.konfetti.core.fixture.settle
import com.davils.konfetti.core.fixture.text
import com.davils.konfetti.core.header.HeaderKey
import com.davils.konfetti.core.header.headersOf
import com.davils.konfetti.core.publish.Attribution
import com.davils.konfetti.core.publish.PublishResult
import com.davils.konfetti.testing.EventRecorder
import com.davils.kore.core.principal.Principal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.record.LogValue
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.coroutines.backgroundScope
import io.kotest.engine.coroutines.testScheduler
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private const val PUBLISHED: String = "Published an envelope"
private const val DELIVERED: String = "Delivered an envelope"
private const val FAILED: String = "An attempt to handle an envelope failed"
private const val DROPPED: String = "Dropped an envelope"
private const val KHECK: String = "kheck.logging"
private const val BROKEN: String = "broken"
private const val CONSUMERS: String = "konfetti.consumers"
private const val TOPIC: String = "messaging.destination.name"
private const val CONSUMER: String = "messaging.consumer.group.name"
private const val TRACE: String = "trace-id"
private const val ALICE_KEY: String = "alice"
private const val HEADERS: String = "konfetti.headers"

class BusLoggingTest : FunSpec({
    context("the life of an envelope").config(coroutineTestScope = true) {
        test("is logged at the levels and under the loggers an operator acts on") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            val recorder = EventRecorder<DeviceEvent>()
            bus[Topics.devices].attach(INDEXER) { handle(recorder::record) }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            recorder.awaitCount(1)
            bus.drain(1.hours)

            logger.lines shouldContainAll listOf(
                "Info konfetti.topics: A topic was declared",
                "Info $CONSUMERS: A consumer was attached",
                "Debug konfetti.publish: $PUBLISHED",
                "Debug konfetti.delivery: $DELIVERED",
                "Info konfetti.lifecycle: The bus changed its state",
                "Info konfetti.lifecycle: The bus drained every topic",
                "Info $CONSUMERS: A consumer was detached",
            )
        }

        test("carries the ids, the topic, the consumer and the type of the payload, never the payload") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            val recorder = EventRecorder<DeviceEvent>()
            bus[Topics.devices].attach(INDEXER) { handle(recorder::record) }

            val envelope = bus[Topics.devices].send(DeviceEvent.Registered("secret-device"))
            recorder.awaitCount(1)

            val delivered = logger.single(DELIVERED)
            delivered.text(TOPIC) shouldBe Topics.devices.name.value
            delivered.text("messaging.message.id") shouldBe envelope.id.toString()
            delivered.text("messaging.message.conversation_id") shouldBe envelope.correlationId.toString()
            delivered.text(CONSUMER) shouldBe INDEXER
            delivered.text("konfetti.event_type") shouldBe "Registered"
            delivered.fields["konfetti.attempt"] shouldBe LogValue.Integer(1)
            delivered.fields["konfetti.occurred_at"] shouldBe LogValue.Timestamp(envelope.occurredAt)
            delivered.fields["konfetti.duration"].shouldBeInstanceOf<LogValue.Elapsed>()
            logger.records.flatMap { record -> record.fields.values } shouldNotContain LogValue.Text("secret-device")
        }

        test("shows header names, but neither ordering keys nor principals by default") {
            val logger = RecordingLogger()
            val trace = HeaderKey.text(TRACE)
            val bus = devices {
                logging { this.logger = logger }
                topic(Topics.audits) { orderBy { event -> event.text } }
            }

            bus[Topics.audits].publish(
                AuditEvent(ALICE_KEY),
                headersOf(trace("t-1")),
                attribution = Attribution.forPrincipal(Principal("bob")),
            )

            val published = logger.single(PUBLISHED)
            published.fields[HEADERS] shouldBe LogValue.Items(listOf(LogValue.Text(TRACE)))
            published.fields["konfetti.ordering_key"].shouldBeNull()
            published.fields["konfetti.principal"].shouldBeNull()
        }

        test("shows ordering keys, principals and header values on request, sensitive values only as secrets") {
            val logger = RecordingLogger()
            val trace = HeaderKey.text(TRACE)
            val token = HeaderKey.text("api-token", sensitive = true)
            val bus = devices {
                logging {
                    this.logger = logger
                    areOrderingKeysLogged = true
                    arePrincipalsLogged = true
                    headers = HeaderLogging.Values
                }
                topic(Topics.audits) { orderBy { event -> event.text } }
            }

            bus[Topics.audits].publish(
                AuditEvent(ALICE_KEY),
                headersOf(trace("t-1"), token("hunter2")),
                attribution = Attribution.forPrincipal(Principal("bob")),
            )

            val published = logger.single(PUBLISHED)
            published.text("konfetti.ordering_key") shouldBe ALICE_KEY
            published.text("konfetti.principal") shouldBe "bob"
            published.fields[HEADERS] shouldBe LogValue.Entries(
                mapOf("api-token" to LogValue.Secret, TRACE to LogValue.Text("t-1")),
            )
        }

        test("shows no headers when asked for none") {
            val logger = RecordingLogger()
            val bus = devices {
                logging {
                    this.logger = logger
                    headers = HeaderLogging.None
                }
            }

            bus[Topics.devices].publish(DeviceEvent.Registered("r1"), headersOf(HeaderKey.text(TRACE)("t-1")))

            logger.single(PUBLISHED).fields[HEADERS].shouldBeNull()
        }
    }

    context("failures").config(coroutineTestScope = true) {
        test("are shown by type only by default") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            bus[Topics.devices].attach(INDEXER) {
                onFailure = retry(attempts = 2, backoff = fixed(1.seconds))
                handle { throw Broken("password=hunter2") }
            }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            settle()

            val failed = logger.of(FAILED)
            failed.map { record -> record.level } shouldBe listOf(LogLevel.Warn, LogLevel.Warn)
            failed.first().text("konfetti.failure.type") shouldBe "Broken"
            failed.first().cause.shouldBeNull()
            logger.single("Retrying an envelope").level shouldBe LogLevel.Info
            logger.single("Moved an envelope to the dead letters").fields["konfetti.attempts"] shouldBe
                LogValue.Integer(2)
        }

        test("carry the failure itself when asked for in full") {
            val logger = RecordingLogger()
            val bus = devices {
                logging {
                    this.logger = logger
                    failures = FailureLogging.Full
                }
            }
            bus[Topics.devices].attach(INDEXER) {
                onFailure = FailurePolicy.Skip
                handle { throw Broken(BROKEN) }
            }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            settle()

            logger.single(FAILED).cause.shouldBeInstanceOf<Broken>()
            logger.single("Skipped an envelope").level shouldBe LogLevel.Warn
        }

        test("that stop a consumer are errors") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            bus[Topics.devices].attach(INDEXER) {
                onFailure = FailurePolicy.Stop
                handle { throw Broken(BROKEN) }
            }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            settle()

            val stopped = logger.single("A consumer stopped after a failure")
            stopped.level shouldBe LogLevel.Error
            stopped.logger shouldBe CONSUMERS
            stopped.text("konfetti.failure.type") shouldBe "Broken"
        }
    }

    context("drops").config(coroutineTestScope = true) {
        test("of a consumer that falls behind are warnings with their reason") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            val gate = CompletableDeferred<Unit>()
            bus[Topics.devices].attach(INDEXER) {
                mailboxCapacity = 1
                overflow = OverflowPolicy.DropLatest
                handle { gate.await() }
            }

            listOf("r1", "r2", "r3").forEach { id ->
                bus[Topics.devices].send(DeviceEvent.Registered(id))
                testScheduler.runCurrent()
            }

            val dropped = logger.single(DROPPED)
            dropped.level shouldBe LogLevel.Warn
            dropped.text("konfetti.drop_reason") shouldBe "Overflow"
            dropped.text(CONSUMER) shouldBe INDEXER
            gate.complete(Unit)
        }

        test("of a closing bus are notes, and the close reports its loss as a warning") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            bus[Topics.devices].send(DeviceEvent.Registered("r1"))

            bus.close()

            val dropped = logger.single(DROPPED)
            dropped.level shouldBe LogLevel.Info
            dropped.text("konfetti.drop_reason") shouldBe "Closed"
            dropped.fields[CONSUMER].shouldBeNull()
            val closed = logger.single("The bus closed and dropped envelopes")
            closed.level shouldBe LogLevel.Warn
            closed.fields["konfetti.dropped"] shouldBe LogValue.Integer(1)
        }
    }

    context("the lifecycle").config(coroutineTestScope = true) {
        test("warns when a drain times out") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            bus[Topics.devices].attach(INDEXER) { handle { awaitCancellation() } }
            bus[Topics.devices].send(DeviceEvent.Registered("r1"))

            bus.drain(1.seconds)

            val timedOut = logger.single("A drain of the bus timed out and abandoned envelopes")
            timedOut.level shouldBe LogLevel.Warn
            timedOut.fields["konfetti.abandoned"] shouldBe LogValue.Integer(1)
        }

        test("notes a quiet close and warns when the bus is aborted") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }

            bus.abort() shouldBe true
            bus.abort() shouldBe false
            bus.close()

            logger.single("The bus was aborted").level shouldBe LogLevel.Warn
            logger.of("The bus closed").shouldBeEmpty()
        }

        test("notes a close without loss") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }

            bus.close()

            logger.single("The bus closed").fields["konfetti.dropped"] shouldBe LogValue.Integer(0)
        }
    }

    context("the level of the logger").config(coroutineTestScope = true) {
        test("keeps everything below it out of the log") {
            val logger = RecordingLogger(threshold = LogLevel.Error)
            val bus = devices { logging { this.logger = logger } }
            val recorder = EventRecorder<DeviceEvent>()
            bus[Topics.devices].attach(INDEXER) { handle(recorder::record) }

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            recorder.awaitCount(1)
            bus.drain(1.hours)

            logger.records.shouldBeEmpty()
        }

        test("Off keeps the bus silent, as does a bus without logging") {
            val logger = RecordingLogger(threshold = LogLevel.Off)
            val bus = devices { logging { this.logger = logger } }
            val quiet = devices()

            bus[Topics.devices].send(DeviceEvent.Registered("r1"))
            quiet[Topics.devices].send(DeviceEvent.Registered("r1"))
            bus.close()

            logger.records.shouldBeEmpty()
            quiet.snapshot().loggingFailures shouldBe 0
        }
    }

    context("silenced topics").config(coroutineTestScope = true) {
        test("are never logged, and the telemetry of kheck is silenced by default") {
            val logger = RecordingLogger()
            val kheck = TopicKey<AuditEvent>(KHECK)
            val bus = devices {
                logging {
                    this.logger = logger
                    silence(Topics.audits)
                }
                topic(Topics.audits)
                topic(kheck)
            }

            bus[Topics.audits].publish(AuditEvent("a"))
            bus[kheck].publish(AuditEvent("k"))
            bus[Topics.devices].publish(DeviceEvent.Registered("r1"))

            logger.of(PUBLISHED).map { record -> record.text(TOPIC) } shouldBe
                listOf(Topics.devices.name.value)
        }

        test("keep their declarations, consumers and failing observers out of the log") {
            val logger = RecordingLogger()
            val bus = devices {
                logging {
                    this.logger = logger
                    silence(Topics.audits)
                }
                observe { error("broken observer") }
                topic(Topics.audits)
            }
            val consumer = bus[Topics.audits].attach(INDEXER) {
                onFailure = FailurePolicy.Stop
                handle { throw Broken(BROKEN) }
            }

            bus[Topics.audits].publish(AuditEvent("a"))
            settle()
            consumer.detach()

            logger.records.map { record -> record.text(TOPIC) } shouldNotContain Topics.audits.name.value
        }

        test("can be logged again") {
            val logger = RecordingLogger()
            val kheck = TopicKey<AuditEvent>(KHECK)
            val bus = devices {
                logging {
                    this.logger = logger
                    unsilence(KHECK)
                }
                topic(kheck)
            }

            bus[kheck].publish(AuditEvent("k")).shouldBeInstanceOf<PublishResult.Published<AuditEvent>>()

            logger.single(PUBLISHED).text(TOPIC) shouldBe KHECK
        }

        test("keep their rejected publications out of the log") {
            val logger = RecordingLogger()
            val bus = devices { logging { this.logger = logger } }
            val quiet = devices {
                logging {
                    this.logger = logger
                    silence(Topics.devices.name.value)
                }
            }
            bus.close()
            quiet.close()

            bus[Topics.devices].publish(DeviceEvent.Registered("r1"))
            quiet[Topics.devices].publish(DeviceEvent.Registered("r1"))

            val rejected = logger.single("Rejected a publication")
            rejected.level shouldBe LogLevel.Warn
            rejected.text("konfetti.rejection") shouldBe "Closed"
        }
    }

    context("the entropy of the bus").config(coroutineTestScope = true) {
        test("draws a warning when it is not the secure default") {
            val logger = RecordingLogger()
            devices { logging { this.logger = logger } }

            logger.single("The bus does not use the secure entropy of the platform").level shouldBe LogLevel.Warn
        }

        test("draws nothing when it is the secure default") {
            val logger = RecordingLogger()
            eventBus(backgroundScope) { logging { this.logger = logger } }

            logger.of("The bus does not use the secure entropy of the platform").shouldBeEmpty()
        }
    }

    context("the settings").config(coroutineTestScope = true) {
        test("default to a logger that writes nothing") {
            BusLogging.Default.logger shouldBe Logger.None
            BusLogging.Default.headers shouldBe HeaderLogging.Names
            BusLogging.Default.failures shouldBe FailureLogging.Type
            BusLogging.Default.silenced shouldBe setOf(KHECK)
        }
    }
})
