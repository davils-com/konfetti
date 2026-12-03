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
import com.davils.konfetti.core.fixture.AuditEvent
import com.davils.konfetti.core.fixture.Broken
import com.davils.konfetti.core.internal.EnvelopeRoute
import com.davils.konfetti.core.lifecycle.BusState
import com.davils.konfetti.core.observe.BusObservation
import com.davils.konfetti.core.observe.DropReason
import com.davils.konfetti.core.publish.Rejection
import com.davils.konfetti.core.topic.OrderingKey
import com.davils.konfetti.core.topic.TopicName
import com.davils.konfetti.testing.testEnvelope
import com.davils.kore.testing.HostileFragments
import com.davils.kore.testing.isSafeToShow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.seconds

private val audits = TopicName("audit.entries")
private val consumer = ConsumerName("audit.reader")
private val envelope = testEnvelope(AuditEvent("a")) { topic = audits }
private val failure = Broken("broken")

class ObservationTopicsTest : FunSpec({
    test("every observation names the topic it is about, except a change of the state of the bus") {
        val observations = listOf(
            BusObservation.TopicDeclared(audits),
            BusObservation.Published(envelope),
            BusObservation.Rejected(audits, Rejection.Overflow),
            BusObservation.Delivered(envelope = envelope, consumer = consumer, attempt = 1, duration = 1.seconds),
            BusObservation.Filtered(envelope, consumer),
            BusObservation.Failed(envelope = envelope, consumer = consumer, attempt = 1, cause = failure),
            BusObservation.Retrying(envelope = envelope, consumer = consumer, attempt = 2, delay = 1.seconds),
            BusObservation.Skipped(envelope, consumer, attempts = 1),
            BusObservation.DeadLettered(envelope, consumer, attempts = 1),
            BusObservation.Dropped(envelope, consumer, DropReason.Overflow),
            BusObservation.ConsumerAttached(audits, consumer),
            BusObservation.ConsumerStopped(audits, consumer, failure),
            BusObservation.ConsumerDetached(audits, consumer),
        )

        observations.map { observation -> observation.topicName }.distinct() shouldBe listOf(audits)
        BusObservation.StateChanged(BusState.Closed).topicName.shouldBeNull()
    }

    test("a route shows its key escaped, or that it has none") {
        HostileFragments.all.forEach { fragment ->
            val route = EnvelopeRoute(audits, OrderingKey("key$fragment"))
            isSafeToShow(route.toString()) shouldBe true
        }
        EnvelopeRoute(audits, orderingKey = null).toString() shouldContain "no key"
    }
})
