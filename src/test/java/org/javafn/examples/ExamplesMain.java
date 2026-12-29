package org.javafn.examples;

import org.javafn.examples.DomainTypes.Bar;
import org.javafn.examples.DomainTypes.Foo;
import org.javafn.examples.DomainTypes.HttpResponse;
import org.javafn.result.Failure;
import org.javafn.either.Either;
import org.javafn.result.DoubleResult;
import org.javafn.result.IntResult;
import org.javafn.result.IntResultBatch;
import org.javafn.result.LongResult;
import org.javafn.result.LongResultBatch;
import org.javafn.result.Result;
import org.javafn.result.Result.Oks;
import org.javafn.result.ResultBatch;
import org.javafn.result.ResultFold;
import org.javafn.result.Results;
import org.javafn.result.Try;
import org.javafn.result.VoidResult;
import org.javafn.utils.Expect;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static java.util.function.Predicate.not;

public class ExamplesMain {

    private static final Random RAND = new Random();

    public enum DomainError implements Failure.CustomFailure {
        INVALID_INPUT, FOO_NOT_FOUND, RANDOM_ERROR;

        @Override
        public String message() {
            return name();
        }

        public void doDomainSpecificLogging() {}
    }

    public static class DomainResource {
        public Foo readFoo(Object... args) { return new Foo(); }
        public void close() {}
        public void flush() {}
    }

    public static Result<Foo> doWork() {
        return Result.ok(new Foo());
    }
    public static Result<Bar> doWork(final Foo foo) {
        return Result.ok(new Bar());
    }
    public static IntResult getCount() {
        if (RAND.nextBoolean()) {
            return IntResult.ok(RAND.nextInt());
        } else {
            return IntResult.err(DomainError.RANDOM_ERROR);
        }
    }
    public static List<Foo> getClientFoos() {
        return IntStream.range(0, 20 + RAND.nextInt() % 20)
                .mapToObj(ignored -> new Foo())
                .toList();
    }

    public static void main(final String[] args) {

        //********************************************************************************
        // snips-start: result_creation
        final Result<Foo> ok = Result.ok(new Foo());
        final Result<Foo> err = Result.err("something went wrong");
        final Result<Foo> errFmt = Result.err("code %d, '%s' not found", 404, "report.txt");
        final Result<Foo> errEx = Result.err(new IllegalStateException("boom"));
        final Result<Foo> errEnum = Result.err(DomainError.INVALID_INPUT);

        // From a potentially null value (Result.Ok does not allow null)
        final Foo maybeNull = null;
        final Result<Foo> fromNullable = Result.ofNullable(maybeNull, "missing foo for id %d", 42);

        // Type-inference helper when Java infers Result.Ok<T> instead of Result<T>
        final Result<Foo> fromOptional = Optional.of(new Foo())
                .map(Result::okRes) // Result<Foo>, not Result.Ok<Foo>
                .orElseGet(() -> Result.err("not present"));
        // snips-end: result_creation

    }

    public static void variantInspect() {
        // snips-start: variant_inspect
        final Result<Foo> res = doWork();
        if (res instanceof Result.Ok<Foo> asOk) {
            final Foo foo = asOk.value();
            foo.doFooThings();
        } else if (res instanceof Result.Err<Foo> asErr) {
            final Failure err = asErr.value();
            System.err.println("Oh no! " + err.message());
        }
        // snips-end: variant_inspect
    }

    public static void optionalFromResult() {
        // snips-start: optional_view
        final Result<Foo> resFoo = doWork();
        final Foo foo = resFoo.opt().orElseGet(() -> new Foo(
                "Create default value if doWork produced an error"));
        final Result<Bar> resBar = doWork(foo);
        resBar.optErr().ifPresent(err ->
                System.err.println("An error was returned: " + err.message()));
        // snips-end: optional_view
    }

    public static void mappingResults() {
        // snips-start: mapping_results
        final Result<Bar> resBar = doWork()
                .map(Foo::updateState)
                .flatMap(foo -> doWork(foo))
                .withContext("while processing request");

        // Map errors directly, or transform both variants in one call
        final Result<String> summary = resBar
                .mapErr(err -> err.withContext("summary"))
                .map(err -> err, Bar::toString);

        // Recover with a fallback operation that can itself fail
        final Result<Bar> maybeRecovered = resBar.flatRecover(err -> {
            if (err.findFirst(DomainError.class).filter(DomainError.FOO_NOT_FOUND::equals).isPresent()) {
                return doWork(new Foo("Try again with good Foo"));
            }
            return Result.err(err);
        });
        // snips-end: mapping_results
    }

    // snips-start: escape_hatch
    public static Result<Bar> demoEscapeHatch() {
        final Foo foo; {
            final Result<Foo> maybeFoo = doWork();
            if (maybeFoo instanceof Result.Err<Foo> asErr) {
                return asErr.into();
            } else if (maybeFoo instanceof Result.Ok<Foo> asOk) {
                foo = asOk.value();
            } else {
                throw Expect.exhaustiveMatchOnSealedType(Result.class);
            }
        }
        // Use foo here.  maybeFoo is not in scope.
        foo.doFooThings();
        foo.updateState();
        return doWork(foo);
    }
    // snips-end: escape_hatch

    // snips-start: switch_expression
    public LongResult switchExpression() {
        final int intermediate;
        switch (getCount()) {
            case IntResult.Err asErr -> { return asErr.intoLong(); }
            case IntResult.Ok asOk -> intermediate = asOk.value();
            default -> throw Expect
                    .exhaustiveMatchOnSealedType(IntResult.class);
        }
        // For Java 21+, this is the preferred escape hatch syntax
        // (and the default branch is no longer needed).

        return LongResult.ok(intermediate + 1);
    }
    // snips-end: switch_expression

    public void consumeAndReduce() {
        // snips-start: consume_and_reduce
        doWork().consume(
                err -> System.err.println(err.message()),
                Foo::doFooThings);

        final Bar bar = doWork().reduce(
                err -> {
                    System.err.println(err.message());
                    return new Bar();
                },
                foo -> foo.safeBarGenerate("Both lambdas produce a Bar")
        );
        // snips-end: consume_and_reduce
    }

    public static void sideEffectsIfOkIfErr() {
        // snips-start: side_effects_ifok_iferr
        final Result<Foo> res = Result.ok(new Foo());

        final Result<Foo> updated = res
                .ifOk(v -> System.out.println("Ok: " + v))
                .ifErr(e -> System.err.println("Err: " + e.message()))
                .map(Foo::updateState);
        // snips-end: side_effects_ifok_iferr
    }

    public static void predicates() {
        // snips-start: predicates
        final IntResult r = IntResult.ok(10);

        // || semantics: true if not an ok, else predicate result
        final boolean okIfPositive = r.filter(i -> i > 0);

        // && semantics: false if not an ok, else predicate result
        final boolean okAndPositive = r.isOkAnd(i -> i > 0);

        // error-side equivalents
        final IntResult err = IntResult.err("bad");
        final boolean errMatches = err.filterErr(
                e -> e.message().contains("bad"));
        final boolean errAndMatches = err.isErrAnd(
                e -> e.message().contains("bad"));
        // snips-end: predicates
    }

    public static void recoverIf() {
        // snips-start: recover_if
        final IntResult recovered = IntResult.err("parse failed")
                .recoverIf(
                    e -> e.message().contains("parse"),
                    e -> 0);
        // snips-end: recover_if
    }

    public static void failIf() {
        // snips-start: fail_if
        final Result<Foo> checked = Result.ok(new Foo("hello"))
                .failIf(
                    not(Foo::isStateValid),
                    foo -> Failure.from("validation failed"));
        // snips-end: fail_if
    }

    public static void resultBatch() {
        // snips-start: result_batch
        final List<Result<Foo>> results = List.of(
                Result.ok(new Foo("A")),
                Result.err("boom"),
                Result.ok(new Foo("B")),
                Result.err("bang")
        );

        final ResultBatch<Foo> batch = results.stream().collect(Result.batch());
        // batch.errors() ==> ["boom", "bang"]
        // batch.oks() ==> [fooA, fooB]

        final Result<List<Foo>> folded = batch.fold();
        // folded -> Err(joined errors) because there were errors
        // snips-end: result_batch
    }

    public static void resultErrsOks() {
        // snips-start: result_errs_oks
        final Result<Foo> result1 = Result.ok(new Foo());
        final Result<Foo> result2 = Result.err("failed");

        final List<Foo> validFoos = Stream.of(result1, result2)
                .map(Result.Errs.map(e ->
                        e.withContext("During example")))
                .map(Oks.map(Foo::updateState))
                .map(Oks.failIf(
                        not(Foo::isStateValid),
                        foo -> Failure.from("invalid state")))
                .mapMulti(Oks.extractOr(e -> {
                    if (e.message().contains("fatal")) {
                        System.err.println(e);
                    } else {
                        System.out.println(e);
                    }
                }))
                .toList();
        // snips-end: result_errs_oks
    }

    public static void flatRecover() {
        final Object[] defaultValues = new Object[0];
        // snips-start: flat_recover
        doWork().recoverIf(err -> err.message().contains("missing"),
                        err -> new Foo(defaultValues));
        doWork().flatRecover(err -> err.message().contains("missing")
                ? Result.ok(new Foo(defaultValues))
                : Result.err(err));
        // snips-end: flat_recover
    }

    public static void tryUsage() {
        final DomainResource resource = new DomainResource();
        final Path configPath = Path.of("/etc/app/config.json");
        // snips-start: try_usage
        // Execute a throwing supplier -> Result<T>
        final Result<String> contents = Try.toGet(() -> Files.readString(configPath));
        final Result<Bar> maybeBar = Try.toGet(resource::readFoo)
                .map(Foo::safeBarGenerate);

        // Execute a throwing runnable -> VoidResult
        final VoidResult maybeFlushed = Try.to(resource::flush);

        // Wrap a throwing function for use in streams or flatMap
        final List<String> rawUris = List.of("https://javafn.org", "not a uri", "https://example.com");
        final ResultBatch<URI> uris = rawUris.stream()
                .map(Try.toMap(URI::create))
                .collect(Result.batch());

        // Primitive variants avoid boxing
        final List<Path> files = List.of(configPath);
        final LongResultBatch sizes = files.stream()
                .map(Try.toMapToLong(Files::size))
                .collect(LongResult.batch());
        // snips-end: try_usage
    }

    public static void tryToUse() {
        // snips-start: try_to_use
        final long failedCloses =
                getClientFoos().stream()
                .map(Foo::open)
                .map(Try.toUse(Closeable::close))
                .filter(VoidResult::isErr)
                .count();
        // snips-end: try_to_use
    }

    public static void tryExceptionTypesTodo() {
        // snips-start: try_exception_types_todo
        // TODO — Try cannot let you select which exception types to catch.
        // Document the recommended workaround (catch Exception, then inspect
        // except() / pattern-match on the wrapped exception). Show a worked
        // example of filtering Try results by exception type.
        // snips-end: try_exception_types_todo
    }

    public static void tryNamingTodo() {
        // snips-start: try_naming_todo
        // TODO — verify exact naming: toGet, toMap, toUse, to, and the
        // primitive variants. Cross-check against the production codebase.
        // snips-end: try_naming_todo
    }

    public static void eitherUsage() {
        // snips-start: either_usage
        // An export job runs either at a specific instant or on a recurring weekday.
        // Both alternatives are equally valid — this is a sum type, not error handling.
        final Either<Instant, DayOfWeek> schedule = Either.right(DayOfWeek.WEDNESDAY);

        // Compute the next run time regardless of which alternative we have.
        final Instant now = Instant.now();
        final Instant nextRun = schedule.reduce(
            instant -> instant.isAfter(now) ? instant : now.plusSeconds(86_400),
            day -> LocalDate.now()
                .with(TemporalAdjusters.nextOrSame(day))
                .atStartOfDay()
                .toInstant(java.time.ZoneOffset.UTC)
        );

        // Pattern match to describe the schedule
        final String description;
        if (schedule instanceof Either.Left<Instant, DayOfWeek> left) {
            final Instant instant = left.value();
            description = "One-time export at " + instant;
        } else if (schedule instanceof Either.Right<Instant, DayOfWeek> right) {
            final DayOfWeek dayOfWeek = right.value();
            description = "Recurring export on " + dayOfWeek;
        } else {
            throw Expect.exhaustiveMatchOnSealedType(Either.class);
        }
        System.out.println(description);

        // Same thing with a reduce
        final String sameDescription = schedule.reduce(
                instant -> "One-time export at " + instant,
                dayOfWeek -> "Recurring export on " + dayOfWeek);
        System.out.println(sameDescription);

        // Terminal side effect: dispatch by variant
        schedule.use(
            instant -> System.out.println("Scheduled at: " + instant),
            day -> System.out.println("Recurring on: " + day)
        );
        // snips-end: either_usage
    }

    public static void eitherDifferencesTodo() {
        // snips-start: either_differences
        // TODO — confirm any behavioral differences between Either and Result
        // beyond naming (e.g. of(...), toRightIf/toLeftIf, swap).
        // snips-end: either_differences
    }

    public static void resultBatchDetailedTodo() {
        // snips-start: result_batch_detailed
        // TODO — write a real-world "validate all fields and report every
        // error" example.
        // snips-end: result_batch_detailed
    }

    public static void intResult() {
        // snips-start: int_result
        final IntResult r = IntResult.ok(7);

        // Primitive-aware mapping and cross-type conversion (no boxing)
        final IntResult doubled = r.map(i -> i * 2);
        final LongResult widened = doubled.mapToLong(i -> i * 1_000L);
        final Result<String> formatted = widened.mapToObj(l -> "ms=" + l);

        // Box back to Result<Integer> when needed
        final Result<Integer> boxed = r.boxed();

        // Err conversions preserve the error across specialized result types
        final IntResult.Err err = IntResult.err("bad");
        final LongResult longErr = err.intoLong();
        // snips-end: int_result
    }

    public static void voidResult() {
        final DomainResource resource = new DomainResource();
        final File resourceFile = new File("");

        // snips-start: void_result
        final VoidResult resResourceClose = Try.to(resource::close);

        resResourceClose.ifOk(() -> System.out.println("Success"));
        resResourceClose.ifErr(e -> System.err.println("Failed to close resource: " + e.message()));
        // equivalently:
        resResourceClose.consume(
                err -> System.err.println("Failed to close resource: " + err.message()),
                () -> System.out.println("Success"));

        // failIf on VoidResult uses BooleanSupplier / Supplier<Failure>
        final VoidResult checked = resResourceClose
            .failIf(resourceFile::exists,
                    () -> Failure.from("Close should have deleted the file"));
        // snips-end: void_result
    }

    public static void primitiveDifferencesTodo() {
        // snips-start: primitive_differences_todo
        // TODO — confirm whether LongResult/DoubleResult have any methods
        // IntResult lacks (or vice versa) beyond the obvious type changes.
        // snips-end: primitive_differences_todo
    }

    public static void mapToPrimitiveTodo() {
        // snips-start: map_to_primitive_todo
        // TODO — document the mapToInt/mapToLong/mapToDouble conversion
        // matrix fully.
        // snips-end: map_to_primitive_todo
    }

    public static void failure() {
        // snips-start: any_error
        // From a string (plain or formatted)
        final Failure a = Failure.from("something went wrong");
        final Failure b = Failure.from("code %d, '%s' not found",
                404, "client_requested_file");

        // From an exception, or a custom Failure leaf (e.g. an enum or record implementing Failure.CustomFailure)
        final Failure c = Failure.from(new NumberFormatException("not a number"));
        final Failure d = DomainError.INVALID_INPUT;

        // Add context or join several errors into one
        final Failure contextual = b.withContext("while fetching report");
        final Failure combined = Failure.joined(a, contextual, c, d);
        final String msg = combined.message();

        // Turn any Failure into an Err Result (also failInt/failLong/failDouble/failVoid)
        final Result<String> fail = a.fail();

        // Inspect specific error implementations when needed
        if (c instanceof Failure.ExceptionFailure x) {
            x.error().printStackTrace();
        } else if (c instanceof DomainError de) {
            de.doDomainSpecificLogging();
        } else {
            System.err.println(c.message());
        }
        // snips-end: any_error
    }

    public static void failureExceptions() {
        // snips-start: failure_exceptions
        final Result<Foo> res = doWork();
        if (res instanceof Result.Err<Foo> asErr) {
            // SLF4J idiom: logger.error(asErr.message(), asErr.exceptionOrNull());
            System.err.println(asErr.message());
            asErr.exception().ifPresent(Throwable::printStackTrace);
        }
        // snips-end: failure_exceptions
    }

    public static void resultsHelpers() {
        //snips-start: results_helpers
        final Result<Foo> nonNull = Results.requireNonNull(new Foo());

        // Ok(42)
        final IntResult parsedI = Results.parseInt("42");
        final LongResult parsedL = Results.parseLong("42");
        final Result<Integer> decodedI = Results.decodeInt("0x2A");
        final Result<Long> decodedL = Results.decodeLong("0x2A");

        // Err
        final IntResult badI = Results.parseInt("zzz");
        final LongResult badL = Results.parseLong("zzz");
        final Result<Integer> badDI = Results.decodeInt("zzz");
        final Result<Long> badDL = Results.decodeLong("zzz");
        //snips-end: results_helpers
    }

    public static void resultBatchFromParts() {
        // snips-start: result_batch_from_parts
        // Validate multiple path segments, collecting every error before deciding success.
        final String relativePath = "home/user/Documents/report.txt";
        final List<String> parts = List.of(relativePath.split(
                Pattern.quote(File.separator)));

        final Result<Path> validated = parts.stream()
            .map(Result::ok)
            .map(Oks.failIf(
                    String::isBlank,
                    part -> Failure.from("path part must not be blank")))
            .map(Oks.failIf(
                part -> part.contains(".."),
                part -> Failure.from("path part cannot contain '..'")))
            // ...
            .collect(Result.batch())
            .reduce((errs, oks) -> errs.isEmpty()
                ? Result.ok(Path.of(relativePath))
                : Failure.joined(errs).fail());
        // snips-end: result_batch_from_parts
    }

    public static void resultBatchJobPattern() {
        // snips-start: result_batch_job_pattern
        // Collect a batch of file task results, then either report all errors or
        // keep the successful ones.
        List<Result<Foo>> tasks = List.of(
            Result.ok(new Foo("task-1")),
            Result.err("file not found"),
            Result.ok(new Foo("task-2")),
            Result.err("permission denied")
        );

        final ResultBatch<Foo> batch = tasks.stream().collect(Result.batch());

        if (batch.hasErrors()) {
            // Rollback: report all errors, drop the successes
            batch.oks().forEach(Foo::rollback);
            final Result<List<Foo>> aborted = Failure
                    .joined(batch.errors()).fail();
        } else {
            // Commit: all succeeded, use the oks
            final Result<List<Foo>> committed = Result.ok(batch.oks());
        }

        // Partial success: keep both successes and errors separately
        batch.oks().forEach(Foo::doFooThings);
        batch.errors().forEach(err ->
                System.err.println("Error: " + err.message()));
        // snips-end: result_batch_job_pattern
    }

    public static void resultBatchHttpResponse() {
        // snips-start: result_batch_http_response
        final HttpResponse response = getClientFoos().stream()
                .map(Foo::updateState)
                .map(foo -> foo.isStateValid()
                        ? Result.ok(foo)
                        : Result.<Foo>err(foo.name() + " is invalid"))
                .collect(Result.batch())
                .fold()
                .reduce(errs -> new HttpResponse().code(400).entity(
                        "The following errors were encountered fulfilling "
                                + "your request.  Please fix and try again: "
                                + errs.message()),
                        oks -> new HttpResponse().code(200).entity(oks));
        // snips-end: result_batch_http_response
    }

    private static List<Result<UUID>> randomResults() {
        return IntStream.range(0, 100)
                .<Result<UUID>>mapToObj(i -> RAND.nextBoolean()
                        ? Result.err("Simulating failure")
                        : Result.ok(UUID.randomUUID()))
                .toList();
    }

    public static void filterMapWithSideEffects() {
        // snips-start: filter_map_with_side_effects
        // Discard errors and keep only ok values
        final List<UUID> okOnly = randomResults().stream()
                .mapMulti(Oks.extract())
                .toList();

        // Keep ok values while handling each error as a side effect
        final List<UUID> validIds = randomResults().stream()
                .mapMulti(Oks.extractOr(err -> System.err.println("Error: " + err.message())))
                .toList();

        // Collect only the errors (discarding ok values)
        final List<Failure> errors = randomResults().stream()
                .mapMulti(Result.Errs.extract())
                .toList();
        // snips-end: filter_map_with_side_effects
    }

    // snips-start: result_fold_from_map
    public record UserProfile(
            UUID id,
            String username,
            int age,
            double score,
            Optional<LocalDate> renewalDate) {

        private static Result<String> field(final Map<String, String> fields, final String key) {
            final String val = fields.get(key);
            return val == null || val.isBlank()
                    ? Result.err("Missing required field '%s'", key)
                    : Result.ok(val);
        }

        public static Result<UserProfile> fromFields(final Map<String, String> fields) {
            final ResultFold fold = ResultFold.create();
            final ResultFold.Slot<UUID> id = fold.add(
                    field(fields, "id").flatMap(Try.toMap(UUID::fromString)));
            final ResultFold.Slot<String> username = fold.add(
                    field(fields, "username")
                            .failIf(u -> u.length() < 3, u -> Failure.from("username must be at least 3 chars")));
            final ResultFold.IntSlot age = fold.add(
                    field(fields, "age")
                            .flatMapToInt(Results::parseInt)
                            .failIf(a -> a < 0, a -> Failure.from("age must be non-negative")));
            final ResultFold.DoubleSlot score = fold.add(
                    field(fields, "score").flatMapToDouble(Try.toMapToDouble(Double::parseDouble)));
            final ResultFold.Slot<Optional<LocalDate>> renewalDate = fold.add(
                    fields.containsKey("renewalDate")
                            ? field(fields, "renewalDate")
                                    .flatMap(Try.toMap(LocalDate::parse))
                                    .map(Optional::of)
                            : Result.ok(Optional.empty()));
            fold.add(fields.containsKey("acceptedTerms")
                    ? VoidResult.ok()
                    : VoidResult.err("Terms must be accepted"));

            return fold.finish().flatMap(oks -> {
                if (oks.get(age) < 18 && oks.get(score) > 100.0) {
                    return Result.err("Score exceeds maximum allowed for minors");
                }
                return Result.ok(new UserProfile(
                        oks.get(id),
                        oks.get(username),
                        oks.get(age),
                        oks.get(score),
                        oks.get(renewalDate)));
            });
        }
    }
    // snips-end: result_fold_from_map
}
