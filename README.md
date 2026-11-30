# Knot

Knot holds the system building blocks of Davils applications: the host and runtime a program runs on, its environment
variables, its coordinated shutdown, the handling of its unexpected failures, its file system and its configuration,
for Kotlin on the JVM and on WebAssembly (`wasmJs`). It reports through events on [konfetti](https://github.com/davils-com/konfetti) topics and
meters, spans and health in [kollect](https://github.com/davils-com/kollect), is built on
[Kore](https://github.com/davils-com/kore) and is published under the [Apache License 2.0](LICENSE).

| Module | Artifact | What it holds |
|---|---|---|
| `knot-platform` | `com.davils:knot-platform` | The host: runtime (JVM, browser, web workers, Node.js, Deno, Bun), system and architecture behind it, and the native platforms |
| `knot-environment` | `com.davils:knot-environment` | Environment variables: the `environment { }` DSL, dotenv texts, expansion, typed reads and declarative schemas |
| `knot-shutdown` | `com.davils:knot-shutdown` | The coordinated shutdown: phases, ordered tasks, budgets and, on the JVM, the shutdown hook, the fatal error trigger and the watchdog |
| `knot-failure` | `com.davils:knot-failure` | The failure handler: classification, storm protection, crash reports for sinks of the application and, on the JVM, uncaught exceptions |
| `knot-telemetry` | `com.davils:knot-telemetry` | The OpenTelemetry resource of the process for kollect: host facts, `OTEL_SERVICE_NAME` and `OTEL_RESOURCE_ATTRIBUTES` |
| `knot-filesystem-directories` | `com.davils:knot-filesystem-directories` | The storage directories of every operating system as host paths, usable without a file system |
| `knot-filesystem-core` | `com.davils:knot-filesystem-core` | The virtual file system: paths, globs, mounts, providers, a snapshot, change events, access rules, limits and a provider in memory |
| `knot-filesystem-local` | `com.davils:knot-filesystem-local` | The local disk (JVM): confined without a race, atomic and durable writes, locks and native watchers |
| `knot-filesystem-archive` | `com.davils:knot-filesystem-archive` | ZIP and JAR archives as read-only mounts, read by an own reader on every target |
| `knot-filesystem-web` | `com.davils:knot-filesystem-web` | The origin private file system of the browser and Web Storage with a prefix |
| `knot-filesystem-testing` | `com.davils:knot-filesystem-testing` | The contract every provider passes, a watch fake and a writer of valid and hostile ZIP archives |
| `knot-configuration-core` | `com.davils:knot-configuration-core` | Configuration without I/O: versioned `@Serializable` definitions, migrations, layers, environment overrides, secrets, schema validation and compatibility |
| `knot-configuration-store` | `com.davils:knot-configuration-store` | Live configurations on files, Web Storage or memory, with crash-safe journaled writes, history, rollback and watching |
| `knot-configuration-catalog` | `com.davils:knot-configuration-catalog` | Exported defaults, schemas and documentation with a lock that freezes every released version |
| `knot-configuration-testing` | `com.davils:knot-configuration-testing` | The migration, frozen-version and storage contracts, fakes of secret resolvers and key-value storage |
| `knot-testing` | `com.davils:knot-testing` | Host probes of every runtime, recording sinks and runtimes, failing and slow sinks and ready reports |
| `knot-bom` | `com.davils:knot-bom` | The bill of materials of every module |

Every module is a Kotlin Multiplatform library for `jvm` and `wasmJs`, written for Kotlin 2.4 or newer, except
`knot-filesystem-local`, a JVM library with native code for macOS and Windows. On the JVM it
requires JDK 25 and is a named Java module, such as `com.davils.knot.shutdown`. On Wasm it runs in the browser, in web
workers, under Node.js, Deno and Bun, and is tested under Node.js.

## Installation

Knot is published to the Davils repository, not to Maven Central. Declare it for the `com.davils` group only:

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
    implementation(platform("com.davils:knot-bom:1.4.0"))
    implementation("com.davils:knot-platform")
    implementation("com.davils:knot-environment")
    implementation("com.davils:knot-shutdown")
    implementation("com.davils:knot-failure")
    implementation("com.davils:knot-filesystem-local")
    implementation("com.davils:knot-configuration-store")
    testImplementation("com.davils:knot-testing")
    testImplementation("com.davils:knot-filesystem-testing")
    testImplementation("com.davils:knot-configuration-testing")
}
```

In a multiplatform project, declare it in `commonMain`; Gradle picks the artifact of each target. A Maven build names
the JVM artifacts directly, such as `com.davils:knot-shutdown-jvm`.

## Platform

```kotlin
val host = Host.current
host.runtime                  // Jvm, Browser, DedicatedWorker, SharedWorker, ServiceWorker, NodeJs, Deno, Bun
host.system                   // Linux, MacOs, Windows, Android, Ios, ChromeOs, FreeBsd or Unknown
host.architecture             // X64, Arm64, X86, Arm32 or Unknown
host.systemSource             // where the system comes from, such as Process or UserAgent
host.platform                 // linux-x86_64 under Node.js on Linux, null in a browser
host.runtime.isWeb            // true in a browser window and in every web worker
host.processId                // the id of the process, null in a browser
host.hostName                 // HOSTNAME or COMPUTERNAME if it is a host name, never asked of DNS

val detailed = Host.detailed()                 // asks Chromium for the architecture through client hints
val visitor = Host.detect(hostProbe { userAgent = request.userAgent })

Platform.requireCurrent()                      // throws on a machine without a native build
Platform.parse("windows-x86_64").operatingSystem
OperatingSystem.current                        // Wasm on every wasmJs runtime, the native system on the JVM
```

The same klib tells a browser tab, a web worker, Node.js, Deno and Bun apart without a build target of its own. A fact
from the JVM, `process` or `Deno.build` is authoritative; the client hints and the user agent of a browser are hints,
and Knot never derives a native platform from them. A system or an architecture that matches nothing is `Unknown` or
`null`: Knot never guesses, and a 32-bit machine never resolves to a 64-bit build.

## Environment

```kotlin
val environment = environment(base = Environment.SYSTEM) {
    dotenv(defaultsText)                     // a dotenv text the application read, never a file Knot opens
    layer(mapOf("APP_REGION" to "eu"))
    prefixed("APP_") {
        default("LOG_LEVEL", "info")         // only when nothing else sets APP_LOG_LEVEL
        variable("HOME", "/opt/app")         // wins over the base and every layer
        alias("TOKEN", "LEGACY_TOKEN")       // reads APP_LEGACY_TOKEN when APP_TOKEN is not set
        remove("DEBUG")
        require("TOKEN")
    }
    filter { excludePrefix("APP_INTERNAL_") }
    scope("APP_")                            // short names: variable("HOME") reads APP_HOME
    expand()                                 // ${NAME} and ${NAME:-default} in every value
    snapshot()                               // read the base and the layers once
}

environment.int("PORT")
environment.duration("TIMEOUT", max = 1.minutes)
environment.list("HOSTS")
environment.enum<Level>("LOG_LEVEL")
environment.requireValue("TOKEN", Converters.custom("token") { raw -> Token(raw) })
environment.toString()                      // {HOME=****, LOG_LEVEL=****, …}
```

A schema declares typed settings once and loads them at once:

```kotlin
object ServerSettings : EnvironmentSchema(prefix = "SERVER_", isStrict = true) {
    val port = int("PORT") {
        default = 8080
        description = "the port to listen on"
        accept("must be a port") { port -> port in 1..65_535 }
    }
    val token = string("TOKEN") {
        required()
        secret()
    }
}

val settings = ServerSettings.load(Environment.SYSTEM)
settings.require(ServerSettings.port)
ServerSettings.describe()                   // every setting with its type, default and description
```

Every declaration is checked once the block returns; a broken one throws a `ValidationException` of Kore that lists
every problem with a stable code of `EnvironmentViolationCodes` and never a value. Dotenv texts, expansions, lists and
schemas are bounded by `EnvironmentLimits`.

## Shutdown

```kotlin
val shutdown = shutdown(applicationScope) {
    name = "orders"
    gracePeriod = 30.seconds
    events = eventBus
    meters = meterRegistry
    announce { task("readiness") { action { readiness.down() } } }
    drain { task("http") { action { server.drain(remaining) } } }
    eventBus(eventBus)                           // drains the bus, then closes it
    release {
        closing("database", dataSource)
        task("cache") {
            after("database")
            timeout = 2.seconds
            action { cache.flush() }
        }
    }
}

val installation = shutdown.install {            // JVM only
    fatalErrors = FatalErrorPolicy.Exit()
    escalation = Escalation.Halt(after = 10.seconds)
}
installation.exit()                              // runs the shutdown and ends the process with its exit code
```

Phases run one after another, the tasks of a phase side by side after the tasks they wait on. A task that throws, runs
out of its budget or never ends is reported and never stops the shutdown; the report chooses the exit code. On the JVM,
`install` adds the shutdown hook, the fatal error trigger and the watchdog that halts an overrunning shutdown. The
`wasmJs` target has no such hooks: an application calls `shutdown.initiate()` itself, such as when a page is hidden or
a Node.js process receives a signal.

## Failures

```kotlin
val diskSink = FailureSink { report ->
    withContext(Dispatchers.IO) {
        Files.writeString(crashes.resolve(report.suggestedName), report.text)
    }
}

val failures = failures(applicationScope) {
    shutdown = applicationShutdown                // or exitThrough(installation) on the JVM
    classify { fatal<DatabaseCorruptedException>() }
    storm { maxReports = 20 }
    sinks {
        sink("disk", diskSink) { renderer = CrashReportRenderer.json() }
        sink("alerts", alertSink) { severities = setOf(FailureSeverity.Fatal) }
    }
}

failures.installUncaughtHandler()                 // JVM only
val job = applicationScope.launch(failures.coroutineHandler()) { work() }
failures.report(cause, FailureOrigin.Job("nightly-import"))
```

The failure handler never touches a file: a crash report reaches the disk, a log or a remote service only through a
`FailureSink` of the application. Reports come as plain text or JSON with every untrusted text escaped, and `RenderOptions` leave out
messages or stack frames for reports that leave the process. The storm guard suppresses repeats of the same
fingerprint, fatal failures run the shutdown exactly once after their report was written, and nothing a sink, a rule
or a renderer throws ever comes back as another failure.

## File system

The modules of `knot-filesystem` touch storage only where the application tells them to; `knot-configuration` touches it
only through the storage the application hands it.

### Storage directories

```kotlin
val directories = directories { application = "inventory" }
directories.path(StorageArea.Config)        // ~/.config/inventory, ~/Library/Application Support/inventory/config,
                                            // %APPDATA%\inventory\config
directories.systemPaths(StorageArea.Config) // $XDG_CONFIG_DIRS, /etc/xdg/inventory, %PROGRAMDATA%\inventory\config
directories.searchPaths(StorageArea.Data)   // the directory of the user first, then the shared ones

val settingsFile: HostPath = directories.path(StorageArea.Config).resolve("settings.yaml")
java.nio.file.Files.readString(settingsFile.toNioPath())     // no file system of Knot needed
```

`knot-filesystem-directories` only computes paths and depends on nothing of the file system, so an application can use
the directories of the operating system on their own. It follows the XDG Base Directory specification on Linux and the
BSDs, the conventions of macOS and of Windows, takes a portable root or overrides, and has the areas `Config`, `Data`,
`Cache`, `State`, `Logs` and `Runtime`. A variable such as `XDG_CONFIG_HOME` counts only when it is an absolute path;
the runtime directory never falls back to a shared temporary directory. A `HostPath` refuses `..`, control characters,
the names Windows reserves for devices and the namespaces of devices, and reads the drives, shares and long paths of
Windows.

### Mounts and providers

```kotlin
val files = fileSystem(applicationScope) {
    storage(directories)                                   // config://, data://, cache://, state://, logs://, runtime://
    mount(Scheme.of("project")) {
        local { root = HostPath.parse("/srv/project") }
        isReadOnly = false
        timeout = 10.seconds                               // every call of the provider is bounded
        access {
            deny("**/*.key")
            role("auditor") { allow("**", FileOperation.Read, FileOperation.List) }
        }
        limits { maxFileSize = 64L * 1024 * 1024 }
        ignore { name(".git", "build") }
    }
    mount(Scheme.of("scratch")) { memory() }
    opener(zipOpener())                                    // app://lib.zip!/docs/readme.md
}

files.writeText(Path.parse("config://inventory.yaml"), text)             // staged, flushed, renamed, directory flushed
files.readText(Path.parse("project://docs/readme.md"))
files.walk(Path.parse("project://"), Glob.parse("**/*.kt")).collect { entry -> }
files.watch(Path.parse("project://src")).getOrNull()?.collect { batch -> }
files.lock(Path.parse("state://index.lock"), timeout = 5.seconds)
files.readText(Path.parse("project://dist/tool.jar!/META-INF/MANIFEST.MF"))
```

Every operation answers with a `FileResult` that is either the value or a typed `FileFailure`, such as `NotFound`,
`AccessDenied`, `ConfinementBreach`, `LimitExceeded`, `Locked`, `Conflict`, `TimedOut` or `Unavailable`; expected
outcomes never throw. A path never leaves its mount, and access rules, ignore rules and limits are checked before a
provider sees a call. The snapshot keeps what the file system saw, change events arrive in batches and a subscriber that
falls behind gets `Resynchronized`, and every call of a provider runs with a timeout and a bulkhead.

- **Local disk** (`knot-filesystem-local`, JVM): every path is resolved name by name from an open handle of the root,
  so replacing a directory with a link never redirects an operation; links are followed only inside the root, or not at
  all. A whole file is written to a staging file created with owner-only permissions, flushed, renamed over its target
  and the directory flushed; `CreateNew` claims its name first. Locks are taken by the identity of a file with a
  timeout. Changes come from inotify on Linux, FSEvents on macOS and `ReadDirectoryChangesW` on Windows, through a
  small hardened C++ library.
- **Archives** (`knot-filesystem-archive`): ZIP and JAR archives are read by an own reader and inflater in common code,
  on every target, through the provider the archive lies on and never staged on a disk. The central directory is
  checked against every local header, every entry against its CRC-32, and entries, sizes, the compression ratio and the
  nesting depth against limits; a hostile entry is skipped and reported.
- **Browser** (`knot-filesystem-web`): `opfs()` mounts the origin private file system with atomic writes, Web Locks
  shared between tabs and change hints from other tabs.
- **Memory** (`knot-filesystem-core`): `memory()` for tests, caches and runtimes without a disk.

## Configuration

The modules of `knot-configuration` turn a `@Serializable` model into a versioned configuration: defaults, layers,
environment overrides, secrets, schema validation, migrations, live values and a crash-safe store. `-core` does no I/O,
so the same definition runs on a disk, in the browser or in memory.

```kotlin
@Serializable
class Server(
    @YamlComment("The port the server listens on.")
    @RequiresRestart
    val port: Int = 8080,
    val host: String = "localhost",
    val password: Secret? = null,                          // ${env:DB_PASSWORD} or ${file:db} in a text, never a value
)

val server = configuration<Server>("server") {
    version = 2
    migration(from = 1) {
        up { rename(JsonPointer.of("address"), "host") }
        down { rename(JsonPointer.of("host"), "address") }
    }
    policies { onUnknown = OnUnknown.Warn }
}

val store = configStore(applicationScope) {
    storage = fileStorage(files, root = Path.parse("config://"), state = Path.parse("state://configuration/"))
    secrets { resolver(environmentSecrets()); resolver(fileSecrets(files, Path.parse("secrets://"))) }
}

when (val opening = store.open(server) { environmentPrefix = "SERVER"; onCorrupt = OnCorrupt.Quarantine }) {
    is Opening.Opened -> {
        val config = opening.config
        config.value.collect { value -> }                  // a StateFlow of the merged, validated value
        config.update { value -> Server(port = 9090, host = value.host, password = value.password) }
        config.rollback()
    }
    is Opening.Invalid, is Opening.Corrupt, is Opening.TooNew, is Opening.Unavailable -> { }
}
```

- **Definitions and migrations** (`knot-configuration-core`): a definition has a version and a gap-less chain of
  migrations on typed JSON pointers, or typed ones from an old to a new model; a downgrade follows only reversible
  steps. The schema is derived from the model with kaml-schema and checked before decoding, with the exact line and
  column of every finding. `SchemaCompatibility` compares two versions of a schema and classifies the change as
  Compatible, RequiresMigration or Breaking.
- **Layers**: defaults, includes, the file of each scope, profiles, environment variables named `PREFIX_A__B` (lists
  and maps reachable by index and key, collisions reported when the definition is built) and overrides, with
  `!delete`, `@MergeByKey` and `@MergeAppend`. Writes go to one scope, keep every comment of the text and never
  contain a resolved secret.
- **Storage** (`knot-configuration-store`): `fileStorage` on any file system of Knot (local disk, OPFS, memory, a
  read-only archive), `keyValueStorage` on Web Storage with a prefix through `webStorageValues`, where every write
  switches all its keys at once, `memoryStorage()`, or an own `ConfigStorage`. A write of several resources runs under
  a lock with a write-ahead journal; after a crash the old or the new state holds. History, backup, restore, rollback
  and downgrade, collections of one file per item, multi-definition files through `at`, watching and optional
  coalescing of writes come with it, and corrupt files are failed, reset, restored or set aside.
- **Catalog** (`knot-configuration-catalog`): exports the defaults, the schema and Markdown documentation of every
  definition with `index.json` and a `versions.lock` that freezes every released version, and refuses a new version
  that lowers a version, edits a released one, lacks a migration or breaks compatibility.

## Testing

```kotlin
Host.detect(HostProbes.chromeOnAndroid).isMobile            // true
val sink = RecordingFailureSink()
val runtime = RecordingShutdownRuntime()                    // JVM: records hooks, timers, exits and halts
shutdown.install(runtime).exit()                            // throws ProcessExit instead of ending the JVM

ProviderContract(myProviderFixture, setOf(ProviderCapability.Write, ProviderCapability.Move)).checks()
    .forEach { check -> test(check.toString()) { check.run() } }  // every provider passes the same contract
val archive = zipArchive { file("../escape.txt", "x") }     // valid and hostile ZIP archives for tests

server.shouldHonourMigrationContract {                      // up, down, idempotence and unknown keys of every version
    text(version = 1, name = "old address", yaml = "\$version: 1\naddress: example.org")
    current(name = "defaults", value = Server())
}
catalog.shouldHonourFrozenVersions(previous)               // released versions stay as they were shipped
StorageContract(MyStorageFixture).checks()
    .forEach { check -> test(check.toString()) { check.run() } }  // every ConfigStorage passes the same contract
```

## Security

Knot assumes that what a runtime reports, the names and values of environment variables, dotenv texts, the failures
and messages that reach a failure handler, the names of tasks, sinks and origins, and every path, file name and archive
may come from an attacker. Every
input is bounded by a limit object before work grows with it, untrusted text is shown only through `SafeText` of Kore,
the value of an environment variable never appears in a message or a `toString`, and foreign code runs contained.
The file system fails closed: a path that would leave its root is refused, a write is atomic and durable, and an archive
is never extracted outside itself. Configuration texts are bounded before they are read and validated against their
schema, a secret is masked everywhere and a resolved one is never written back, and a write that a crash interrupts is
recovered to the old or the new state under the lock of its storage.
[SECURITY.md](SECURITY.md) describes the scope, the known limitations and how to report a vulnerability.

## Building

```bash
./gradlew check
```

It needs JDK 25 and network access: besides compilation with warnings as errors, Detekt over main and test sources, the
tests on the JVM and under Node.js, the process tests of the shutdown and coverage, it runs Trivy, the standards audit
and the Kreate assurance gate. [AGENTS.md](AGENTS.md) holds the rules every change follows and
[CONTRIBUTING.md](CONTRIBUTING.md) how a change gets in.

## License

Copyright 2026 Davils. Licensed under the [Apache License, Version 2.0](LICENSE).
