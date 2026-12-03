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
import com.davils.konfetti.core.lifecycle.BusState
import com.davils.konfetti.core.lifecycle.CloseReport
import com.davils.konfetti.core.lifecycle.DrainResult
import com.davils.konfetti.core.topic.TopicName

private const val STATE_CHANGED: String = "The bus changed its state"
private const val DRAINED: String = "The bus drained every topic"
private const val DRAIN_TIMED_OUT: String = "A drain of the bus timed out and abandoned envelopes"
private const val DRAIN_SKIPPED: String = "The bus was closed before it drained"
private const val CLOSED: String = "The bus closed"
private const val CLOSED_WITH_LOSS: String = "The bus closed and dropped envelopes"
private const val SCOPE_ENDED: String = "The bus closed because its scope ended"
private const val ABORTED: String = "The bus was aborted"
private const val TOPIC_DECLARED: String = "A topic was declared"
private const val OBSERVER_FAILED: String = "An observer of the bus failed"
private const val INTERCEPTOR_FAILED: String = "A publish interceptor of the bus failed"
private const val ENTROPY_FAILED: String = "The entropy of the bus failed"

internal class BusLog(private val writer: LogWriter) {
    private val lifecycle = writer.child("lifecycle")
    private val topics = writer.child("topics")
    private val hooks = writer.child("hooks")

    fun stateChanged(state: BusState) {
        writer.write(lifecycle, LogLevel.Info) {
            field(name = STATE_KEY, value = state.name)
            STATE_CHANGED
        }
    }

    fun drained(result: DrainResult) {
        when (result) {
            DrainResult.Completed -> writer.write(lifecycle, LogLevel.Info) { DRAINED }

            is DrainResult.TimedOut -> writer.write(lifecycle, LogLevel.Warn) {
                field(name = ABANDONED_KEY, value = result.abandoned)
                DRAIN_TIMED_OUT
            }

            DrainResult.AlreadyClosed -> writer.write(lifecycle, LogLevel.Debug) { DRAIN_SKIPPED }
        }
    }

    fun closed(report: CloseReport) {
        val hasLoss = report.dropped > 0
        val level = LogLevel.Warn.takeIf { hasLoss } ?: LogLevel.Info
        writer.write(lifecycle, level) {
            field(name = DROPPED_KEY, value = report.dropped)
            CLOSED_WITH_LOSS.takeIf { hasLoss } ?: CLOSED
        }
    }

    fun scopeEnded() {
        writer.write(lifecycle, LogLevel.Warn) { SCOPE_ENDED }
    }

    fun aborted() {
        writer.write(lifecycle, LogLevel.Warn) { ABORTED }
    }

    fun topicDeclared(name: TopicName) {
        writer.write(topics, LogLevel.Info) {
            topic(name)
            TOPIC_DECLARED
        }
    }

    fun observerFailed(observer: Any, cause: Throwable) {
        writer.write(hooks, LogLevel.Warn) {
            field(name = HOOK_TYPE_KEY, value = observer::class.logName)
            failure(cause, writer.settings)
            OBSERVER_FAILED
        }
    }

    fun interceptorFailed(interceptor: Any, topic: TopicName, cause: Throwable) {
        writer.writeAbout(topic, hooks, LogLevel.Warn) {
            topic(topic)
            field(name = HOOK_TYPE_KEY, value = interceptor::class.logName)
            failure(cause, writer.settings)
            INTERCEPTOR_FAILED
        }
    }

    fun entropyFailed(entropy: Any, cause: Throwable) {
        writer.write(hooks, LogLevel.Warn) {
            field(name = HOOK_TYPE_KEY, value = entropy::class.logName)
            failure(cause, writer.settings)
            ENTROPY_FAILED
        }
    }
}
