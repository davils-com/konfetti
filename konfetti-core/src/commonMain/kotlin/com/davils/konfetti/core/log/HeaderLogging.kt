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
 * How much of the headers of an envelope the log of a bus shows.
 *
 * The value of a sensitive header, see [com.davils.konfetti.core.header.HeaderKey.isSensitive], is never shown: it is
 * written as a secret that holds no value, whatever this setting says.
 *
 * @since 1.2.0
 */
public enum class HeaderLogging {
    /**
     * The log shows no headers.
     *
     * @since 1.2.0
     */
    None,

    /**
     * The log shows the names of the headers, never their values. The default.
     *
     * @since 1.2.0
     */
    Names,

    /**
     * The log shows the names and the values of the headers; the value of a sensitive header stays a secret. Header
     * values come from publishers and interceptors and may hold personal data, so this is an opt-in.
     *
     * @since 1.2.0
     */
    Values,
}
