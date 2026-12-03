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

package com.davils.konfetti.core.internal.bus

import com.davils.konfetti.core.internal.log.HookLog
import com.davils.konfetti.core.internal.platform.stripedCounter
import com.davils.konfetti.core.observe.BusObservation
import com.davils.konfetti.core.observe.BusObserver
import com.davils.kore.core.failure.isolated

internal class Observers(private val observers: List<BusObserver>, private val log: HookLog) {
    private val failures = stripedCounter()

    val failureCount: Long get() = failures.sum

    val isObserving: Boolean get() = observers.any(::wants)

    inline fun observe(build: () -> BusObservation) {
        if (!isObserving) return
        notifyAll(build())
    }

    fun notifyAll(observation: BusObservation) {
        observers.forEach { observer -> notify(observer, observation) }
    }

    private fun notify(observer: BusObserver, observation: BusObservation) {
        if (!wants(observer)) return
        isolated { observer.observe(observation) }.onFailure { cause ->
            failures.increment()
            log.observerFailed(observer, observation, cause)
        }
    }

    private fun wants(observer: BusObserver): Boolean {
        val wanted = isolated { observer.isObserving }
        return wanted.getOrElse { cause ->
            failures.increment()
            log.observerFailed(observer, observation = null, cause = cause)
            false
        }
    }
}
