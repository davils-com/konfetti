# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 2.1.2 - 2026-12-29

### Changed

- **konfetti builds on Kore 3.5.0, Kreate 5.12.2 and the pipeline of kotlin-workflow 2.2.0.** The API is unchanged.
  The JVM variants of every module now declare `org.gradle.jvm.version` 25, so Gradle refuses konfetti on an older JDK when
  it resolves the dependencies and not at run time.

### Fixed

- **`eventBus { }` refuses invalid consumer defaults.** The mailbox capacity, the longest stall, the handling timeout
  and the retry policy of the `consumerDefaults` block are checked against the limits of the bus when it is built, by
  the rules a consumer is checked by, and an invalid one ends in a `ValidationException`. Until now such a bus was
  built, and every `Topic.consume` on it returned `Consumption.Invalid`, unless the consumer replaced the setting. A bus
  that only lowers `maximumMailboxCapacity` below the initial capacity of 64 is built as before, and its consumers set
  a capacity of their own ([#3](https://github.com/davils-com/konfetti/issues/3)).
- **The documentation says what konfetti does.** The KDoc of `Topic.events` names the `IllegalArgumentException` for
  invalid consumer settings, that of `Emitter` when it is bound on a closed bus, that of `testEventBus` what its
  time source measures, and that of `ConsumerBuilder` that `concurrency` always starts at 1
  ([#4](https://github.com/davils-com/konfetti/issues/4)).

## 2.1.1 - 2026-12-11

### Changed

- **2.1.1 is the first published release with the native targets.** The tag 2.1.0 exists, but its upload to
  `https://repo.davils.com/releases` failed and the release repository never takes a version twice, so 2.1.0 was
  never published. 2.1.1 publishes everything described for 2.1.0, the artifacts of `linuxX64`, `macosArm64` and
  `mingwX64` included. The API and the behaviour of every module are unchanged from 2.1.0.
- **konfetti builds on Kore 3.4.1.**
- **konfetti is built with Kreate 5.10.0, Gradle 9.9.4 and the pipeline of kotlin-workflow 2.0.3.** The unit suite
  gives Node.js 4 GiB of heap for the Wasm tests on every host, and `develop` is checked on macOS too, where
  kotlin-workflow runs the tests of `macosArm64` on an optional runner that holds nothing up.

## 2.1.0 - 2026-12-09

### Added

- **konfetti runs on Kotlin/Native.** `konfetti-core` and `konfetti-testing` are published for `linuxX64`,
  `macosArm64` and `mingwX64` beside `jvm` and `wasmJs`, with the same API and behaviour as on the other targets.
  Where the JVM counts with a `LongAdder`, the native targets count with an atomic of `kotlin.concurrent.atomics`, so
  the counts stay exact when the scope of the bus runs on several threads. The Kotest specs of `commonUnitTest` run on
  the native target of the host.
- **The Kotlin/Native toolchain is verified.** Kreate 5.8.3 resolves LLVM, the sysroots, libffi and lldb for all three
  hosts through the repository of its settings plugin, checks them against `gradle/verification-metadata.xml` and
  installs them before the compiler runs, which never downloads anything itself. The locks and the verification
  metadata are the same on Linux, macOS and Windows.

### Changed

- **konfetti builds on Kore 3.3.0**, the first release of Kore for the native targets.
- **konfetti is built with Kotlin 2.5.0 (Kotlin 2.5 language, API 2.4), Kreate 5.8.3 and the pipeline of
  kotlin-workflow 1.2.3.** The progressive mode requires the language of the newest compiler; the API stays at 2.4, so
  konfetti still runs with the standard library 2.4.21. The Wasm tests run on Node.js 24.22.1, the version Kotlin 2.5.0
  brings, verified against the signed `SHASUMS256.txt` of Node.js for every platform. A floor lifts the OpenTelemetry
  API that the Swift export tool of `macosArm64` brings along to 1.67.0.

## 2.0.0 - 2026-12-06

### Changed

- **Breaking: the logging API moved from kheck-api to kore-kheck.** `konfetti-core` depends on
  `com.davils:kore-kheck` of Kore 3.2.0 instead of `com.davils:kheck-api` 2.0.0, so `BusLogging.logger` and
  `BusLoggingBuilder.logger` take a `com.davils.kore.kheck.Logger`. Its Java module `com.davils.konfetti.core` requires
  `com.davils.kore.kheck` transitively instead of `com.davils.kheck.api`. The records, levels, fields and the topic
  `kheck.logging` that is silenced by default are those of 1.2.1.
- **konfetti builds on Kore 3.2.0.**
- **konfetti takes part in local development with Kreate 5.7.1.** A build of Kore or kheck installed with
  `kreateLocalPublish` on the same machine replaces the release; the pipeline runs kotlin-workflow 1.2.2, which
  removes the trust rule for local builds before every CI build.

### Migration

- The logging API moved from kheck-api to kore-kheck: replace the dependency `com.davils:kheck-api` with
  `com.davils:kore-kheck` 3.2.0 or later and the imports `com.davils.kheck.api` → `com.davils.kore.kheck`. A logger
  from kheck 3.0.0 or later implements this API.

## 1.2.1 - 2026-12-03

### Changed

- **konfetti builds on Kore 3.0.0.** Kore 3.0.0 removes `contained`; konfetti already contained every foreign callback
  with `isolated` or `attempted` since 1.2.0, so its API and behaviour are those of 1.2.0. Built again, the Wasm klib
  of `konfetti-core` links against Kore 3.0.0.
- **The entries of the version catalog are grouped and commented** after the layout of Kore.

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

- **Built with Kore 2.6.0.** The callbacks that do not suspend run inside `isolated` of Kore.
- **The observers of a bus are notified without building a list per observation.**
- **The handling timeout of a consumer covers its consume interceptors.**
  - An interceptor that waits before or after `proceed` can no longer hold a partition beyond the timeout.
  - `proceed` fails when it is called after its interceptor returned.
- **`OrderingKey.toString` escapes the key and shortens it to 64 characters.** `value` still holds the key itself.
- **A drain waits no longer than its caller allows.**
  - A second `drain` returns within its own timeout and abandons what is left.
  - After a timeout, the bus or the consumer waits at most as long again for its workers.
- **A throwing `isObserving` counts in `observerFailures`** and is logged like a throwing observer.
- **The dead letters hold at most `maximumBufferCapacity` envelopes when the limits of the bus are lower than 64.**
- **Warning for non-default entropy.** A bus whose entropy is not the secure default logs a warning when it is built.

### Fixed

- **A callback that throws a `CancellationException` is contained like any other failure.** The affected callbacks are
  observers, `isObserving`, the logger, publish interceptors, the entropy, the id generator, `orderBy`, header codecs
  and the builder of an `Emitter`. They run inside `isolated` of Kore 2.6.0, which turns such a cancellation into an
  `IllegalStateException` with the cancellation as its cause. Before, such a callback could:
  - end a worker in silence and stall its partition and its publishers;
  - count an envelope as delivered and as dropped;
  - leave a drain or a close hanging;
  - throw out of `publish`, `Emitter.emit` and `EventHeaders.get`.
- **Retained envelopes are dropped as detached or closed, and counted.** This applies to retained envelopes handed to
  a consumer that ends before its workers run, such as one whose owner had already ended. Before, they stayed received
  and were never settled.
- **A consumer attached while its topic closes or drains is closed with it.** It no longer keeps running on a closed
  topic.
- **A drain whose caller is cancelled abandons what is left and settles every envelope.**
  - For the bus, the state is closed and later drains return at once instead of waiting forever.
  - For a consumer, it is detached.
- **A drain settles accepted envelopes in a partition whose pump ended with the scope of the bus** before it reports
  `Completed`.
- **The count of published envelopes rises before the envelope is handed on,** so a topic never shows more dispatched
  and dropped envelopes than published ones.
- **A dead letter that a cancelled worker handed on is reported as dead-lettered, not also as dropped.** A worker that
  is already cancelled drops the envelope instead of dead-lettering it.
- **A failure that ends while the worker is cancelled settles the envelope as dropped,** not as skipped or
  dead-lettered.
- **A consumer whose owner scope ends no longer keeps its watch handle** after it ended in a race with its attachment.
- **A drop during a timed-out drain is always reported with `DropReason.Abandoned`.**
- **`Topic.events` finds a free consumer name** when configuration took the name it would use.
- **An id generator that throws no longer fails the publication.** The bus falls back to the generator of Kore and logs
  the failure.
- **An `orderBy` that throws is logged.**
- **Observers and the logger no longer run under the lock of the bus when a topic is declared.**
- **The text of the partition secret is redacted.**
- **A silenced topic keeps every record about it out of the log:** its declaration, its consumers, and the failures of
  observers and interceptors.
- **Silenced topic names are looked up by binary search,** so no set of names can make the lookup slow.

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
