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

import com.davils.kheck.api.LogLevel
import com.davils.kheck.api.Logger
import com.davils.kheck.api.log
import com.davils.kheck.api.record.LogEventBuilder
import com.davils.konfetti.core.internal.platform.Counter
import com.davils.konfetti.core.internal.platform.stripedCounter
import com.davils.konfetti.core.log.BusLogging
import com.davils.konfetti.core.topic.TopicName
import com.davils.kore.core.failure.contained

internal class LogWriter(val settings: BusLogging) {
    private val silenced: Set<String> = settings.silenced.toHashSet()

    val failures: Counter = stripedCounter()

    fun child(name: String): Logger {
        val created = contained { settings.logger.child(name) }
        return created.getOrElse {
            failures.increment()
            Logger.None
        }
    }

    fun isSilenced(topic: TopicName): Boolean = topic.value in silenced

    inline fun write(logger: Logger, level: LogLevel, event: LogEventBuilder.() -> String) {
        contained { logger.log(level, event) }.onFailure { failures.increment() }
    }

    inline fun writeAbout(topic: TopicName, logger: Logger, level: LogLevel, event: LogEventBuilder.() -> String) {
        val written = contained {
            val isWanted = logger.isEnabled(level) && !isSilenced(topic)
            if (isWanted) logger.log(level, event)
        }
        written.onFailure { failures.increment() }
    }
}
