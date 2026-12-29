# AGENTS.md

Guidance for AI coding assistants working in `javafn` (`org.javafn:javafn`).

---

## 1. Project Overview

`javafn` is a lightweight Java 17+ functional error-handling library inspired by Rust's `Result` and Scala's `Either`, built to feel like a natural extension of standard Java (alongside `Optional`).

### Core Modules & Packages
- **`org.javafn.result`** — Sealed `Result<OK>` sum type (representing a success/`Ok` value or a `Failure`) plus unboxed specializations (`IntResult`, `LongResult`, `DoubleResult`, `VoidResult`) sharing common contracts (`AnyResult`, `AnyErrVariant`).
  - **`Failure` & `FailureException`** — Composable, sealed error tree (`StringFailure`, `ExceptionFailure`, `EnumFailure`, `ContextualFailure`, `FailureSet`, plus `non-sealed` `CustomFailure` leaf extension point) with storage-time deduplication (`(xN)` occurrence counting) and native-Java `Throwable` materialization.
  - **`Try`** — Checked-exception bridges returning `Result` variants for seamless use in streams and lambdas.
  - **Batching & Folding** — `ResultBatch` (+ primitive/void variants) for product-type stream collection with bounded-memory failure deduplication, and `ResultFold` for accumulating multiple heterogeneous `Result` values into one combined outcome.
  - **`Results` (generated)** — Generated at build time into `build/generated/main/java` by `src/genSrc/java` (`genSrc` Gradle task), extracting JDK parsing utilities (e.g., `parseInt`, `parseLong`, `decode`) and rewriting throws to `Result` returns.
- **`org.javafn.either`** — Sealed `Either<L, R>` sum type for two equally valid representations without Ok/Err semantics.
- **`src/testFixtures`** — Framework-agnostic `ResultAssertions` and `EitherAssertions` (throws `AssertionError`, zero test-framework dependencies).

### Compatibility & Dependencies
- **Target bytecode:** **Java 17** (production consumers are pinned to Java 17). Never use post-17 language or standard-library features in `src/main`, `src/testFixtures`, or `src/genSrc`.
  - Note: `compileTestJava` and `test` currently enable `--enable-preview` in `build.gradle` (for `SwitchStatementPreview`), while main code stays strictly standard Java 17.
- **Minimal runtime dependencies:** Only `org.javafn:javafn-utils` at runtime; SpotBugs (`edu.umd.cs.findbugs.annotations`) and JetBrains (`@PrintFormat`) are `compileOnly`.
  - **Classpath quirk:** `edu.umd.cs.findbugs.annotations` (`@NonNull`, `@Nullable`) is `compileOnly` for `main` and `testFixtures`, and is **not** on `testCompileClasspath`. Do not use FindBugs annotations in `src/test/`.
- **No logging-framework assumptions:** Never depend on or prescribe SLF4J, Log4j2, JUL, or `System.Logger`. Expose clean primitives (`message()`, `exception()`, `exceptionOrNull()`) so callers integrate natively with any logger (e.g., SLF4J `logger.error(asErr.message(), asErr.exceptionOrNull());`, CLI `System.err.println(asErr.message()); asErr.exception().ifPresent(Throwable::printStackTrace);`).

---

## 2. Design Philosophy

1. **Compile-time, type-safe error handling:** Encode recoverable failure in return types (`Result<T>`) rather than unchecked exceptions or nullable returns. Prefer exhaustive sealed-type pattern matching (`if (res instanceof Ok<T> ok) ... else if (res instanceof Err<T> err) ... else throw Expect.exhaustiveMatchOnSealedType(...)`) over runtime-throwing unwraps (`expectOk` / `expectErr` are deprecated for removal).
2. **Errors for recovery, exceptions for exceptional state:**
   - Recoverable/expected failures (validation, I/O, parsing, domain failures) flow as `Result` / `Failure`.
   - True `java.lang.Error`s and unrecoverable bugs remain uncaught exceptions.
   - **Strict `Exception` boundary:** `javafn` catches and wraps `Exception`, never `Throwable`, so `java.lang.Error` (e.g., `OutOfMemoryError`, `AssertionError`) is never silently swallowed.
3. **Ergonomics first:**
   - Support both fluent pipelines (`map`, `flatMap`, `recover`, `mapMulti(Oks.extract())`) and imperative early-return blocks (`e.into()`, `e.intoInt()`, etc.) when pipelines become awkward.
   - Keep `null` out of `Result` (`Ok` and `Err` values are both non-null; `null` is rejected).
   - Provide unboxed primitive variants (`IntResult`, `LongResult`, `DoubleResult`, `VoidResult`) so numeric/stream hot paths avoid unnecessary boxing.
4. **Honest `Failure`, deduplication, & native Java `Throwable` mechanics:**
   - `Failure.message()` is human-readable plain ASCII (using `"  "` indentation and `"- "` bullets — no Unicode box-drawing/bullet symbols) and **never** embeds stack traces.
   - `CustomFailure` is strictly a **leaf** extension point; `javafn` owns all branch structure (`ContextualFailure`, `FailureSet`) and tree rendering.
   - **Storage-time deduplication:** `FailureSet`, `Failure.joined(...)`, `Failure.joining()`, `ResultFold`, and all `*ResultBatch` collectors collapse identical failures during collection using occurrence counts formatted as `(xN)` (e.g., `IOException: Connection refused (x1000)`). `ExceptionFailure` uses value equality on `(exceptionClass, exceptionMessage, causeClass, causeMessage)` (ignoring `Suppressed`). Single-unique `FailureSet`s render inline without a lone bullet.
   - Distinguish **honest observation** (`Optional<Exception> exception()` / `@Nullable Exception exceptionOrNull()` — empty/`null` for 0 real exceptions, exact unwrapped `Exception` for 1, stackless `FailureException` with `cause` + `Suppressed` for 2+) from **explicit throwing conversion** (`toException()` / `toRuntimeException()`).
   - Delegate stack-trace rendering to standard JVM `Throwable` mechanics: use `writableStackTrace = false` (`FailureException.stackless`) when wrapping real exception(s) via `cause` / `Suppressed`, and capture a stack trace only when fabricating an exception for a pure non-exception `Failure`.
5. **Versioning & deprecation policy:** Any minor version bump (e.g., `2.5.0`) is treated as breaking for downstream libraries recompiling against that branch; prefer `@Deprecated(forRemoval = true)` compatibility delegates where appropriate, and never delete deprecated public methods or bump versions unless explicitly instructed by the maintainer.

---

## 3. Coding Style & Conventions

Follow these conventions when writing or editing Java code in this repository:

- **Immutability & `final` everywhere:** Mark parameters, local variables, catch variables, and fields `final` wherever possible. Return unmodifiable copies (`List.copyOf(...)`) for collection fields/records.
- **Parameter naming when shadowing fields:** Prefix constructor/method parameters with an underscore (`_arg`) and assign directly (`arg = _arg;`) rather than writing `this.arg = arg;` — e.g.:
  ```java
  public FailureException(@NonNull final Failure _failure) {
      super(Objects.requireNonNull(_failure, "failure must not be null").message());
      failure = _failure;
  }
  ```
- **Nullability annotations (main & testFixtures):** Annotate public/package-private APIs with `@NonNull` and `@Nullable` (`edu.umd.cs.findbugs.annotations.*`) and validate non-null inputs explicitly (`Objects.requireNonNull(...)`). Annotate format strings with `@PrintFormat` (`org.intellij.lang.annotations.PrintFormat`).
- **Exhaustive sealed checks (Java 17):** Because Java 17 lacks finalized pattern-matching `switch`, terminate sealed `if / else if` chains with `else throw Expect.exhaustiveMatchOnSealedType(TheSealedType.class);` (from `org.javafn.utils.Expect`).
- **Early-return scope block idiom:** When unwrapping a `Result` imperatively, declare the target `final` variable outside a bare `{ ... }` block so the intermediate `Result` stays scoped tightly:
  ```java
  final Bar bar; {
      final Result<Bar> res = computeBar();
      if (res instanceof Result.Err<Bar> e) return e.into();
      else if (res instanceof Result.Ok<Bar> o) bar = o.value();
      else throw Expect.exhaustiveMatchOnSealedType(Result.class);
  }
  ```
- **Stream extraction idiom:** Prefer `stream.mapMulti(Result.Oks.extract())` / `Result.Errs.extract()` (or `extractOr(...)`) instead of `.filter(Result::isOk).map(...)`.
- **Indentation:** Standardize on **tabs** for new files (existing files contain a mix of tabs and 4-space indentation; avoid noisy whitespace-only diffs in untouched regions of existing files).
- **Parity across Result variants:** Changes to `AnyResult`, `AnyErrVariant`, or `Result` APIs typically need corresponding updates across `IntResult`, `LongResult`, `DoubleResult`, and `VoidResult` (and `ResultAssertions` / `ResultBatch` / `ResultFold` where applicable).
- **Testing style:**
  - Use JUnit 5 (`org.junit.jupiter.api.*`) with clear `@DisplayName` descriptions.
  - Organize large test suites into **separate top-level test classes** (e.g., `FailureTest`, `FailureTraversalTest`, `FailureFormattingTest`, `FailureExceptionTest`, `FailureDeduplicationTest`; `ResultTest`, `OkTest`, `ErrTest`, `ResultBatchTest`) rather than JUnit 5 `@Nested` inner classes.
  - Use `ResultAssertions` (`assertOk`, `assertErr`) and `EitherAssertions` in tests instead of deprecated `expect*` methods.
  - Keep `:compileTestJava` free of deprecation warnings (only use `@SuppressWarnings("removal")` on tests explicitly verifying deprecated compatibility behavior).

---

## 4. Build, Code Generation & Verification

- **Build & run all tests:** `./gradlew test` (automatically runs `:genSrc` before `:compileJava`).
- **Run targeted tests:** `./gradlew test --tests "org.javafn.result.FailureTest"`
- **Code generation (`src/genSrc/java`):**
  - `GenerateCore` downloads/parses JDK 17 sources (`JdkSourceDownloader` + JavaParser) and generates `build/generated/main/java/org/javafn/result/Results.java`.
  - Never hand-edit files under `build/generated/`; modify `src/genSrc/java/org/javafn/codeGen/` instead.
  - Note: Check whether local JDK source caching (e.g., `/tmp/jdk-src`) or network access is relevant when modifying `codeGen`.
- **Versioning & Publishing:** Version is defined in `gradle.properties` (`major`, `minor`, `patch`) and published to Sonatype Central Portal (signing runs only when `CI` env var is set).

---

## 5. `.ai/` Workspace Layout

- **`.ai/context/`** *(tracked, loaded on demand)* — Durable, topic-specific reference notes that don't need to be in every session's base prompt (e.g., codeGen internals, release checklist, architectural deep dives). Read files here only when working on the relevant area.
  <!-- Placeholder: list context docs here as they are added -->
- **`.ai/features/`** *(git-ignored via `.ai/features/.gitignore`)* — Local, ephemeral design docs and plans for active feature branches. Do not assume files here exist in clean checkouts, and do not force-add them to git.

---

## 6. Git & Workflow Policy

- **Do not manage git state:** Leave all mutating git operations (`commit`, `push`, `checkout`, `branch`, `merge`, `rebase`, `reset`, `stash`, etc.) to the maintainer unless explicitly asked. Read-only inspection (`git status`, `git diff`, `git log`) is fine.
- **Suggest commit points:** When completing a cohesive unit of work (e.g., an API change plus its tests), suggest a clean commit point and summary message for the maintainer to commit when ready.
