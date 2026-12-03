# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 1.2.0 - 2026-12-03

### Added

- **Structured logging through kheck.** `konfetti-core` depends on `com.davils:kheck-api` 2.0.0 and writes what
  happens on a bus to the kheck `Logger` set in the new `logging` block of the bus builder. The records go to the
  children `lifecycle`, `topics`, `publish`, `consumers`, `delivery` and `hooks`, at the levels an operator acts on.
  They have constant messages and fields that follow the messaging conventions of OpenTelemetry. A disabled level
  costs one check and allocates nothing.
- **Safe by default.** `BusLoggingBuilder`, `BusLogging`, `HeaderLogging` and `FailureLogging` in the new package
  `com.davils.konfetti.core.log`.
  - Payloads are never logged.
  - Ordering keys, principals, header values and the messages of failures are logged only on request.
  - A sensitive header is always a secret.
  - The topic `kheck.logging` is silenced by default, so the telemetry of kheck never loops back into the log.
- **`BusSnapshot.loggingFailures`.** It counts the calls of the logger that threw; they never disturb the bus.

### Changed

- **The observers of a bus are notified without building a list per observation.**

## 1.1.3 - 2026-12-01

### Changed

- **Built with Kore 2.5.2.** The API and the behaviour of `konfetti-core` and `konfetti-testing` are unchanged from
  1.1.2.
- **The code is free of IDE inspection warnings.** Internal steps that returned a constant return nothing, the ordering
  key is checked with `isNullOrEmpty`, and the tests and the build scripts lose redundant opt-ins, type arguments and
  suppressions.

## 1.1.2 - 2026-12-01

### Changed

- **Built with Kore 2.5.1, Kreate 5.6.3 and Gradle 9.9.3.** The build tools and Kore are the newest released ones;
  `konfetti-core` and `konfetti-testing` are unchanged from 1.1.1.
- **`konfetti-core` declares kotlinx-coroutines itself.** Its API takes a `CoroutineScope`, so the dependency no
  longer reaches consumers only through `kore-core`; the version stays 1.11.0.
- **The pipeline runs on kotlin-workflow 1.1.4.**

## 1.1.1 - 2026-11-27

### Changed

- **The handoffs of partitions and mailboxes settle in one atomic step.** Taking and claiming an envelope no longer
  loops on a failed compare-and-set; the states and the account of every envelope are unchanged.
- **The branch coverage of the build no longer depends on timing.** The cleanup of an unfinished publication, put or
  delivery is decided outside its `finally` block, and the races of a send that runs out of its stall while the pump
  takes it and of a put that is cancelled after it found room are tested on virtual time, so the coverage gate holds
  on every run.

## 1.1.0 - 2026-11-26

### Added

- **`Emitter`, the telemetry side of a library on a bus.** An emitter declares its topic once, builds an event only
  while the topic has consumers, offers it without waiting and contains every failure: a builder that throws, a full
  partition or a closed bus never reach the caller and are counted in `rejected`. kapi, Konnect, krypt and kontinuity
  publish their events through it instead of a copy of their own.
- **The entropy of a bus is an entropy of Kore.** `Entropy` extends `com.davils.kore.core.random.Entropy`, so a source
  offers the bounded numbers, bytes and fractions of Kore and can be handed to every Davils library that takes one.
  The change is binary compatible.

### Changed

- **The delays of backoffs and the guards of critical sections come from Kore 2.5.0.** The arithmetic of exponential
  backoffs, their jitter and the random fractions are shared with kollect and kontinuity; the delays are unchanged.
- **Built with Kreate 5.5.2 and Gradle 9.9.2 on Kore 2.5.0**, with the version floors of the build tools raised.

## 1.0.1 - 2026-11-26

### Changed

- **The default entropy of the bus comes from `SecureEntropy` of Kore.** The jitter of backoffs and the key of the
  partition hash draw from the public secure random source of Kore 2.4.1 instead of the random bits of version 4 UUIDs;
  the behaviour and the public API are unchanged.
- **Built on Kore 2.4.1.**

## 1.0.0 - 2026-11-20

The first version of konfetti: the event library of Davils as an open source library under the Apache License 2.0,
for Kotlin on the JVM and on `wasmJs`, built with Kreate 5.3.0 on Kore 2.3.1 and published to
`https://repo.davils.com`. The code comes from the event library of an internal Davils project and is hardened for
critical infrastructure on the way.

### Added

- **The build** of konfetti with Kreate 5.3.0: one convention plugin per concern, strict dependency locking and
  verification, Detekt with every rule over main and test sources, Kover at 97 %, the API and semver check, Trivy,
  the standards audit and the assurance gate.
- **Typed topics** with partitions that keep the order of an ordering key, bounded buffers, retention for consumers
  that start from the retained envelopes, and declaration in the builder or at run time.
- **Publishing** that waits for room, that never waits, and from outside a coroutine, with attribution to a
  principal, causation and correlation, and publish interceptors that enrich headers.
- **Consumers** with several workers, bounded mailboxes, the overflow policies backpressure, drop oldest and drop
  latest, a longest stall for backpressure, predicates, consume interceptors, handling timeouts and owner scopes.
- **Failure policies**: skip, stop, dead letter and retries with fixed or exponential backoff and full jitter.
- **Dead letters** that never block a failing consumer longer than the dead-letter stall of the bus.
- **Typed headers** with built-in codecs and sensitive values.
- **Observations** for observers, an `ObservationStream` that tells each collector what it missed, metrics and
  snapshots of the bus, its topics and their consumers.
- **The lifecycle**: drain with a timeout, close, abort without waiting, and the end of the owning scope.
- **`BusLimits`** with a hard ceiling for every structure that grows with use.
- **konfetti-testing**: a deterministic test bus, test envelopes, seeded entropy and bounded recorders.

### Security

- Every accepted envelope is accounted for exactly once, also when a channel is cancelled while a receiver takes an
  element, when a publisher is cancelled while it waits, and when the bus closes during a drain.
- Ordering keys pick partitions through SipHash-2-4 keyed with a secret of the bus from secure randomness.
- Headers are bounded in count and length and kept sorted instead of hashed; the topics of a bus are bounded and
  ordered; the consumers of a topic are bounded.
- Ordering keys that throw, are empty or too long reject the publication instead of failing the publisher.
- Handlers, predicates, interceptors, observers, codecs and the entropy run contained; an interceptor that proceeds
  twice fails the attempt instead of running the handler twice.
- Every text from a caller is escaped and bounded wherever it is shown; payloads and failure messages are never shown,
  and sensitive header values are replaced by `REDACTED`.
- The runtime lives in packages the Java module does not export.
