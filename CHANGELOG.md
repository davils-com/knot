# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 4.1.0 - 2027-01-02

### Added

- **Processes an application talks with.** `ProcessLauncher.open` starts a command and returns an
  `InteractiveProcess`, a `RunningProcess` whose standard input stays open: `write` sends bytes as a whole, in order
  and with back pressure and tells whether the operating system took them, and `closeInput` ends the input after what
  was written before. The process runs without a time limit unless `lifetime` sets one; the timeout of the command
  does not apply. An implementation of `ProcessLauncher` outside of Knot keeps compiling and refuses `open` until it
  supports it.
- **`ScriptedLauncher.onOpen` of `knot-testing`** lets a test play the other side of an opened process: the behaviour
  reads what the code under test writes, answers on either stream through its `ScriptedConversation` and returns the
  exit code.

### Fixed

- **A cancelled call leaves no process behind.** A caller of `ProcessLauncher` that was cancelled in the moment its
  process started lost the process, which then ran without a timeout, without its output being read and without a
  scope that ended it. Such a process is ended now before the cancellation is passed on.

## 4.0.1 - 2026-12-29

### Changed

- **Knot builds on Kore 3.5.0, konfetti 2.1.2, kollect 3.1.0, Kreate 5.12.2 and the pipeline of kotlin-workflow
  2.2.0.** The JVM variants of every module now declare `org.gradle.jvm.version` 25, so Gradle refuses Knot on an older
  JDK when it resolves the dependencies and not at run time. A constraint raises atomicfu to 0.33.0, so every target
  resolves the same version.
- Linux and macOS start processes and listen to termination signals through the same code. What `knot-process` and
  `knot-shutdown` do is unchanged ([#3](https://github.com/davils-com/knot/issues/3)).

### Fixed

- **`knot-bom` manages the `-jvm` artifact of every module**, such as `com.davils:knot-shutdown-jvm`, so a Maven build
  that imports it needs no version of its own for them ([#1](https://github.com/davils-com/knot/issues/1)).
- **The documentation says what Knot does.** The example of `command` in the README and the KDoc compiles, the
  declarations of `knot-process`, `ScriptedLauncher` and `TestProcessResults` name 4.0.0 as their first version, and
  the KDoc of the host, the environment, the shutdown and the failure handler covers Kotlin/Native. The KDoc of
  `Host.detect` names the order of the sources, that of `SettingDescription.toString` the text it returns and that of
  `ShutdownViolationCodes.DUPLICATE_TASK` when it is reported
  ([#2](https://github.com/davils-com/knot/issues/2)).

## 4.0.0 - 2026-12-11

### Added

- **Kotlin/Native.** Every module is built for `linuxX64`, `macosArm64` and `mingwX64` next to `jvm` and, except
  `knot-process`, `wasmJs`, and is published with a klib of every native target.
- **The process hooks of `knot-shutdown` and `knot-failure` on Kotlin/Native.** The `process` package,
  `installUncaughtHandler` and `exitThrough` move to the source set the JVM shares with Kotlin/Native. There the
  shutdown hook runs on `SIGTERM`, `SIGINT` and `SIGHUP`, through a self-pipe whose signal handler only writes one
  byte for a watcher thread, and on Windows on the console events; the process ends with 128 plus the number of the
  signal, as on the JVM. A signal the process ignored stays ignored, and the previous handlers come back when the
  last hook is removed. The unhandled exception hook of Kotlin/Native carries the handler of uncaught exceptions, a
  worker per scheduled action the watchdog, and `halt` calls `_exit`. A plain return from `main` runs no hook.
- **`ShutdownRuntime.Platform`**, the runtime of the real process on the JVM and on Kotlin/Native, and
  **`UncaughtHandler`**, the platform-neutral handler of uncaught exceptions that takes the origin, such as the name
  of a thread, and the exception.
- **Native host detection in `knot-platform`.** `HostRuntime.Native`, `DetectionSource.NativePlatform`, which is
  authoritative, and `isNative`, `nativeOsFamily` and `nativeArchitecture` of `HostProbe` and its builder: on
  Kotlin/Native `Host.current` reads the system, the architecture and the process id from the platform of
  Kotlin/Native. `HostProbes` of `knot-testing` gains `nativeOnLinux`, `nativeOnMac` and `nativeOnWindows`.
- **`knot-process`: the child processes of an application.** `processLauncher(scope, dispatcher) { }` creates a
  `ProcessLauncher` that runs a `Command` declared with `command(executable) { }`: its arguments, working directory,
  environment, input, timeout and output limit. `run` returns a `ProcessResult` of `Exited`, `TimedOut`,
  `OutputExceeded` or `NotStarted` with a `StartFailure`; `start` returns a `RunningProcess` whose `output` delivers
  what the process writes while it runs, with `await` and `terminate`. A command never runs through a shell, receives
  only the environment it declares and is bounded by `ProcessLimits`; a bare name is looked up only on the absolute
  directories of the `PATH` of the command, and batch files are refused on Windows. A timeout, a cancelled caller, a
  cancelled scope and `terminate` end the process together with its descendants, killing what still runs after the
  termination grace. Events on the topic `knot.process` and the meters `knot.process.runs`,
  `knot.process.duration`, `knot.process.running` and `knot.process.rejected_events` carry the name of the launcher
  and the program only. It starts processes on the JVM with `ProcessBuilder`, on Linux and macOS with `posix_spawn`
  and on Windows with `CreateProcessW` and a Job Object; it has no Wasm target, because a browser has no child
  processes.
- **`ScriptedLauncher` and `TestProcessResults` in `knot-testing`, on the JVM and Kotlin/Native.** A
  `ProcessLauncher` that answers commands with scripted results by program and leading arguments and records every
  command, for tests of code that runs processes. `RecordingShutdownRuntime`, `ProcessExit` and `ProcessHalt` are
  available on Kotlin/Native as well.

### Changed

- **Breaking: `ShutdownRuntime` no longer names `Thread`.** `uncaughtHandler` and `installUncaughtHandler` use an
  `UncaughtHandler` instead of a `Thread.UncaughtExceptionHandler`, `reportUncaught` takes the origin as a `String`
  instead of a `Thread`, and `RecordingShutdownRuntime.crash` takes the origin as well. The default runtime of
  `install`, `installUncaughtHandler` and `exitThrough` is `ShutdownRuntime.Platform`.
- **Breaking: `metricExporter` of `knot-shutdown` takes the `MetricExporter` of `kollect-otlp`.** kollect 3.0.0 moved
  the OTLP exporter out of `kollect-core`; `knot-shutdown` depends on `com.davils:kollect-otlp` and its Java module
  requires `com.davils.kollect.otlp` transitively.
- **`FatalErrorPolicy.Exit` matches the fatal errors of its platform** by default: `VirtualMachineError` on the JVM and
  `OutOfMemoryError` on Kotlin/Native, where an unhandled exception always ends the process.
- **`HostRuntime.isWasm` names the web runtimes**, so it is `false` for `Native` as for `Jvm`.
- **Knot builds on Kore 3.4.1, konfetti 2.1.1 and kollect 3.0.0**, with Kotlin 2.5.0 at language version 2.5 and API
  version 2.4, so it runs with Kotlin 2.4 or newer, with Gradle 9.9.4 and Kreate 5.10.0, and runs the pipeline of
  kotlin-workflow 2.0.3, which also runs the tests of `macosArm64` on macOS. The entries of the version catalog are
  grouped after the layout of Kore.
- **`knot-process` depends on `kotlinx-io-bytestring` 0.9.3** for the input and the output of processes; no other
  module does.

### Deprecated

- **`ShutdownRuntime.Jvm`**, now an extension of the companion on the JVM; use `ShutdownRuntime.Platform`.

### Fixed

- **A process installation arms its watchdog before the state of the shutdown says that it started**, so a caller
  that waits for `ShutdownState.ShuttingDown` always finds the watchdog armed.

### Migration

| 3.0 | 4.0 |
|---|---|
| `ShutdownRuntime.Jvm` | `ShutdownRuntime.Platform` |
| `Thread.UncaughtExceptionHandler { thread, cause -> }` for a `ShutdownRuntime` | `UncaughtHandler { origin, cause -> }` |
| `runtime.reportUncaught(thread, cause)` | `runtime.reportUncaught(thread.name, cause)` |
| `RecordingShutdownRuntime.crash(cause, thread)` | `RecordingShutdownRuntime.crash(cause, origin)` |
| `import com.davils.kollect.core.export.MetricExporter` | `import com.davils.kollect.otlp.export.MetricExporter`, with `com.davils:kollect-otlp` |
| `HostRuntime.isWasm` to tell "not the JVM" | `runtime != HostRuntime.Jvm && runtime != HostRuntime.Native`, or `isWasm` for the web runtimes |

A Java caller that read `ShutdownRuntime.Companion.getJvm()` calls `JvmRuntimesKt.getJvm(ShutdownRuntime.Companion)`
until it moves to `ShutdownRuntime.Companion.getPlatform()`; the binary signature of the accessor changed.

## 3.0.0 - 2026-12-06

### Changed

- **Breaking: the logging API moved from kheck-api to kore-kheck.** `knot-shutdown` and `knot-failure` depend on
  `com.davils:kore-kheck` of Kore 3.2.0 instead of `com.davils:kheck-api` 2.0.0, so `ShutdownLogging.logger`,
  `ShutdownLoggingBuilder.logger`, `HandlerLogging.logger` and `HandlerLoggingBuilder.logger` take a
  `com.davils.kore.kheck.Logger`. The Java modules `com.davils.knot.shutdown` and `com.davils.knot.failure` require
  `com.davils.kore.kheck` transitively instead of `com.davils.kheck.api`. The records, levels, loggers and fields are
  those of 2.1.0.
- **Knot builds on Kore 3.2.0, konfetti 2.0.0 and kollect 2.0.0**, which log through kore-kheck as well, so an
  application that uses them together needs no kheck-api any more.
- **Knot takes part in local development with Kreate 5.7.1.** A build of Kore, konfetti or kollect installed with
  `kreateLocalPublish` on the same machine replaces the release; the pipeline runs kotlin-workflow 1.2.2, which
  removes the trust rule for local builds before every CI build.

### Fixed

- **A coordination that fails at once never writes its record on the thread of the caller.** The handler that logs a
  failed coordination was registered after the coordination started, so a coordination that failed before that, such
  as one whose clock throws, ran the handler and the logger on the thread that called `Shutdown.initiate`, and a
  logger that blocked there kept the caller from ever returning. The coordination now starts only after its handler
  is registered, and the record is written where the coordination ends.

### Migration

- The logging API moved from kheck-api to kore-kheck: replace the dependency `com.davils:kheck-api` with
  `com.davils:kore-kheck` 3.2.0 or later and the imports `com.davils.kheck.api` → `com.davils.kore.kheck`. A logger
  from kheck 3.0.0 or later implements this API.

## 2.1.0 - 2026-12-03

### Added

- **Structured logging of a shutdown through kheck.** `shutdown { logging { logger = …; failures = … } }` writes refused
  registrations, with the valid names of their tasks and the count of the invalid ones, the start with its reason, the
  phases, every task by its outcome, the end and a broken coordination, written once the callers that wait for the
  shutdown are released, to the child `shutdown` of a kheck `Logger`. The start tells whether the shutdown hook or a
  fatal error started it, with the origin and the type of the error and, with `FailureLogging.Full`, the error itself.
  On the JVM it writes the escalation of the watchdog before the halt, which follows at the latest after the new
  `ShutdownLimits.MAX_ESCALATION_RECORD_WAIT` from a second timer even when the logger blocks or throws an `Error`, and
  the uninstallation of a process installation. The settings are `ShutdownLogging` with `FailureLogging.Type` or `Full`,
  in the new package `com.davils.knot.shutdown.log`.
- **Structured logging of a failure handler through kheck.** `failures { logging { … } }` writes reported failures,
  with the count the storm guard suppressed before each, ignored failures, the writes of the sinks, the first
  classification rule that throws, a failing fatal action, on the JVM the first failure of the handler of uncaught
  exceptions and of the handler before it, once per installation, and the closing to the child `failure` of the logger. The messages of failures appear only with `areMessagesLogged` or
  `FailureLogging.Full`. The settings are `HandlerLogging` in the new package `com.davils.knot.failure.log`.
- **`MAX_LOGGED_TEXT_LENGTH` in `ShutdownLimits` and `FailureLimits`.** Text of a caller or a failure in a log record,
  such as the source of a request, the origin of a fatal error, the kind and subject of an origin and the message of a
  failure, is cut to 1,024 characters and ends with `[cut]`; a surrogate pair is never split.
- **`loggingFailures` in `ShutdownMetrics` and `FailureMetrics`.** A logger that throws, a cancellation included, is
  contained and counted; it never changes a shutdown or what a handler does with a failure. A record that a logger
  causes on its own thread by reporting into its failure handler is left out and counted, so they never recurse. A
  disabled level costs one level check and allocates nothing.

### Changed

- **Knot builds on Kore 3.0.0, Konfetti 1.2.1 and Kollect 1.2.1.** Kore 3.0.0 removed `contained`: foreign code that
  does not suspend, such as converters, rules of a schema, classification rules, fatal error policies, observers of
  the topics and previous handlers of uncaught exceptions, now runs through `isolated`. `knot-shutdown` and
  `knot-failure` depend on `kheck-api` 2.0.0, the logging API of kheck, which reached them through Kollect already.
- **The entries of the version catalog are grouped and commented** after the layout of Kore.
- **The handle of a hook of `ShutdownRuntime.Jvm` throws when the JVM shuts down already.** `close` no longer swallows
  the `IllegalStateException` of `removeShutdownHook`; `ProcessInstallation.uninstall` contains it and logs it as a
  warning.

### Fixed

- **The storm guard keeps the suppressed counts it can.** When `FailureLimits.MAX_TRACKED_FINGERPRINTS` windows are
  tracked, it forgets an open window without suppressed failures before one with them; before, it forgot the oldest
  window and its count even when a window without a count was there. Only when every window holds suppressed failures
  is a count lost, as `FailureLimits` and `FailureStormBuilder` now document.
- **The handler of uncaught exceptions of a failure handler always hands the exception on.** The previous handler, which
  may be the fatal error trigger of a process installation, runs in a finally block; before, a `VirtualMachineError`
  while the failure handler took the exception skipped it.
- **A fatal error ends the process even when the previous handler of uncaught exceptions throws an `Error`.** The
  fatal error trigger of a process installation hands the failure on and then, in any case, runs the shutdown and
  ends the process; before, a `VirtualMachineError` of the previous handler, which `isolated` passes through, skipped
  the exit.
- **A cancellation thrown by foreign code that does not suspend no longer ends the caller.** A converter or a rule of
  `knot-environment`, a classification rule of `knot-failure`, the matcher of `FatalErrorPolicy.Exit` and a previous
  handler of uncaught exceptions on the JVM that throw a `CancellationException` count as a failure of that code, as
  every other exception does: the read is refused, the rule does not match, the failure is not fatal and the failure is
  still reported or the process still ends. Before, the cancellation escaped and silently ended the calling coroutine
  or the handler of uncaught exceptions.

## 2.0.0 - 2026-12-02

### Removed

- **The file system moved to [katalog](https://github.com/davils-com/katalog).** `knot-filesystem-directories`,
  `-core`, `-local`, `-archive`, `-web` and `-testing` are published as `katalog-directories`, `katalog-core`,
  `katalog-local`, `katalog-archive`, `katalog-web` and `katalog-testing` 1.0.0, in packages `com.davils.katalog.*`.
  Knot no longer depends on kontinuity and kotlinx-io and builds no native code.
- **The configuration moved to [konfig](https://github.com/davils-com/konfig).** `knot-configuration-core`, `-store`,
  `-catalog` and `-testing` are published as `konfig-core`, `konfig-store`, `konfig-catalog` and `konfig-testing`
  1.0.0, in packages `com.davils.konfig.*`. Knot no longer depends on kaml and kotlinx.serialization.
- **`knot-telemetry` is gone.** Its only declaration, `hostResource`, built the OTLP resource of the process for
  kollect; no Davils library called it. The modules that report telemetry, `knot-shutdown` and `knot-failure`, keep
  their meters, spans and health of kollect in the module itself. An application that depended on
  `com.davils:knot-telemetry` drops the dependency; `knot-bom` no longer constrains it, nor the modules that moved.

### Changed

- **Knot builds on Kore 2.5.2, Konfetti 1.1.3, Kollect 1.1.2, Kreate 5.6.3 and Gradle 9.9.3.** The new releases keep
  their API; nothing the remaining modules read, write or refuse changes.
- **The code and the tests are free of IDE inspection warnings.** The KDoc of `knot-shutdown` links `eventFlow`, the
  property it always meant, and the `module-info` of every module drops a suppression javac no longer needs; the API
  of every remaining module is unchanged from 1.4.0.

## 1.4.0 - 2026-11-30

### Added

- **`knot-filesystem`, the file system of Knot, ported from kide and hardened.** A group of six modules for the JVM
  and Wasm; only its providers touch storage, and only where the application mounts them.
- **`knot-filesystem-directories`: the storage directories of every operating system without a file system.**
  `directories { application = "…" }` resolves `Config`, `Data`, `Cache`, `State`, `Logs` and `Runtime` for the user
  after XDG on Linux and the BSDs and after the conventions of macOS and Windows, lists the directories every user
  shares for services, takes a portable root and overrides, and reads only absolute variables, naming refused ones
  without their values. A `HostPath` is an absolute path of POSIX or Windows, with drives, shares and long paths, that
  refuses `..`, control characters, device names and device namespaces and converts to and from `java.nio.file.Path`.
- **`knot-filesystem-core`: the virtual file system.** `fileSystem(scope) { mount(scheme) { … } }` with paths, archive
  layers (`!/`), globs matched by an own linear matcher, typed `FileResult`s, a provider SPI with capabilities to write,
  move, lock, watch, link and set permissions, a snapshot, batches of change events, access rules by role, ignore
  rules, `FileLimits` enforced on reading and writing, a timeout and a bulkhead on every call of a provider, one restart
  backoff for watchers, copies and moves across mounts that verify and report every partial failure, the topic
  `knot.filesystem`, the meters `knot.filesystem.*`, health, a task of the shutdown and a provider in memory.
- **`knot-filesystem-local`: the local disk on the JVM.** Paths are resolved name by name from an open handle of the
  root, so a swapped link never redirects an operation, and a failed check denies the operation. Whole files are written
  to an owner-only staging file, flushed, renamed and the directory flushed; `CreateNew` claims its name first. Locks
  are keyed by the identity of a file, one table per process, with a timeout. Watchers use inotify on Linux and a
  hardened C++ library for FSEvents on macOS and `ReadDirectoryChangesW` on Windows, which also confines the handles of
  Windows. A full disk is `LimitExceeded(StorageSpace)`. `storage(directories)` mounts every storage directory.
- **`knot-filesystem-archive`: ZIP and JAR archives on every target.** `zipOpener()` reads archives with an own reader
  and inflater, through ranged reads of the provider and without staging: Zip64, prepended data, the central directory
  checked against every local header, CRC-32 on every read, encrypted and unknown entries reported as unsupported,
  hostile names skipped with a reason, and `ZipLimits` against bombs.
- **`knot-filesystem-web`: the storage of the browser.** `opfsProvider { }` keeps files in the origin private file
  system with atomic writes, Web Locks shared by tabs and change hints from other tabs; `webStorage { prefix = "…" }`
  is a key-value area of `localStorage` or `sessionStorage` that sees only its prefix and follows other tabs.
- **`knot-filesystem-testing`: the contract every provider passes**, a fake of the watch capability and a writer of
  valid and hostile ZIP archives.
- **`knot-configuration`, the configuration of Knot, ported from kide and hardened.** A group of four modules for the
  JVM and Wasm; `-core` does no I/O, so one definition runs on a disk, in the browser or in memory. The settings of an
  application are no second API but storages of the same configuration.
- **`knot-configuration-core`: definitions, migrations and validation.** `configuration<T>(id) { version;
  migration(from) { up { }; down { } }; migrate<Old, New>(from) { }; policies { }; limits { }; validated() }` on
  `@Serializable` models, with a gap-less migration chain on typed JSON pointers and downgrades only along reversible
  steps; layers of defaults, includes, scopes, profiles, environment variables (`PREFIX_A__B`, lists and maps by index
  and key, collisions reported at definition) and overrides with `!delete`, `@MergeByKey` and `@MergeAppend`; `Secret`
  fields with `${env:…}` and `${file:…}` references trusted only from texts and never written back resolved; the schema
  of kaml-schema derived from the model and checked before decoding with exact locations; `SchemaCompatibility` with
  19 kinds of change classified as Compatible, RequiresMigration or Breaking; `@RequiresRestart` holding; a planner that
  writes texts with their comments; and rendering that fails closed with `UNWRITABLE` instead of throwing.
- **`knot-configuration-store`: live configurations on any storage.** `configStore(scope) { storage = … }.open(definition)`
  gives a `Config<T>` with a `StateFlow` value, `update`, `reset`, `reload`, `inspect` without secret values, history,
  `backup`, `restore`, `rollback` and `downgrade`, on `fileStorage` (any file system of Knot), `keyValueStorage` (Web
  Storage with a prefix through `webStorageValues`, all keys of a write switched at once by generations) or
  `memoryStorage()`. Writes of several resources run under the lock of the storage with a write-ahead journal and a
  crash leaves the old or the new state; the history manifest changes only under the lock and is set aside, never
  deleted, when corrupt. Corrupt files fail, reset, restore or move to quarantine, also on reload; collections keep one
  file per item; watching, optional coalescing that never fails silently, `fileSecrets` bounded before reading, the
  topic `knot.configuration`, the meters `knot.configuration.*`, health and a task of the shutdown.
- **`knot-configuration-catalog`: the catalog of an application.** `catalog(application) { entry(definition) }.plan(previous)`
  exports the defaults, the schema and Markdown documentation of every definition, `index.json` and a `versions.lock`
  that freezes the normalized schema of every released version, and refuses a lowered version, an edited released
  version, a missing migration and a breaking change with typed reasons; `write` writes nothing for a refused plan.
- **`knot-configuration-testing`: the contracts of the configuration**: the migration contract every definition with
  migrations passes, the frozen-version contract against a checked-in catalog, the storage contract every
  `ConfigStorage` passes, fakes of secret resolvers and key-value storage and storage that fails on demand.

### Changed

- **Knot reads and writes storage, but only in `knot-filesystem` and through the storage the application hands
  `knot-configuration`.** The rule that no module touches the disk now holds for every module outside the providers of
  the file system; the configuration store reads and writes only the `ConfigStorage` it is given.
- **Knot builds on kaml 1.1.0**, approved for `knot-configuration`, and adds the convention plugins
  `knot.serialization` and `knot.serialization-library`.

## 1.3.0 - 2026-11-27

### Added

- **`Host.processId` and `Host.hostName`.** A host with a process of its own, the JVM, Node.js, Deno or Bun, tells
  the id the operating system gave the process and the name of the machine from `HOSTNAME`, or else `COMPUTERNAME`.
  Knot never asks DNS and never reads a file for the name, and keeps it only when it is a host name of RFC 1123 of at
  most `PlatformLimits.MAX_HOST_NAME_LENGTH` characters; under Deno the variables are read only when the permission
  for them is already granted, so detection never prompts. A browser and a web worker have neither. Both facts take
  part in `equals`, but `toString` leaves them out. `HostProbeBuilder` declares them as `processId`,
  `hostNameVariable` and `computerNameVariable`.
- **`hostResource` names the process and the machine.** The resource of `knot-telemetry` carries `process.pid` and
  `host.name` of the semantic conventions where the host reports them.

## 1.2.0 - 2026-11-26

### Changed

- **`Environment.SYSTEM` reads the process environment through Kore 2.5.0.** Knot drops its copy of the platform code
  of the JVM and of Node.js and reads with `processVariable` and `processVariableNames`; a name no platform allows,
  such as an empty one or one with NUL, reads as unset instead of reaching the platform.
- **The budgets of a shutdown are `Deadline`s of Kore.** The grace period of a run and the budget of each task share one
  end on the time source of the shutdown; the reports are unchanged.
- **The shutdown and the failure handler take the guard of their critical sections from Kore**, instead of a copy of
  their own each.
- **Built with Kreate 5.5.2 and Gradle 9.9.2 on Kore 2.5.0, konfetti 1.1.0 and kollect 1.1.0**, with the version
  floors of the build tools raised.

## 1.1.0 - 2026-11-26

### Added

- **`knot-telemetry`, the resource of the process for kollect.** `hostResource(serviceName, attributes, environment,
  host)` builds the OpenTelemetry `Resource` of kollect from the host facts of `knot-platform` (`os.type`,
  `host.arch`, `process.runtime.name` and `process.runtime.version`), the variable `OTEL_RESOURCE_ATTRIBUTES` and the
  attributes of the caller, in rising precedence, and names the service by the argument, `OTEL_SERVICE_NAME` or
  `service.name`. The attribute list is read by hand, percent-decoded as strict UTF-8, bounded by the limits of
  kollect and refused with a constant message that never repeats a value.
- **A shutdown task for the metric exporter of kollect.** `metricExporter(exporter, flushTimeout, name)` stops the
  exporter in `ShutdownPhase.Flush`, so the last snapshot of every earlier phase leaves the process and every point
  stays accounted for.
- **Typed reads of data sizes and UUIDs.** `Environment.dataSize(name, min, max)` and `Environment.uuid(name)` and the
  schema settings `dataSize()` and `uuid()` read through the new converters of Kore 2.4.1.

### Changed

- **Built on Kore 2.4.1, konfetti 1.0.1 and kollect 1.0.1.**

## 1.0.0 - 2026-11-22

The first version of Knot: the system modules of kide as an open source library under the Apache License 2.0, for
Kotlin on the JVM and on `wasmJs`, built with Kreate 5.4.1 on Kore 2.3.2, konfetti 1.0.0 and kollect 1.0.0 and
published to `https://repo.davils.com`. The code comes from `kide-common-system` and is hardened on the way.

### Added

- **The build** of Knot with Kreate 5.4.1: one convention plugin per concern, strict dependency locking and
  verification, Detekt with every rule over main and test sources, Kover at 97 %, the API and semver check, Trivy,
  the standards audit of the HTML standard, RFC 9562 and Unicode, and the assurance gate.
- **`knot-platform`**: `OperatingSystem`, `Architecture` and `Platform` with the identifiers Kreate packages native
  binaries under, and `Host`, which detects the runtime (JVM, browser window, dedicated, shared and service workers,
  Node.js, Deno and Bun), the system and the architecture behind it with the source of each fact, the version of the
  runtime and whether a browser runs on a mobile device. `Host.detailed()` asks Chromium for the architecture through
  the high entropy client hints, `Host.detect(hostProbe { })` reads facts gathered elsewhere, such as the user agent
  of a request, and `PlatformLimits` bounds every reported fact.
- **`knot-environment`**: the `environment { }` DSL with layers of environments, maps and dotenv texts, overrides,
  defaults, removals, aliases, inclusion and exclusion filters, required variables, prefixed declarations, a scope,
  case-insensitive names, expansion of `${NAME}` and `${NAME:-default}`, snapshots and an optional POSIX grammar of
  names; typed reads such as `int`, `duration`, `enum`, `list` and `map` on Kore's converters; and declarative
  `EnvironmentSchema`s that load and check every setting at once and describe them without reading a value.
- **`knot-shutdown`**: the coordinated shutdown with five phases, tasks that run side by side after the tasks they wait
  on, a grace period, task timeouts, cancellation and abandonment, registrations at run time, exit codes, reports, a
  state flow, events on the topic `knot.shutdown`, meters, spans and health, and the tasks that drain and close a
  konfetti event bus. On the JVM, `install` adds the shutdown hook, the fatal error trigger and the watchdog that halts
  an overrunning shutdown, behind the `ShutdownRuntime` of the JVM.
- **`knot-failure`**: the failure handler with classification, a storm guard per fingerprint, crash reports handed to
  `FailureSink`s of the application in plain text or JSON, a flow of failures, events on the topic `knot.failure`,
  meters, spans, health, the tasks of a shutdown that drain and close it, and on the JVM the handler of uncaught
  exceptions and the exit through a process installation.
- **`knot-testing`**: host probes of every runtime, a recording sink, failing and slow sinks, test failures, ready
  shutdown reports and, on the JVM, a recording shutdown runtime.
- **`knot-bom`**: the bill of materials of every module.

### Changed

- Compared with `kide-common-system-platform`, types lost their `Kide` prefix, the environment moved into a module of
  its own and holds environment variables only, and the fake environment of the tests is replaced by the DSL. On the
  `wasmJs` target the operating system is `OperatingSystem.Wasm`, while `Platform.current` is the native platform of
  the machine behind Node.js, Deno and Bun.
- Compared with `kide-common-system-failure`, crash reports are no longer written to disk: a `FailureSink` of the
  application receives each report with a suggested file name, and keeping or deleting reports is the sink's choice.
  Failure ids are version 7 UUIDs, the storm guard keeps a bounded number of fingerprints without losing suppressed
  counts, failures of sinks, rules and renderers are contained, and a fatal failure ends the process exactly once.
- Compared with `kide-common-system-shutdown`, creating a shutdown has no effect outside it until `install` binds it to
  the JVM, the shutdown runs in children of the caller's scope, the number of tasks and dependencies is bounded, and a
  task that another one waits on cannot be unregistered.
- Logging was replaced by events, meters and spans; Knot has no logger.
