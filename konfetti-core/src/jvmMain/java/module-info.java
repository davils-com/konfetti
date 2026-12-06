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

@SuppressWarnings({"module", "requires-automatic", "requires-transitive-automatic"})
module com.davils.konfetti.core {
    requires transitive kotlin.stdlib;
    requires transitive com.davils.kore.core;
    requires transitive kotlinx.coroutines.core;
    requires transitive com.davils.kore.kheck;

    exports com.davils.konfetti.core;
    exports com.davils.konfetti.core.bus;
    exports com.davils.konfetti.core.consume;
    exports com.davils.konfetti.core.error;
    exports com.davils.konfetti.core.failure;
    exports com.davils.konfetti.core.header;
    exports com.davils.konfetti.core.lifecycle;
    exports com.davils.konfetti.core.limit;
    exports com.davils.konfetti.core.log;
    exports com.davils.konfetti.core.observe;
    exports com.davils.konfetti.core.publish;
    exports com.davils.konfetti.core.topic;
}
