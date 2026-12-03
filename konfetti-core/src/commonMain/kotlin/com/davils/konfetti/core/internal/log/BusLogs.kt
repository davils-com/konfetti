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

import com.davils.konfetti.core.log.BusLogging

internal class BusLogs(settings: BusLogging) {
    private val writer = LogWriter(settings)

    val bus: BusLog = BusLog(writer)

    val hooks: HookLog = HookLog(writer)

    val publish: PublishLog = PublishLog(writer)

    val consumers: ConsumerLog = ConsumerLog(writer)

    val delivery: DeliveryLog = DeliveryLog(writer)

    val failureCount: Long get() = writer.failures.sum
}
