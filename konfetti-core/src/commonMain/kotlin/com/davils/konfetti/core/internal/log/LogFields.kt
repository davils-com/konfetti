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
import com.davils.konfetti.core.header.EventHeaders
import com.davils.konfetti.core.header.HeaderName
import com.davils.konfetti.core.log.BusLogging
import com.davils.konfetti.core.log.FailureLogging
import com.davils.konfetti.core.log.HeaderLogging
import com.davils.konfetti.core.topic.TopicName
import com.davils.kore.kheck.record.LogEventBuilder
import com.davils.kore.kheck.record.LogFieldsBuilder
import com.davils.kore.kheck.record.LogValue
import kotlin.reflect.KClass

private const val UNNAMED: String = "<anonymous>"

internal val KClass<*>.logName: String get() = simpleName ?: UNNAMED

internal fun LogEventBuilder.topic(name: TopicName) {
    field(name = TOPIC_KEY, value = name.value)
}

internal fun LogEventBuilder.consumer(name: ConsumerName) {
    field(name = CONSUMER_KEY, value = name.value)
}

internal fun LogEventBuilder.envelope(envelope: Envelope<Event>, settings: BusLogging) {
    topic(envelope.topic)
    field(name = MESSAGE_ID_KEY, value = envelope.id.toString())
    field(name = CONVERSATION_ID_KEY, value = envelope.correlationId.toString())
    envelope.causationId?.let { cause -> field(name = CAUSATION_ID_KEY, value = cause.toString()) }
    timestamp(name = OCCURRED_AT_KEY, value = envelope.occurredAt)
    field(name = EVENT_TYPE_KEY, value = envelope.payload::class.logName)
    val orderingKey = envelope.orderingKey.takeIf { settings.areOrderingKeysLogged }
    orderingKey?.let { key -> field(name = ORDERING_KEY_KEY, value = key.value) }
    val principal = envelope.principal.takeIf { settings.arePrincipalsLogged }
    principal?.let { caller -> field(name = PRINCIPAL_KEY, value = caller.id) }
    headers(envelope.headers, settings.headers)
}

internal fun LogEventBuilder.hookFailure(hook: Any, cause: Throwable, settings: BusLogging) {
    field(name = HOOK_TYPE_KEY, value = hook::class.logName)
    failure(cause, settings)
}

internal fun LogEventBuilder.failure(cause: Throwable, settings: BusLogging) {
    field(name = FAILURE_TYPE_KEY, value = cause::class.logName)
    if (settings.failures == FailureLogging.Full) cause(cause)
}

private fun LogEventBuilder.headers(headers: EventHeaders, detail: HeaderLogging) {
    if (headers.isEmpty) return
    when (detail) {
        HeaderLogging.None -> Unit
        HeaderLogging.Names -> field(name = HEADERS_KEY, value = namesOf(headers))
        HeaderLogging.Values -> group(HEADERS_KEY) { headers.names.forEach { name -> header(headers, name) } }
    }
}

private fun namesOf(headers: EventHeaders): LogValue {
    val names = headers.names.map { name -> LogValue.Text(name.value) }
    return LogValue.Items(names)
}

private fun LogFieldsBuilder.header(headers: EventHeaders, name: HeaderName) {
    val value = headers.textOf(name)
    if (value == null || headers.isSensitive(name)) {
        secret(name.value)
        return
    }
    field(name.value, value)
}
