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

package com.davils.konfetti.core.internal.delivery

import com.davils.konfetti.core.consume.ConsumerName
import com.davils.konfetti.core.consume.ConsumerState
import com.davils.konfetti.core.internal.bus.Observers
import com.davils.konfetti.core.internal.log.ConsumerLog
import com.davils.konfetti.core.observe.BusObservation
import com.davils.konfetti.core.observe.DropReason
import com.davils.konfetti.core.topic.TopicName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
internal class ConsumerLifecycle(
    private val topic: TopicName,
    private val name: ConsumerName,
    private val observers: Observers,
    private val log: ConsumerLog,
    private val scope: CoroutineScope,
) {
    private val closing = AtomicReference<DropReason?>(null)
    private val owner = AtomicReference<DisposableHandle?>(null)
    private val mutableState = MutableStateFlow<ConsumerState>(ConsumerState.Running)

    val state: StateFlow<ConsumerState> = mutableState.asStateFlow()

    fun reason(): DropReason = closing.load() ?: DropReason.Closed

    fun watch(ownerScope: CoroutineScope?, detach: () -> Unit) {
        val job = ownerScope?.run { coroutineContext[Job] } ?: return
        owner.store(job.invokeOnCompletion { detach() })
        if (closing.load() != null) owner.exchange(null)?.dispose()
    }

    fun beginDrain() {
        mutableState.compareAndSet(expect = ConsumerState.Running, update = ConsumerState.Draining)
    }

    fun isDraining(): Boolean = mutableState.value == ConsumerState.Draining

    fun detach() {
        if (!terminate(ConsumerState.Detached, DropReason.Detached)) return
        log.detached(topic, name)
        observers.observe { BusObservation.ConsumerDetached(topic, name) }
    }

    fun stop(cause: Throwable) {
        if (!terminate(ConsumerState.Stopped(cause), DropReason.Stopped)) return
        log.stopped(topic, name, cause)
        observers.observe { BusObservation.ConsumerStopped(topic, name, cause) }
    }

    fun abort(reason: DropReason) {
        terminate(ConsumerState.Detached, reason)
    }

    private fun terminate(next: ConsumerState, reason: DropReason): Boolean {
        if (!closing.compareAndSet(null, reason)) return false
        mutableState.value = next
        owner.exchange(null)?.dispose()
        scope.cancel()
        return true
    }
}
