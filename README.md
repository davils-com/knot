# Knot

Knot holds the system building blocks of Davils applications: the host and runtime a program runs on, its environment
variables, its coordinated shutdown, the handling of its unexpected failures and the child processes it starts, for
Kotlin on the JVM, on Kotlin/Native and on WebAssembly (`wasmJs`). The file system lives in
[katalog](https://github.com/davils-com/katalog) and the configuration in [konfig](https://github.com/davils-com/konfig),
both built on Knot. It reports through events on [konfetti](https://github.com/davils-com/konfetti) topics, meters,
spans and health in [kollect](https://github.com/davils-com/kollect) and structured logs through `kore-kheck`, the
logging API that [kheck](https://github.com/davils-com/kheck) implements, is built on
[Kore](https://github.com/davils-com/kore) and is published under the [Apache License 2.0](LICENSE).

| Module | Artifact | What it holds |
|---|---|---|
| `knot-platform` | `com.davils:knot-platform` | The host: runtime (JVM, Kotlin/Native, browser, web workers, Node.js, Deno, Bun), system and architecture behind it, and the native platforms |
| `knot-environment` | `com.davils:knot-environment` | Environment variables: the `environment { }` DSL, dotenv texts, expansion, typed reads and declarative schemas |
| `knot-shutdown` | `com.davils:knot-shutdown` | The coordinated shutdown: phases, ordered tasks, budgets and, on the JVM and Kotlin/Native, the shutdown hook, the fatal error trigger and the watchdog |
| `knot-failure` | `com.davils:knot-failure` | The failure handler: classification, storm protection, crash reports for sinks of the application and, on the JVM and Kotlin/Native, uncaught exceptions |
| `knot-process` | `com.davils:knot-process` | Child processes on the JVM and Kotlin/Native: commands without a shell, bounded in time and output, whole process trees ended on timeout or cancellation |
| `knot-testing` | `com.davils:knot-testing` | Host probes of every runtime, recording sinks and runtimes, failing and slow sinks, ready reports and a scripted process launcher |
| `knot-bom` | `com.davils:knot-bom` | The bill of materials of every module |

| Module | `jvm` | `linuxX64` | `macosArm64` | `mingwX64` | `wasmJs` |
|---|---|---|---|---|---|
| `knot-platform`, `knot-environment` | ✓ | ✓ | ✓ | ✓ | ✓ |
| `knot-shutdown`, `knot-failure`, `knot-testing` | ✓ | ✓ | ✓ | ✓ | ✓, without the process hooks |
| `knot-process` | ✓ | ✓ | ✓ | ✓ | - |

Every module is a Kotlin Multiplatform library written for Kotlin 2.4 or newer. On the JVM it requires JDK 25 and is a
named Java module, such as `com.davils.knot.shutdown`. On Kotlin/Native it runs on Linux x64, macOS on Apple silicon
and Windows x64. On Wasm it runs in the browser, in web workers, under Node.js, Deno and Bun, and is tested under
Node.js; a browser has no child processes, so `knot-process` has no Wasm target.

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
    implementation(platform("com.davils:knot-bom:4.1.0"))
    implementation("com.davils:knot-platform")
    implementation("com.davils:knot-environment")
    implementation("com.davils:knot-shutdown")
    implementation("com.davils:knot-failure")
    implementation("com.davils:knot-process")
    testImplementation("com.davils:knot-testing")
}
```

In a multiplatform project, declare it in `commonMain`; Gradle picks the artifact of each target. A Maven build names
the JVM artifacts directly, such as `com.davils:knot-shutdown-jvm`; the BOM manages their versions as well:

```xml
<!-- pom.xml -->
<repositories>
    <repository>
        <id>davils</id>
        <url>https://repo.davils.com/releases</url>
    </repository>
</repositories>

<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.davils</groupId>
            <artifactId>knot-bom</artifactId>
            <version>4.1.0</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.davils</groupId>
        <artifactId>knot-shutdown-jvm</artifactId>
    </dependency>
</dependencies>
```

## Platform

```kotlin
val host = Host.current
host.runtime                  // Jvm, Native, Browser, DedicatedWorker, SharedWorker, ServiceWorker, NodeJs, Deno, Bun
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
OperatingSystem.current                        // Wasm on every wasmJs runtime, the native system on the JVM and native
```

The same klib tells a browser tab, a web worker, Node.js, Deno and Bun apart without a build target of its own. A fact
from the JVM, Kotlin/Native, `process` or `Deno.build` is authoritative; the client hints and the user agent of a browser are hints,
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

val installation = shutdown.install {            // JVM and Kotlin/Native
    fatalErrors = FatalErrorPolicy.Exit()
    escalation = Escalation.Halt(after = 10.seconds)
}
installation.exit()                              // runs the shutdown and ends the process with its exit code
```

Phases run one after another, the tasks of a phase side by side after the tasks they wait on. A task that throws, runs
out of its budget or never ends is reported and never stops the shutdown; the report chooses the exit code. On the JVM
and Kotlin/Native, `install` adds the shutdown hook, the fatal error trigger and the watchdog that halts an overrunning
shutdown. On Kotlin/Native the hook runs on `SIGTERM`, `SIGINT` and `SIGHUP`, and on Windows on the console events;
a signal handler only wakes a watcher thread, a signal the process ignored stays ignored, and a plain return from
`main` runs no hook, unlike on the JVM. The `wasmJs` target has no such hooks: an application calls
`shutdown.initiate()` itself, such as when a page is hidden or a Node.js process receives a signal.

## Failures

```kotlin
val diskSink = FailureSink { report ->
    withContext(Dispatchers.IO) {
        Files.writeString(crashes.resolve(report.suggestedName), report.text)
    }
}

val failures = failures(applicationScope) {
    shutdown = applicationShutdown                // or exitThrough(installation) on the JVM and native
    classify { fatal<DatabaseCorruptedException>() }
    storm { maxReports = 20 }
    sinks {
        sink("disk", diskSink) { renderer = CrashReportRenderer.json() }
        sink("alerts", alertSink) { severities = setOf(FailureSeverity.Fatal) }
    }
}

failures.installUncaughtHandler()                 // JVM and Kotlin/Native
val job = applicationScope.launch(failures.coroutineHandler()) { work() }
failures.report(cause, FailureOrigin.Job("nightly-import"))
```

The failure handler never touches a file: a crash report reaches the disk, a log or a remote service only through a
`FailureSink` of the application. Reports come as plain text or JSON with every untrusted text escaped, and `RenderOptions` leave out
messages or stack frames for reports that leave the process. The storm guard suppresses repeats of the same
fingerprint, fatal failures run the shutdown exactly once after their report was written, and nothing a sink, a rule
or a renderer throws ever comes back as another failure.

## Processes

```kotlin
val launcher = processLauncher(applicationScope, Dispatchers.IO) { name = "git" }

val status = command("git") {
    arguments("status", "--porcelain=v2", "-z")
    workingDirectory = "/srv/repository"
    environment = environment(Environment.SYSTEM) { filter { include("PATH", "HOME") } }
    timeout = 30.seconds
}

when (val result = launcher.run(status)) {
    is ProcessResult.Exited -> parse(result.output)       // result.exitCode, result.error
    is ProcessResult.TimedOut -> retryLater()
    is ProcessResult.OutputExceeded -> refuse()
    is ProcessResult.NotStarted -> report(result.reason)   // NotFound, NotExecutable, Refused, Failed
}

val clone = launcher.start(command("git") { arguments("clone", "--progress", "--", url, target) })
clone.output.collect { chunk -> progress(chunk) }        // read while the process runs
clone.await()

val server = launcher.open(command("language-server") { argument("--stdio") })   // keeps its input open
server.write(request)                                     // false once the process no longer takes input
server.closeInput()
server.await()
```

A command never runs through a shell: every argument reaches the process as it is. The process receives only the
environment its command declares, a bare name is looked up only on the absolute directories of that `PATH`, and batch
files are refused on Windows. A timeout, cancelling the caller or `terminate()` asks the process and its descendants
to end and kills what still runs after the termination grace. The JVM starts processes with `ProcessBuilder`; Linux and
macOS use `posix_spawn` and give every child its own process group, and Windows uses `CreateProcessW`, hands the child
only its pipes and puts it into a Job Object, so that ending it ends its tree. `run` keeps the output up to the output limit of the
command and ends a process that writes more. `open` is for a process the application talks with: it runs without a time
limit unless `lifetime` sets one, every `write` reaches it as a whole and in order, and a process that does not read
holds the writer back. Events on the topic `knot.process` and the meters carry the program name
only, never arguments, variables or output.

## Logging

`knot-shutdown` and `knot-failure` write what happens in a shutdown and a failure handler as structured records to a
`Logger` of `com.davils:kore-kheck`, the logging API of [Kore](https://github.com/davils-com/kore). They depend on
`kore-kheck` alone; the application takes the logger from its own [kheck](https://github.com/davils-com/kheck) engine.
Without a `logging { }` block nothing is logged.

```kotlin
val shutdown = shutdown(applicationScope) {
    logging {
        logger = engine.logger("orders")    // Logger.None by default
        failures = FailureLogging.Type      // Type, or Full for the message and the stack
    }
}

val failures = failures(applicationScope) {
    logging {
        logger = engine.logger("orders")
        failures = FailureLogging.Type
        areMessagesLogged = false           // opt-in: knot.failure.message
    }
}
```

A second `logging { }` block in the same declaration is refused as `DUPLICATE`. Records go to a child of the logger,
made once per instance, so each gets its own level in the configuration of kheck:

| Logger | Records |
|---|---|
| `<logger>.shutdown` | Refused registrations with the names of their tasks that follow the rules of a name and the count of the others (Warn), the start of a shutdown with its reason, such as `process_exit` from the shutdown hook or `fatal_error` with the origin and the type of the error (Info), phases started and completed with the count of every outcome (Debug), completed tasks (Debug), failed, timed out and skipped tasks (Warn), abandoned tasks (Error), the end (Info, Warn when a task did not complete), a coordination that failed (Error) or was cancelled (Warn), written once the callers that wait for the shutdown are released; on the JVM and Kotlin/Native the escalation of the watchdog, written before the halt, which follows at the latest after `ShutdownLimits.MAX_ESCALATION_RECORD_WAIT` even when the logger blocks or throws an `Error` (Error), the uninstallation (Debug) and a hook that cannot be removed (Warn) |
| `<logger>.failure` | Reported failures (Warn, Error when fatal), ignored failures (Trace), crash reports a sink wrote (Debug), failed or late sinks (Warn), the first classification rule that throws (Warn, once per handler), a failing fatal action and a failing write of the reports (Error), on the JVM and Kotlin/Native a handler of uncaught exceptions that fails and a previous handler that fails (Warn, the first of each per installation), and the closing of the handler (Info) |

Messages are constant sentences; the details are fields. Failures follow OpenTelemetry with `error.type`, the simple
name of the type; the rest start with `knot.`, such as `knot.shutdown.name`, `knot.shutdown.reason`,
`knot.shutdown.source`, `knot.shutdown.task_names`, `knot.shutdown.invalid_task_names`, `knot.shutdown.task`, `knot.shutdown.phase`, `knot.shutdown.outcomes`,
`knot.shutdown.elapsed`, `knot.shutdown.timeout`, `knot.shutdown.exit_code`, `knot.failure.id`,
`knot.failure.origin`, `knot.failure.subject`, `knot.failure.severity`, `knot.failure.fingerprint`,
`knot.failure.suppressed`, `knot.failure.sink` and `knot.failure.message`. The names of tasks, sinks and origins and
the source of a request appear only as values of fields, never in a message, and a field from a caller or a failure is cut
to `ShutdownLimits.MAX_LOGGED_TEXT_LENGTH` or `FailureLimits.MAX_LOGGED_TEXT_LENGTH`, 1,024 characters, ending in `[cut]`.

The defaults are safe: `Logger.None`, failures by their type only and no messages. `FailureLogging.Full` attaches the
failure, so the logger writes its message and stack; `areMessagesLogged` adds the message of a reported failure as a
field. A failure the storm guard suppresses writes no record: the next reported failure of its fingerprint carries the
count in `knot.failure.suppressed`, unless `FailureLimits.MAX_TRACKED_FINGERPRINTS` windows held suppressed failures at
once and the guard had to forget that one; the meter and `FailureMetrics.suppressed` count every one. A disabled level costs one level check and allocates nothing. The logger is never
called under a lock of Knot. A logger that throws, a cancellation included, is contained, never changes a shutdown or
what the handler does with a failure, and is counted in `loggingFailures` of `Shutdown.metrics()` and
`FailureHandler.metrics()`. As everywhere with `isolated` of Kore, a fatal error of the platform or an
`InterruptedException` of the logger passes through and a logger that blocks blocks the thread that writes; the paths
that end the process, the watchdog, the fatal error trigger and the handler of uncaught exceptions, never depend on
the logger. A logger that reports a failure into its own failure handler while it writes is not called
again on that thread for the failure: the record is left out and counted in `loggingFailures`, so the two never
recurse.

An application that also hands its failures to the failure sink of kheck-core, `failureSink()`, logs every reported
failure twice: once as the record of the sink, with the failure as its cause, and once as the record of
`<logger>.failure`; keep one of them, or raise the level of `<logger>.failure` above Warn. The lifecycle helpers of
kheck-core, `logging(engine)` in a shutdown plan and `failureSink()`, never turn on this logging: `logging { }` with a
block is the only switch. When the application closes its logging in the phase `Flush`, as `logging(engine)` does, the
records after that, such as the end of the shutdown, go nowhere.

## Testing

```kotlin
Host.detect(HostProbes.chromeOnAndroid).isMobile            // true
val sink = RecordingFailureSink()
val runtime = RecordingShutdownRuntime()                    // JVM and native: records hooks, timers, exits and halts
shutdown.install(runtime).exit()                            // throws ProcessExit instead of ending the process
val launcher = ScriptedLauncher()
launcher.on("git", "status", result = TestProcessResults.exited(output = "clean"))
launcher.onOpen("server") { input.collect { line -> write(answerTo(line)) }; 0 }
launcher.commands                                           // every command it was asked to run
```

## Security

Knot assumes that what a runtime reports, the names and values of environment variables, dotenv texts, the failures
and messages that reach a failure handler and the names of tasks, sinks and origins may come from an attacker. Every
input is bounded by a limit object before work grows with it, untrusted text is shown only through `SafeText` of Kore,
the value of an environment variable never appears in a message or a `toString`, foreign code runs contained, and log
records carry text of callers and the messages of failures only as fields, the messages only on opt-in.
[SECURITY.md](SECURITY.md) describes the scope, the known limitations and how to report a vulnerability.

## Building

```bash
./gradlew check
```

It needs JDK 25 and network access: besides compilation with warnings as errors, Detekt over main and test sources, the
tests on the JVM, on the native target of the host and under Node.js, the process tests of the shutdown and of the launcher and coverage, it runs Trivy, the standards audit
and the Kreate assurance gate. [AGENTS.md](AGENTS.md) holds the rules every change follows and
[CONTRIBUTING.md](CONTRIBUTING.md) how a change gets in.

## License

Copyright 2026 Davils. Licensed under the [Apache License, Version 2.0](LICENSE).
