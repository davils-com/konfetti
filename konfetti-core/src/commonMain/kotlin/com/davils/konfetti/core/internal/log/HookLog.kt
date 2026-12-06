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

import com.davils.konfetti.core.observe.BusObservation
import com.davils.konfetti.core.topic.TopicName
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.record.LogEventBuilder

private const val OBSERVER_FAILED: String = "An observer of the bus failed"
private const val INTERCEPTOR_FAILED: String = "A publish interceptor of the bus failed"
private const val ENTROPY_FAILED: String = "The entropy of the bus failed"
private const val IDENTIFIERS_FAILED: String = "The id generator of the bus failed"
private const val ORDERING_KEY_FAILED: String = "The ordering key of an event could not be computed"

internal class HookLog(private val writer: LogWriter) {
    private val hooks = writer.child("hooks")

    fun observerFailed(observer: Any, observation: BusObservation?, cause: Throwable) {
        val topic = observation?.topicName
        if (topic == null) {
            writer.write(hooks, LogLevel.Warn) { observerFailure(observer, cause) }
            return
        }
        writer.writeAbout(topic, hooks, LogLevel.Warn) {
            topic(topic)
            observerFailure(observer, cause)
        }
    }

    fun interceptorFailed(interceptor: Any, topic: TopicName, cause: Throwable) {
        writer.writeAbout(topic, hooks, LogLevel.Warn) {
            topic(topic)
            hookFailure(interceptor, cause, writer.settings)
            INTERCEPTOR_FAILED
        }
    }

    fun entropyFailed(entropy: Any, cause: Throwable) {
        writer.write(hooks, LogLevel.Warn) {
            hookFailure(entropy, cause, writer.settings)
            ENTROPY_FAILED
        }
    }

    fun identifiersFailed(identifiers: Any, cause: Throwable) {
        writer.write(hooks, LogLevel.Warn) {
            hookFailure(identifiers, cause, writer.settings)
            IDENTIFIERS_FAILED
        }
    }

    fun orderingKeyFailed(topic: TopicName, cause: Throwable) {
        writer.writeAbout(topic, hooks, LogLevel.Warn) {
            topic(topic)
            failure(cause, writer.settings)
            ORDERING_KEY_FAILED
        }
    }

    private fun LogEventBuilder.observerFailure(observer: Any, cause: Throwable): String {
        hookFailure(observer, cause, writer.settings)
        return OBSERVER_FAILED
    }
}
