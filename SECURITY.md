# Security Policy

## Supported Versions

Security fixes are released for the latest minor version of the current major release.

| Version | Supported |
|---------|-----------|
| 4.0.x   | Yes       |
| < 4.0   | No        |

## Reporting a Vulnerability

**Do not open a public issue for a security problem.**

Report it privately through GitHub's
[private vulnerability reporting](https://github.com/davils-com/knot/security/advisories/new),
or by email to development@davils.com.

Please include:

- the affected Knot version, module and target (JVM, Kotlin/Native on which system, or Wasm in which runtime),
- a description of the impact — what an attacker gains,
- the steps to reproduce it, ideally as a minimal Kotlin snippet or test,
- any mitigation you are already aware of.

We acknowledge a report within three working days and agree on a disclosure date with you.

## Scope

Knot is a library: it runs with the privileges of the application that uses it. It treats as untrusted the facts a
runtime reports about itself (the names of its system and architecture, its version, the user agent and the client
hints of a browser), the names and values of environment variables, dotenv texts and every declaration of an
environment, the failures and messages that reach a failure handler, the names of tasks, sinks and origins, the
executables, arguments, working directories, variables and input of the commands handed to a `ProcessLauncher` and
everything a child process writes, and what shutdown tasks, sinks, rules and renderers of the application do.

The following are **in scope**:

- a reported name or a declaration that makes Knot use memory or CPU beyond `Limits` of Kore or `EnvironmentLimits`,
  or throw where its KDoc promises `null` or a violation,
- a name that resolves to a platform it does not describe, such as a 32-bit machine resolving to a 64-bit build,
- the value of an environment variable that appears in a message, a violation, a report or a `toString`,
- untrusted text that reaches a message or a `toString` unescaped, so it can forge log lines or control a terminal,
- a removed variable that can still be read through a built environment,
- a dotenv text or an expansion of references that makes Knot use memory or CPU beyond `EnvironmentLimits`,
- a native `Platform` derived from a source that is not authoritative, such as the user agent of a browser,
- a failure handler that writes a file, or that loses, repeats or re-enters a failure because a sink, a rule or a
  renderer of the application threw,
- a crash report, an event or a `toString` that shows a message or a stack frame unescaped, or a `toString` of a
  failure, a shutdown reason or a task outcome that shows the message of an exception,
- a shutdown that runs a task twice, runs it outside its budget without reporting it, or ends the process more than
  once,
- a log record of `knot-shutdown` or `knot-failure` that carries text of a caller, such as the name of a task, a sink
  or an origin, in its message instead of a field, that carries the message of a failure although neither
  `areMessagesLogged` nor `FailureLogging.Full` asked for it, that carries a text of a caller longer than
  `MAX_LOGGED_TEXT_LENGTH`, or a logger that throws an `Exception`, a cancellation included, and so changes a shutdown
  or what a failure handler does with a failure,
- a path that ends the process, the fatal error trigger, the handler of uncaught exceptions that hands on to it and
  the watchdog, that depends on the logger: a logger that throws an `Error` or blocks must not keep the process alive,
- a command that runs through a shell, an argument that reaches the child split, joined or changed, which on Windows
  means quoted against the rules of `CommandLineToArgvW`, or a batch file that runs on Windows,
- a child process that receives a variable its command did not declare, a descriptor or handle of the parent other
  than its three pipes, or an executable that was found in a relative directory of the `PATH`,
- a timeout, a cancelled caller, a cancelled scope or `terminate()` that leaves a descendant running that stayed in
  the process group or the Job Object of the child, or output kept beyond the output limit of a command,
- on Kotlin/Native, a signal or console handler that runs anything but the hand-over to its watcher thread, a signal
  the process ignored that Knot stops ignoring, or a previous handler that does not come back when the last hook is
  removed.

The following are **not** vulnerabilities in Knot:

- a vulnerability in the JDK, Node.js, the Kotlin standard library or Kore — report those to the respective project,
- an application that logs the value it reads with `Environment.variable`; the value is returned as it is,
- an application that trusts `Environment.SYSTEM` although another part of the same process can change it,
- an application that trusts `Host.system` or `Host.architecture` from a browser: they are hints, see
  `DetectionSource.isAuthoritative`,
- what a `FailureSink` of the application does with a crash report, such as where it writes it and how long it keeps
  it; a crash report holds messages and stack frames, so a sink that leaves the process may render them out with
  `RenderOptions`.
- what a kheck logger of the application does with a record, such as where it writes it and which secrets it masks;
  with `FailureLogging.Full` or `areMessagesLogged` the messages of failures reach it as the application asked.
- a `VirtualMachineError` or an `InterruptedException` that a logger throws and that reaches the caller, and a logger
  that blocks the thread that writes: as everywhere Kore's `isolated` contains foreign code, these are not contained,
  and the interrupt flag is set again; only the paths that end the process are guarded against them.

## Known Limitations

- `Environment.SYSTEM` reads the process live. On the JVM and Kotlin/Native the environment is fixed when the process
  starts unless native code of the same process changes it; under
  Node.js, code of the same process may change `process.env` at any time, and a built environment sees the change.
- The operating system and the platform of the running program are read once, on first use of
  `OperatingSystem.current` and `Platform.current`, and kept.
- On the `wasmJs` target the operating system is always `OperatingSystem.Wasm`, in a browser and under Node.js alike.
  `Host.current` tells the runtime and the machine behind it; `Platform.current` is the native platform under
  Node.js, Deno and Bun and `null` in a browser. In a browser there is no environment variable: `Environment.SYSTEM`
  is empty.
- A shutdown task that blocks a thread and ignores its cancellation keeps running after its budget; it is reported as
  abandoned. On the JVM the watchdog of a process installation halts the process when the whole shutdown overruns.
- On the JVM and Kotlin/Native, `install` of `knot-shutdown` and `installUncaughtHandler` of `knot-failure` change
  state of the whole process: a shutdown hook, on Kotlin/Native the handlers of `SIGTERM`, `SIGINT` and `SIGHUP` or the
  console control handler with a watcher thread, the default handler of uncaught exceptions and, while a shutdown runs,
  a timer thread. On Kotlin/Native a plain return from `main` runs no shutdown hook, and an unhandled exception ends the
  process after its handler ran, whatever `FatalErrorPolicy` says. These and the spawners of `knot-process` are the
  only places where Knot touches the process; `knot-failure` never touches a file.
- `knot-process` ends a tree by what the platform can see: on the JVM the descendants `ProcessHandle` lists when the
  end begins, on Linux and macOS the process group of the child, and on Windows its Job Object. A descendant that
  leaves the group, such as one that calls `setsid`, or that breaks away from the job survives. On Windows a graceful
  end is a forcible one, as on the JVM.
- On Linux and macOS the first launcher sets `SIGPIPE` of the process to ignored if it was at its default, as the JVM
  does, so that a child that closes its input fails a write instead of ending the application. `posix_spawn` is resolved
  through `dlsym` because Kotlin/Native does not bind all of it on either system; a C library without it fails every
  start closed. On Linux a descriptor that another thread of the same process opens without `O_CLOEXEC` while a child
  starts may reach the child where the C library cannot close every inherited descriptor; macOS closes every descriptor
  the child is not handed.
- The storm guard forgets the oldest windows once it tracks `FailureLimits.MAX_TRACKED_FINGERPRINTS` fingerprints, so
  a flood of distinct failures can be reported more often than `maxReports` per fingerprint.
- `@DavilsInternal` is a compile-time opt-in, not an access boundary. Kotlin `internal` is public in JVM bytecode:
  Java code and reflection reach internal declarations through their mangled names. On the module path the
  `module-info` of each module exports only packages with public API; on the class path every class is reachable.

## Verifying a Release

Releases are published to `https://repo.davils.com/releases` and signed with the release key of Davils; its
fingerprint is published in this section with the first release, so a consumer can pin it as a `trusted-key` in its
own `gradle/verification-metadata.xml`. A release also carries a signed build provenance attestation made by the
GitHub Actions run that built it:

```bash
gh attestation verify knot-platform-jvm-1.0.0.jar --repo davils-com/knot --signer-repo davils-com/kotlin-workflow
```

Snapshots in `https://repo.davils.com/snapshots` are neither signed nor attested and are not meant for production.
