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

import com.davils.konfetti.core.Envelope
import com.davils.konfetti.core.Event
import com.davils.konfetti.core.consume.ConsumerName
import com.davils.konfetti.core.observe.DropReason
import com.davils.kore.kheck.LogLevel
import kotlin.time.Duration

private const val DELIVERED: String = "Delivered an envelope"
private const val FILTERED: String = "Filtered an envelope"
private const val FAILED: String = "An attempt to handle an envelope failed"
private const val RETRYING: String = "Retrying an envelope"
private const val SKIPPED: String = "Skipped an envelope"
private const val DEAD_LETTERED: String = "Moved an envelope to the dead letters"
private const val DROPPED: String = "Dropped an envelope"

internal class DeliveryLog(private val writer: LogWriter) {
    private val delivery = writer.child("delivery")

    fun delivered(envelope: Envelope<Event>, consumer: ConsumerName, attempt: Int, duration: Duration) {
        writer.writeAbout(envelope.topic, delivery, LogLevel.Debug) {
            envelope(envelope, writer.settings)
            consumer(consumer)
            field(name = ATTEMPT_KEY, value = attempt)
            duration(name = DURATION_KEY, value = duration)
            DELIVERED
        }
    }

    fun filtered(envelope: Envelope<Event>, consumer: ConsumerName) {
        writer.writeAbout(envelope.topic, delivery, LogLevel.Debug) {
            envelope(envelope, writer.settings)
            consumer(consumer)
            FILTERED
        }
    }

    fun failed(envelope: Envelope<Event>, consumer: ConsumerName, attempt: Int, cause: Throwable) {
        writer.writeAbout(envelope.topic, delivery, LogLevel.Warn) {
            envelope(envelope, writer.settings)
            consumer(consumer)
            field(name = ATTEMPT_KEY, value = attempt)
            failure(cause, writer.settings)
            FAILED
        }
    }

    fun retrying(envelope: Envelope<Event>, consumer: ConsumerName, attempt: Int, delay: Duration) {
        writer.writeAbout(envelope.topic, delivery, LogLevel.Info) {
            envelope(envelope, writer.settings)
            consumer(consumer)
            field(name = ATTEMPT_KEY, value = attempt)
            duration(name = DELAY_KEY, value = delay)
            RETRYING
        }
    }

    fun skipped(envelope: Envelope<Event>, consumer: ConsumerName, attempts: Int) {
        writer.writeAbout(envelope.topic, delivery, LogLevel.Warn) {
            envelope(envelope, writer.settings)
            consumer(consumer)
            field(name = ATTEMPTS_KEY, value = attempts)
            SKIPPED
        }
    }

    fun deadLettered(envelope: Envelope<Event>, consumer: ConsumerName, attempts: Int) {
        writer.writeAbout(envelope.topic, delivery, LogLevel.Warn) {
            envelope(envelope, writer.settings)
            consumer(consumer)
            field(name = ATTEMPTS_KEY, value = attempts)
            DEAD_LETTERED
        }
    }

    fun dropped(envelope: Envelope<Event>, consumer: ConsumerName?, reason: DropReason) {
        writer.writeAbout(envelope.topic, delivery, levelOf(reason)) {
            envelope(envelope, writer.settings)
            consumer?.let { name -> consumer(name) }
            field(name = DROP_REASON_KEY, value = reason.name)
            DROPPED
        }
    }

    private fun levelOf(reason: DropReason): LogLevel = when (reason) {
        DropReason.Detached, DropReason.Closed -> LogLevel.Info

        DropReason.Overflow,
        DropReason.Stalled,
        DropReason.Stopped,
        DropReason.Abandoned,
        DropReason.DeadLetterOverflow,
        -> LogLevel.Warn
    }
}
