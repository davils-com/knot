# Security Policy

## Supported Versions

Security fixes are released for the latest minor version of the current major release.

| Version | Supported |
|---------|-----------|
| 1.4.x   | Yes       |
| < 1.4   | No        |

## Reporting a Vulnerability

**Do not open a public issue for a security problem.**

Report it privately through GitHub's
[private vulnerability reporting](https://github.com/davils-com/knot/security/advisories/new),
or by email to development@davils.com.

Please include:

- the affected Knot version, module and target (JVM, or Wasm in which runtime),
- a description of the impact — what an attacker gains,
- the steps to reproduce it, ideally as a minimal Kotlin snippet or test,
- any mitigation you are already aware of.

We acknowledge a report within three working days and agree on a disclosure date with you.

## Scope

Knot is a library: it runs with the privileges of the application that uses it. It treats as untrusted the facts a
runtime reports about itself (the names of its system and architecture, its version, the user agent and the client
hints of a browser), the names and values of environment variables, dotenv texts and every declaration of an
environment, the failures and messages that reach a failure handler, the names of tasks, sinks and origins, and what
shutdown tasks, sinks, rules and renderers of the application do, and, in `knot-filesystem`, every path, file name,
link target, listing, archive, value of Web Storage and message of another tab, and, in `knot-configuration`, every
configuration text, include, environment override, secret reference, stored journal, history manifest, catalog lock
and value a `ConfigStorage` or a `SecretResolver` returns.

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
- an operation of the file system that reads, writes, lists or links anything outside the root of its mount, follows
  a link against the policy of its mount, or succeeds after the check of its path failed,
- a write of a whole file that leaves a mix of old and new content after a crash, or a `CreateNew` that replaces a
  file,
- an archive whose entry is read outside the archive, whose limits can be exceeded, whose entry is served without its
  CRC being checked, or that makes Knot use memory beyond `ZipLimits` and `ArchiveLimits`,
- a module other than `knot-filesystem-local` and `knot-filesystem-web` that touches storage outside a storage the
  application handed it, or a provider that touches it outside what the application mounted,
- a resolved secret of a configuration that appears in a written text, a history blob, a catalog file, a diagnostic,
  an event, `inspect` or a `toString`, or a secret reference that is resolved from the environment, an override or
  defaults,
- a configuration text, include, journal, manifest or catalog lock that makes Knot use memory or CPU beyond
  `ConfigurationLimits`, `StoreLimits` or `CatalogLimits`, or throw where a typed result is promised,
- a configuration write that a crash leaves between its old and its new state after recovery, a recovery that rolls
  back a write it did not journal, a lock failure that is ignored, or a corrupt history manifest that deletes history,
- a migration that loses a key the `Keep` policy keeps, or a catalog that accepts an edited released version, a
  lowered version, a missing migration or a field that is no longer secret,
- native code of `knot-filesystem-local` that uses a handle after it was closed, reads or writes outside a buffer, or
  throws across JNI.

The following are **not** vulnerabilities in Knot:

- a vulnerability in the JDK, Node.js, the Kotlin standard library or Kore — report those to the respective project,
- an application that logs the value it reads with `Environment.variable`; the value is returned as it is,
- an application that trusts `Environment.SYSTEM` although another part of the same process can change it,
- an application that trusts `Host.system` or `Host.architecture` from a browser: they are hints, see
  `DetectionSource.isAuthoritative`,
- a secret that an application keeps in Web Storage, which every script of the origin reads, including a
  configuration with a plaintext secret that `onPlaintextSecret = Allow` lets the store write there,
- what a `SecretResolver` of the application returns or where it reads it,
- an application that mounts a root it does not trust with `SymbolicLinkPolicy.Follow`,
- what a `FailureSink` of the application does with a crash report, such as where it writes it and how long it keeps
  it; a crash report holds messages and stack frames, so a sink that leaves the process may render them out with
  `RenderOptions`.

## Known Limitations

- `Environment.SYSTEM` reads the process live. On the JVM the environment is fixed when the process starts; under
  Node.js, code of the same process may change `process.env` at any time, and a built environment sees the change.
- The operating system and the platform of the running program are read once, on first use of
  `OperatingSystem.current` and `Platform.current`, and kept.
- On the `wasmJs` target the operating system is always `OperatingSystem.Wasm`, in a browser and under Node.js alike.
  `Host.current` tells the runtime and the machine behind it; `Platform.current` is the native platform under
  Node.js, Deno and Bun and `null` in a browser. In a browser there is no environment variable: `Environment.SYSTEM`
  is empty.
- A shutdown task that blocks a thread and ignores its cancellation keeps running after its budget; it is reported as
  abandoned. On the JVM the watchdog of a process installation halts the process when the whole shutdown overruns.
- On the JVM, `install` of `knot-shutdown` and `installUncaughtHandler` of `knot-failure` change state of the whole
  process: a shutdown hook, the default handler of uncaught exceptions and, while a shutdown runs, a timer thread.
  These are the only places where Knot touches the process; `knot-failure` never touches a file.
- The storm guard forgets the oldest windows once it tracks `FailureLimits.MAX_TRACKED_FINGERPRINTS` fingerprints, so
  a flood of distinct failures can be reported more often than `maxReports` per fingerprint.
- `@DavilsInternal` is a compile-time opt-in, not an access boundary. Kotlin `internal` is public in JVM bytecode:
  Java code and reflection reach internal declarations through their mangled names. On the module path the
  `module-info` of each module exports only packages with public API; on the class path every class is reachable.

- `knot-filesystem-local` confines operations without a race on Linux and macOS through `SecureDirectoryStream` and
  on Windows through native handles. A JDK without `SecureDirectoryStream` makes the provider refuse every operation as
  unsupported rather than fall back to paths. Creating a directory or a link on POSIX is staged and moved into place
  through handles; inside the root an empty directory can still be swapped by another process.
- A writer with `WriteMode.Replace` that lands between the claim and the commit of a `CreateNew` of another writer is
  overwritten; readers may see the empty placeholder of a `CreateNew` while it is written.
- Locks of the operating system are advisory on POSIX: a process that does not take them is not stopped. One table of
  locks is kept per process, because POSIX drops every lock of a file when any channel of the process on it closes.
- Disk calls of `knot-filesystem-local` run in the coroutine context the application gives the provider; without one
  they block the thread of the caller.
- The C++ of `knot-filesystem-local` is built and tested only on macOS and Windows runners; the provider works without
  it on Linux, and falls back to the watcher of the JDK where the native library cannot be loaded.
- `knot-filesystem-web` writes only where the browser offers `createWritable`; Safari before version 26 has none, so
  writes there are unsupported. Without `FileSystemHandle.move`, a move is a copy and a delete, which is not atomic.
- The configuration store writes several resources atomically only under the lock of its storage. On key-value
  storage in the browser that lock is a Web Lock; where Web Locks are missing, another tab is held off only by the
  compare-and-set of the generation head. Locks of `fileStorage` are as advisory as those of the file system.
- A configuration on key-value storage keeps one key per value: comments and the order of keys of the text are not
  kept there.
- Migrations and validation of a configuration are code of the application: a migration that throws fails the open
  with a typed result, but a migration that loops or blocks is not stopped.
- The catalog checks a raised version for breaking changes only when the previous schema is available, and it does not
  lock against two exports at the same time; a failed export leaves the files written before the failure and keeps
  the old `versions.lock`.
- A part of a deflated entry of an archive is served from one entry inflated in memory per open archive, bounded by
  `ZipLimits.maxInMemorySize`.

## Verifying a Release

Releases are published to `https://repo.davils.com/releases` and signed with the release key of Davils; its
fingerprint is published in this section with the first release, so a consumer can pin it as a `trusted-key` in its
own `gradle/verification-metadata.xml`. A release also carries a signed build provenance attestation made by the
GitHub Actions run that built it:

```bash
gh attestation verify knot-platform-jvm-1.0.0.jar --repo davils-com/knot --signer-repo davils-com/kotlin-workflow
```

Snapshots in `https://repo.davils.com/snapshots` are neither signed nor attested and are not meant for production.
