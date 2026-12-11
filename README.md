# konfetti

konfetti is the event library of Davils: an in-process event bus for Kotlin on the JVM, on WebAssembly (`wasmJs`)
and on Kotlin/Native, built on [Kore](https://github.com/davils-com/kore) for use in critical infrastructure. Typed
topics split their envelopes over partitions that keep the order of a key, consumers receive them through bounded
mailboxes, failures are retried, skipped, dead-lettered or stop a consumer, and every accepted envelope is accounted
for exactly once. It is published under the [Apache License 2.0](LICENSE).

| Module | Artifact | What it holds |
|---|---|---|
| `konfetti-core` | `com.davils:konfetti-core` | The bus: topics, partitions, publishing, consumers, mailboxes, retries and backoff, dead letters, headers, interceptors, limits, observations, structured logging through kore-kheck, snapshots and the drain and close lifecycle |
| `konfetti-testing` | `com.davils:konfetti-testing` | A deterministic test bus, envelopes built by hand, seeded entropy and bounded recorders of envelopes and observations |

konfetti is a Kotlin Multiplatform library for the targets `jvm`, `wasmJs`, `linuxX64`, `macosArm64` and `mingwX64`,
written for Kotlin 2.4 or newer. On the JVM it requires JDK 25; `konfetti-core` is the named Java module
`com.davils.konfetti.core`. On Wasm it is tested under Node.js. The native targets cover Linux on x86_64, macOS on Apple
silicon and Windows on x86_64. The bus runs on the coroutine scope you give it and never starts a thread of its own.

## Installation

konfetti is published to the Davils repository, not to Maven Central. Declare it for the `com.davils` group only:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven("https://repo.davils.com/releases") }
            filter { includeGroupAndSubgroups("com.davils") }
        }
        mavenCentral()
    }
}
```

```kotlin
// build.gradle.kts
dependencies {
    implementation("com.davils:konfetti-core:2.1.1")
    testImplementation("com.davils:konfetti-testing:2.1.1")
}
```

A Maven build names the JVM artifacts directly, such as `com.davils:konfetti-core-jvm`.

## A short tour

```kotlin
sealed interface DeviceEvent : Event {
    val id: String

    data class Registered(override val id: String) : DeviceEvent
}

val devices = TopicKey<DeviceEvent>("inventory.devices")

val bus = eventBus(scope) {
    topic(devices) {
        partitions = 8
        orderBy { event -> event.id }
    }
}

bus[devices].consume("inventory.indexer") {
    concurrency = 8
    onFailure = retry(attempts = 3, backoff = exponential(100.milliseconds, 5.seconds, jitter = true))
    handle { envelope -> index(envelope.payload) }
}.getOrThrow()

when (val result = bus[devices].publish(DeviceEvent.Registered("r1"))) {
    is PublishResult.Published -> result.envelope.id
    is PublishResult.Rejected -> result.reason
}

bus.drain(30.seconds)
```

## Logging

The bus writes what happens on it as structured records to a `Logger` of `com.davils:kore-kheck`, the logging API of
[Kore](https://github.com/davils-com/kore). `konfetti-core` depends on `kore-kheck` alone; the application takes the
logger from its own [kheck](https://github.com/davils-com/kheck) engine.
Without a `logging` block the bus logs nothing.

```kotlin
val bus = eventBus(scope) {
    logging {
        logger = logging.logger("konfetti")
        areOrderingKeysLogged = false   // opt-in: konfetti.ordering_key
        arePrincipalsLogged = false     // opt-in: konfetti.principal
        headers = HeaderLogging.Names   // None, Names or Values; a sensitive value is always a secret
        failures = FailureLogging.Type  // Type, or Full for the message and the stack
        silence(auditTopic)             // never log the envelopes of this topic
    }
}
```

The bus writes to children of the logger, so each category gets its own level in the configuration of kheck:

| Logger | Records |
|---|---|
| `<logger>.lifecycle` | State changes (Info), drains (Info, Warn on a timeout), closes (Info, Warn when envelopes were dropped), aborts, the end of the scope and an entropy other than the secure default (Warn) |
| `<logger>.topics` | Declared topics (Info) |
| `<logger>.publish` | Published envelopes (Debug), rejected publications (Warn) |
| `<logger>.consumers` | Attached and detached consumers (Info), consumers stopped by a failure (Error) |
| `<logger>.delivery` | Delivered and filtered envelopes (Debug), failed attempts (Warn), retries (Info), skipped and dead-lettered envelopes (Warn), drops (Warn, Info when a consumer was detached or the bus closed) |
| `<logger>.hooks` | Observers, publish interceptors, the entropy, the id generator and `orderBy` that threw (Warn) |

Messages are constant sentences; the details are fields. The fields follow the messaging conventions of
OpenTelemetry where they fit: `messaging.destination.name`, `messaging.message.id`,
`messaging.message.conversation_id` and `messaging.consumer.group.name`. The rest are `konfetti.causation_id`,
`konfetti.occurred_at`, `konfetti.event_type`, `konfetti.attempt`, `konfetti.attempts`, `konfetti.duration`,
`konfetti.delay`, `konfetti.drop_reason`, `konfetti.rejection`, `konfetti.state`, `konfetti.abandoned`,
`konfetti.dropped`, `konfetti.failure.type`, `konfetti.hook.type` and `konfetti.headers`.

A payload is never logged, only the name of its type. A disabled level costs one level check and allocates nothing.
A logger that throws is contained and counted in `BusSnapshot.loggingFailures`. A storm of drops writes one warning
per envelope; limit it with the sampling of kheck. The topic `kheck.logging` is silenced by default, so a bus that
carries the telemetry of kheck never logs it again; `unsilence("kheck.logging")` turns that off.

## Security

konfetti assumes that events, ordering keys, headers and the text of failures may come from an attacker. Every
structure is bounded by `BusLimits`, ordering keys pick partitions through a keyed hash, foreign code runs contained,
and text from callers is escaped wherever it is shown. [SECURITY.md](SECURITY.md) describes the threat model and how
to report a vulnerability.

## Building

```bash
./gradlew check
```

It needs JDK 25 and network access. [AGENTS.md](AGENTS.md) holds the rules every change follows and
[CONTRIBUTING.md](CONTRIBUTING.md) how a change gets in.

## License

Copyright 2026 Davils. Licensed under the [Apache License, Version 2.0](LICENSE).
