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
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.kheck.Logger

/**
 * Builds the logging settings of a bus, in the `logging` block of the bus builder.
 *
 * Everything is safe by default: the logger is [Logger.None], the log shows header names but no values, failures by
 * their type only, and neither ordering keys nor principals. The topic `kheck.logging` is silenced by default, so a bus
 * that carries the telemetry of kheck never logs its own log records again. A silenced topic keeps its envelopes, its
 * declaration, its consumers and the failures of observers and interceptors about it out of the log; the dead letters
 * of its consumers are envelopes of the dead-letter topic and are logged unless that topic is silenced as well.
 *
 * A builder is not thread-safe; it is used once, while the bus is built.
 *
 * @since 1.2.0
 */
@DavilsDsl
public class BusLoggingBuilder internal constructor() : ValidatingBuilder<BusLogging>() {
    private val silencedTopics = linkedSetOf(BusLogging.KHECK_TOPIC)

    override val subject: String get() = "logging"

    /**
     * The logger the bus writes to, usually one the application takes from its kheck engine: [Logger.None] by default.
     *
     * The bus makes its child loggers once, when it is built, and calls the logger inline on the threads of its
     * publishers and workers; a logger that throws is contained and counted in
     * [com.davils.konfetti.core.observe.BusSnapshot.loggingFailures].
     *
     * @since 1.2.0
     */
    public var logger: Logger = Logger.None

    /**
     * Whether the log shows the ordering keys of envelopes: false by default. Ordering keys often are ids of customers
     * or devices, so this is an opt-in.
     *
     * @since 1.2.0
     */
    public var areOrderingKeysLogged: Boolean = false

    /**
     * Whether the log shows the ids of the principals envelopes were published by: false by default.
     *
     * @since 1.2.0
     */
    public var arePrincipalsLogged: Boolean = false

    /**
     * How much of the headers the log shows: [HeaderLogging.Names] by default.
     *
     * @since 1.2.0
     */
    public var headers: HeaderLogging = HeaderLogging.Names

    /**
     * How much of failures the log shows: [FailureLogging.Type] by default.
     *
     * @since 1.2.0
     */
    public var failures: FailureLogging = FailureLogging.Type

    /**
     * Never logs the envelopes and the rejected publications of the topic named [name]. An invalid name is reported
     * when the bus is built.
     *
     * @param name the name of the topic.
     * @since 1.2.0
     */
    public fun silence(name: String) {
        checkOpen()
        silencedTopics += name
    }

    /**
     * Never logs the envelopes and the rejected publications of the topic of [key].
     *
     * @param key the key of the topic.
     * @since 1.2.0
     */
    public fun silence(key: TopicKey<*>) {
        silence(key.name.value)
    }

    /**
     * Logs the topic named [name] again, such as `kheck.logging`, which is silenced by default.
     *
     * @param name the name of the topic.
     * @since 1.2.0
     */
    public fun unsilence(name: String) {
        checkOpen()
        silencedTopics -= name
    }

    override fun assemble(): BusLogging = BusLogging(
        logger = logger,
        areOrderingKeysLogged = areOrderingKeysLogged,
        arePrincipalsLogged = arePrincipalsLogged,
        headers = headers,
        failures = failures,
        silenced = silencedTopics.toSet(),
    )
}
