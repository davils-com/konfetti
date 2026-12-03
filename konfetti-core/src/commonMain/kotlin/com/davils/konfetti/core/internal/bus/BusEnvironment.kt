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

@file:OptIn(DavilsInternal::class)

package com.davils.konfetti.core.internal.bus

import com.davils.konfetti.core.consume.ConsumeInterceptor
import com.davils.konfetti.core.header.EventHeaders
import com.davils.konfetti.core.internal.delivery.ConsumerSettings
import com.davils.konfetti.core.internal.log.BusLogs
import com.davils.konfetti.core.internal.partition.SipKey
import com.davils.konfetti.core.internal.partition.TopicSettings
import com.davils.konfetti.core.internal.platform.stripedCounter
import com.davils.konfetti.core.limit.BusLimits
import com.davils.konfetti.core.log.BusLogging
import com.davils.konfetti.core.observe.DropReason
import com.davils.konfetti.core.publish.Publication
import com.davils.konfetti.core.publish.PublishInterceptor
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.guard
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.identity.UuidV7
import com.davils.kore.core.identity.generator.UuidGenerator
import com.davils.kore.core.identity.generator.UuidV7Generator
import com.davils.kore.core.random.nextFraction
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class BusEnvironment(
    private val sources: BusSources,
    hooks: BusHooks,
    defaults: BusDefaults,
    val limits: BusLimits,
    val deadLetterStall: Duration,
    logging: BusLogging,
) {
    private val entropy = guard()
    private val losses = stripedCounter()
    private val interceptorFailures = stripedCounter()

    val logs: BusLogs = BusLogs(logging)

    val observers: Observers = Observers(hooks.observers, logs.hooks)

    val identifiers: UuidGenerator<UuidV7> get() = sources.identifiers

    val timeSource: TimeSource.WithComparableMarks get() = sources.timeSource

    val publishInterceptors: List<PublishInterceptor> = hooks.publishInterceptors

    val consumeInterceptors: List<ConsumeInterceptor> = hooks.consumeInterceptors

    val topicDefaults: TopicSettings = defaults.topic

    val consumerDefaults: ConsumerSettings = defaults.consumer

    val partitionKey: SipKey = SipKey(secretBits(), secretBits())

    val lost: Long get() = losses.sum

    val interceptorFailureCount: Long get() = interceptorFailures.sum

    fun fraction(): Double {
        val drawn = entropy.locked { isolated { sources.entropy.nextFraction() } }
        return drawn.getOrElse { cause ->
            logs.hooks.entropyFailed(sources.entropy, cause)
            1.0
        }
    }

    fun nextId(): UuidV7 {
        val drawn = isolated { sources.identifiers.next() }
        return drawn.getOrElse { cause ->
            logs.hooks.identifiersFailed(sources.identifiers, cause)
            UuidV7Generator.next()
        }
    }

    fun recordLoss(reason: DropReason) {
        if (reason == DropReason.Closed || reason == DropReason.Abandoned) losses.increment()
    }

    fun enrich(interceptor: PublishInterceptor, publication: Publication): EventHeaders {
        val enriched = isolated { interceptor.enrich(publication) }
        return enriched.getOrElse { cause ->
            interceptorFailures.increment()
            logs.hooks.interceptorFailed(interceptor, publication.topic, cause)
            publication.headers
        }
    }

    private fun secretBits(): Long {
        val drawn = entropy.locked { isolated { sources.entropy.nextLong() } }
        return drawn.getOrElse { cause ->
            logs.hooks.entropyFailed(sources.entropy, cause)
            SecureEntropy.nextLong()
        }
    }
}
