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
import com.davils.konfetti.core.publish.Rejection
import com.davils.konfetti.core.topic.TopicName
import com.davils.kore.kheck.LogLevel

private const val PUBLISHED: String = "Published an envelope"
private const val REJECTED: String = "Rejected a publication"

internal class PublishLog(private val writer: LogWriter) {
    private val publish = writer.child("publish")

    fun published(envelope: Envelope<Event>) {
        writer.writeAbout(envelope.topic, publish, LogLevel.Debug) {
            envelope(envelope, writer.settings)
            PUBLISHED
        }
    }

    fun rejected(topic: TopicName, reason: Rejection) {
        writer.writeAbout(topic, publish, LogLevel.Warn) {
            topic(topic)
            field(name = REJECTION_KEY, value = reason.name)
            REJECTED
        }
    }
}
