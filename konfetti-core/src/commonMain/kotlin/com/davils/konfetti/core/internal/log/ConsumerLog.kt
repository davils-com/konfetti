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
import com.davils.konfetti.core.topic.TopicName
import com.davils.kore.kheck.LogLevel

private const val ATTACHED: String = "A consumer was attached"
private const val DETACHED: String = "A consumer was detached"
private const val STOPPED: String = "A consumer stopped after a failure"

internal class ConsumerLog(private val writer: LogWriter) {
    private val consumers = writer.child("consumers")

    fun attached(topic: TopicName, consumer: ConsumerName) {
        writer.writeAbout(topic, consumers, LogLevel.Info) {
            topic(topic)
            consumer(consumer)
            ATTACHED
        }
    }

    fun detached(topic: TopicName, consumer: ConsumerName) {
        writer.writeAbout(topic, consumers, LogLevel.Info) {
            topic(topic)
            consumer(consumer)
            DETACHED
        }
    }

    fun stopped(topic: TopicName, consumer: ConsumerName, cause: Throwable) {
        writer.writeAbout(topic, consumers, LogLevel.Error) {
            topic(topic)
            consumer(consumer)
            failure(cause, writer.settings)
            STOPPED
        }
    }
}
