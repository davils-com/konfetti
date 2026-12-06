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

import com.davils.konfetti.core.error.EventViolationCodes
import com.davils.konfetti.core.limit.BusLimits
import com.davils.konfetti.core.topic.TopicName
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.kheck.Logger

/**
 * The validated logging settings of a bus, built by a [BusLoggingBuilder].
 *
 * A bus writes what happens on it to [logger] and its children `lifecycle`, `topics`, `publish`, `consumers`,
 * `delivery` and `hooks`. Payloads are never logged. Ordering keys, principals, header values and the messages of
 * failures reach the log only when the matching setting asks for them.
 *
 * The silenced topics hold valid topic names, at most [BusLimits.HARD_TOPICS] of them.
 *
 * @property logger the logger of the bus; [Logger.None] writes nothing.
 * @property areOrderingKeysLogged whether the log shows the ordering keys of envelopes.
 * @property arePrincipalsLogged whether the log shows the ids of the principals of envelopes.
 * @property headers how much of the headers of envelopes the log shows.
 * @property failures how much of failures the log shows.
 * @property silenced the names of the topics whose envelopes and rejected publications are never logged.
 * @since 1.2.0
 */
public class BusLogging internal constructor(
    public val logger: Logger,
    public val areOrderingKeysLogged: Boolean,
    public val arePrincipalsLogged: Boolean,
    public val headers: HeaderLogging,
    public val failures: FailureLogging,
    public val silenced: Set<String>,
) : Validatable {
    private val fields: List<Any>
        get() = listOf(logger, areOrderingKeysLogged, arePrincipalsLogged, headers, failures, silenced)

    /**
     * Checks the names of the silenced topics and their count.
     *
     * @receiver the validation that collects the violations.
     * @since 1.2.0
     */
    override fun ValidationScope.validate() {
        if (silenced.size > BusLimits.HARD_TOPICS) {
            fail(
                ::silenced,
                "silence ${silenced.size} topics, but a bus holds at most ${BusLimits.HARD_TOPICS}",
                EventViolationCodes.TOO_MANY_TOPICS,
            )
        }
        val isEveryNameValid = silenced.all(TopicName::isValid)
        if (isEveryNameValid) return
        fail(::silenced, "must hold valid topic names", EventViolationCodes.INVALID_NAME)
    }

    /**
     * Tells whether [other] holds the same settings.
     *
     * @param other the object to compare with.
     * @return true if [other] holds the same settings.
     * @since 1.2.0
     */
    override fun equals(other: Any?): Boolean = other is BusLogging && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 1.2.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the settings with the name of the logger and the number of silenced topics.
     *
     * @return the settings as text.
     * @since 1.2.0
     */
    override fun toString(): String =
        "BusLogging(logger=${logger.name}, areOrderingKeysLogged=$areOrderingKeysLogged, " +
            "arePrincipalsLogged=$arePrincipalsLogged, headers=$headers, failures=$failures, silenced=${silenced.size})"

    internal companion object {
        const val KHECK_TOPIC: String = "kheck.logging"

        val Default: BusLogging = BusLogging(
            logger = Logger.None,
            areOrderingKeysLogged = false,
            arePrincipalsLogged = false,
            headers = HeaderLogging.Names,
            failures = FailureLogging.Type,
            silenced = setOf(KHECK_TOPIC),
        )
    }
}
