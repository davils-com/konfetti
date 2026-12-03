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

/**
 * How much of a failure the log of a bus shows.
 *
 * @since 1.2.0
 */
public enum class FailureLogging {
    /**
     * The log shows only the type of a failure, never its message or its stack. The default, because the message of a
     * failure may carry secrets or personal data.
     *
     * @since 1.2.0
     */
    Type,

    /**
     * The log carries the failure itself, so the logger writes its type, its message, its stack, its causes and what
     * it suppressed. The logger escapes the text and masks the secrets it recognises; whatever else a message holds
     * reaches the log, so this is an opt-in.
     *
     * @since 1.2.0
     */
    Full,
}
