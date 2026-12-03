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

package com.davils.konfetti.core.internal.partition

import com.davils.konfetti.core.internal.platform.stripedCounter
import com.davils.konfetti.core.observe.TopicMetrics

internal class TopicCounters {
    private val published = stripedCounter()
    private val rejected = stripedCounter()
    private val dispatched = stripedCounter()
    private val dropped = stripedCounter()

    fun countPublished() {
        published.increment()
    }

    fun uncountPublished() {
        published.decrement()
    }

    fun countRejected() {
        rejected.increment()
    }

    fun countDispatched() {
        dispatched.increment()
    }

    fun countDropped() {
        dropped.increment()
    }

    fun metrics(consumers: Int, retained: Int): TopicMetrics {
        val handedOn = dispatched.sum
        val lost = dropped.sum
        val accepted = published.sum
        return TopicMetrics(
            published = accepted,
            rejected = rejected.sum,
            dispatched = handedOn,
            dropped = lost,
            queued = (accepted - handedOn - lost).coerceAtLeast(0),
            consumers = consumers,
            retained = retained,
        )
    }
}
