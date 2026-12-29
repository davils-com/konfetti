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

import com.davils.konfetti.core.error.EventViolationCodes
import com.davils.konfetti.core.failure.FailurePolicy
import com.davils.konfetti.core.limit.BusLimits
import com.davils.kore.core.validation.ValidationScope
import kotlin.reflect.KProperty0
import kotlin.time.Duration

internal fun ValidationScope.checkMailbox(capacity: KProperty0<Int>, limits: BusLimits) {
    val largest = limits.maximumMailboxCapacity
    if (capacity.get() in 1..largest) return
    fail(capacity, "must be between 1 and $largest", EventViolationCodes.INVALID_MAILBOX)
}

internal fun ValidationScope.checkStall(stall: KProperty0<Duration>) {
    if (stall.get().isPositive()) return
    fail(stall, "must be positive", EventViolationCodes.INVALID_STALL)
}

internal fun ValidationScope.checkTimeout(timeout: KProperty0<Duration?>, limits: BusLimits) {
    val declared = timeout.get() ?: return
    val longest = limits.maximumHandlingTimeout
    if (declared.isPositive() && declared <= longest) return
    fail(timeout, "must be positive and at most $longest", EventViolationCodes.INVALID_TIMEOUT)
}

internal fun ValidationScope.checkRetry(policy: KProperty0<FailurePolicy>, limits: BusLimits) {
    val retry = policy.get() as? FailurePolicy.Retry ?: return
    within(policy) { checkRetry(retry, limits) }
}

private fun ValidationScope.checkRetry(retry: FailurePolicy.Retry, limits: BusLimits) {
    if (retry.attempts > limits.maximumAttempts && retry.attempts <= BusLimits.HARD_ATTEMPTS) {
        fail(retry::attempts, "must be at most ${limits.maximumAttempts}", EventViolationCodes.INVALID_RETRY)
    }
    with(retry) { validate() }
    val longest = retry.backoff.longestDelay
    if (longest <= limits.maximumRetryDelay || longest > BusLimits.HARD_RETRY_DELAY) return
    fail(retry::backoff, "must wait at most ${limits.maximumRetryDelay}", EventViolationCodes.INVALID_BACKOFF)
}
