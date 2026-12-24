package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.intellij.lang.annotations.PrintFormat;
import org.javafn.utils.Expect;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;
import java.util.stream.Collector;

/**
 * An algebraic sum type that represents the possibly unsuccessful execution of an operation.
 * Similar to an Either in many languages, a Result wraps a value of type AnyError or of type OK,
 * but never both.  {@code null} is not a valid value for either case.
 * <pre>{@code
 * final String theUrl = "http://localhost:8080/example";
 * Result.ok(theUrl)
 *      .flatMap(Try.toMap(URL::new))
 *      .flatMap(Try.toMap(URL::openConnection))
 *      .flatMap(Try.toMap(URLConnection::getInputStream))
 *      .map(is -> new BufferedReader(new InputStreamReader(is)))
 *      .map(BufferedReader::lines)
 *      .ifErr(ex -> System.err.println("An exception occurred trying to fetch the url.  " + ex.message()))
 *      .ifOk(lines -> System.out.println("URL contents from demoResult: "
 *                  + lines.collect(Collectors.joining("\n"))));
 * }</pre>
 * This class is heavily inspired by Rust's Result type
 * <a href="https://doc.rust-lang.org/std/result/">https://doc.rust-lang.org/std/result/</a>.
 * One notable limitation is the lack of the {@code ?} operator.  There's nothing we can do about that.
 * The preferred pattern is to fluently chain operations on the result (or combine multiple
 * independent results with {@link ResultFold}), however there are times when
 * an escape hatch is necessary.  Our preferred pattern is this:
 * <pre>{@code
 * public Result<FinalType> testIt() {
 *     final IntermediateType i; {
 *         final Result<IntermediateType> res = doCompute();
 *         if (res instanceof Err<IntermediateType> e) return e.into();
 *         else if (res instanceof Ok<IntermediateType> o) i = o.value();
 *         else throw Expect.exhaustiveMatchOnSealedType(Result.class);
 *     }
 *     return ok(i.doFinalStep());
 * }
 * }</pre>
 * Notice that the result variable is contained within a scope block.  This is not required,
 * but it keeps scope clean.  The variable of interest is defined outside of the block and assigned
 * inside the {@code Ok} branch, while the {@code Err} branch returns early and the {@code else} branch
 * satisfies Java 17's definite-assignment check on the sealed type.
 *
 * @param <OK>  the type of value stored if this is an ok
 * @see Result.Err
 * @see Result.Ok
 */
public sealed interface Result<OK> extends AnyResult<OK, Result<OK>> permits Result.Err, Result.Ok {
    /**
     * Create a new {@link Ok} {@code Result} wrapping a successful non-null value.
     *
     * @param ok the non-null ok value
     * @param <OK> the ok value type
     * @return a new {@link Ok} wrapping {@code ok}
     */
    static <OK> @NonNull Ok<OK> ok(@NonNull final OK ok) {
        return new Ok<>(Objects.requireNonNull(ok));
    }
    /**
     * Create a new Result wrapping a successful non-null value, dropping type information
     * so that the return value is a Result, not an Ok.  This is necessary in a stream pipeline
     * where type inference is too strict.
     * <pre>{@code
     *  Optional.of(foo)
     *      .map(f -> Result.ok(foo)) // Ok<Foo>
     *      // Does not compile because Err<Foo> is not an Ok
     *      .orElseGet(() -> err("Not a foo"));
     * }</pre>
     * <pre>{@code
     *  Optional.of(foo)
     *      .map(f -> Result.okRes(foo))         // Result<Foo>
     *      .orElseGet(() -> err("Not a foo"));  // Result<Foo>
     * }</pre>
     * The alternative is to provide type hints, but this looks rough.
     * <pre>{@code
     *  Optional.of(foo)
     *      .<Result<Foo>>map(f -> Result.ok(foo))// Result<Foo>
     *      .orElseGet(() -> err("Not a foo"));   // Result<Foo>
     * }</pre>
     *
     * @param ok the non-null ok value
     * @param <OK> the ok value type
     * @return a new Ok Result typed as {@link Result}, not the more specific {@link Ok}
     * @see #res()
     */
    static <OK> @NonNull Result<OK> okRes(@NonNull final OK ok) {
        return ok(ok);
    }

    /**
     * Create a new {@link Err} {@code Result} wrapping an {@link AnyError}.
     *
     * @param err the error value
     * @param <OK> the ok value type
     * @return a new {@link Err} wrapping {@code err}
     */
    static <OK> @NonNull Err<OK> err(@NonNull final AnyError err) {
        return new Err<>(err);
    }
    /**
     * Create a new {@link Err} {@code Result} wrapping an {@link AnyError} with a formatted context message.
     *
     * @param err the error value
     * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @param <OK> the ok value type
     * @return a new {@link Err} wrapping {@code err} with context
     */
    static <OK> @NonNull Err<OK> err(
            @NonNull final AnyError err,
            @NonNull @PrintFormat final String contextFormat,
            final Object... args) {
        return new Err<>(err.withContext(contextFormat, args));
    }
    /**
     * Create a new {@link Err} {@code Result} from a formatted error message.
     *
     * @param errorMessage the format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @param <OK> the ok value type
     * @return a new {@link Err}
     */
    static <OK> @NonNull Err<OK> err(@NonNull @PrintFormat final String errorMessage, final Object... args) {
        return new Err<>(AnyError.from(errorMessage, args));
    }
    /**
     * Create a new {@link Err} {@code Result} wrapping a list of error messages.
     *
     * @param errorMessages the error messages
     * @param <OK> the ok value type
     * @return a new {@link Err}
     */
    static <OK> @NonNull Err<OK> err(@NonNull final List<String> errorMessages) {
        return new Err<>(AnyError.from(errorMessages));
    }
    /**
     * Create a new {@link Err} {@code Result} wrapping an exception.
     *
     * @param e the exception
     * @param <E> the exception type
     * @param <OK> the ok value type
     * @return a new {@link Err} wrapping {@code e}
     */
    static <E extends Exception, OK> @NonNull Err<OK> err(@NonNull final E e) {return new Err<>(AnyError.from(e));}
    /**
     * Create a new {@link Err} {@code Result} wrapping an exception with a formatted context message.
     *
     * @param e the exception
     * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @param <E> the exception type
     * @param <OK> the ok value type
     * @return a new {@link Err} wrapping {@code e} with context
     */
    static <E extends Exception, OK> @NonNull Err<OK> err(
            @NonNull final E e,
            @NonNull @PrintFormat final String contextFormat,
            final Object... args) {
        return new Err<>(AnyError.from(e, contextFormat, args));
    }
    /**
     * Create a new {@link Err} {@code Result} wrapping an enum value.
     *
     * @param e the enum value
     * @param <E> the enum type
     * @param <OK> the ok value type
     * @return a new {@link Err} wrapping {@code e}
     */
    static <E extends Enum<E>, OK> @NonNull Err<OK> err(@NonNull final E e) { return new Err<>(AnyError.from(e)); }
    /**
     * Create a new {@link Err} {@code Result} wrapping an enum value with a formatted context message.
     *
     * @param e the enum value
     * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @param <E> the enum type
     * @param <OK> the ok value type
     * @return a new {@link Err} wrapping {@code e} with context
     */
    static <E extends Enum<E>, OK> @NonNull Err<OK> err(
            @NonNull final E e,
            @NonNull @PrintFormat final String contextFormat,
            final Object... args) {
        return new Err<>(AnyError.from(e, contextFormat, args));
    }

    /**
     * Wrap a possibly-null value in a {@code Result}, returning {@link Ok} when non-null or {@link Err}
     * with the formatted message when {@code null}.
     *
     * @param maybeNull the possibly-null value
     * @param errorMessage the format string used if {@code maybeNull} is {@code null}
     * @param args optional format arguments
     * @param <OK> the ok value type
     * @return {@code ok(maybeNull)} if non-null, otherwise {@code err(errorMessage, args)}
     */
    static <OK> @NonNull Result<OK> ofNullable(@Nullable final OK maybeNull, @NonNull @PrintFormat final String errorMessage, final Object... args) {
        return maybeNull == null ? err(errorMessage, args) : ok(maybeNull);
    }

    @Override default Result<OK> res() { return this; }

    @Override default Result<OK> boxed() { return this; }

    /**
     * Collect a stream of {@link Result}s into a {@link ResultBatch}.
     *
     * @param <OK> the ok element type
     * @return a collector that generates a {@link ResultBatch}
     */
    static <OK> @NonNull Collector<Result<OK>, ?, ResultBatch<OK>> batch() {
        return ResultBatch.collector();
    }

    /**
     * Access the ok value or throw an exception if this result is not an Ok.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this Result is not actually an Ok
     * @deprecated Use exhaustive pattern matching ({@code instanceof Ok} / {@code instanceof Err}
     *     with {@link Expect#exhaustiveMatchOnSealedType(Class)}), {@link ResultFold},
     *     {@link Oks#extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default @NonNull OK expectOk() {
        throw new IllegalStateException("Expected Result to be an Ok instance, but it was not");
    }

    /**
     * Get the non-null ok value of this result wrapped in an {@link Optional}, or {@link Optional#empty()}
     * if this result is an {@link Err}.
     *
     * @return an {@link Optional} containing the ok value if this is an {@link Ok}, otherwise {@link Optional#empty()}
     */
    default @NonNull Optional<OK> opt() { return Optional.empty(); }

    /**
     * Perform the appropriate mapping operation on this Result.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return the result with the appropriate function applied
     * @param <NEWOK> the type of the ok after applying the function
     */
    <NEWOK> @NonNull Result<NEWOK> map(@NonNull Function<AnyError, AnyError> fnErr, @NonNull Function<OK, NEWOK> fnOk);

    @Override default @NonNull Result<OK> mapErr(@NonNull Function<AnyError, AnyError> fn) { return this; }
    @Override default @NonNull Result<OK> withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) { return this; }

    /**
     * Apply the mapping function to the ok value if this is an Ok, otherwise return this.
     *
     * @param fn the function to apply to an ok value
     * @return a new result with the ok mapped or this unmodified if this is an err
     * @param <Z> the new ok type
     */
    <Z> @NonNull Result<Z> map(@NonNull Function<OK, Z> fn);
    /**
     * Map the ok value to an unboxed {@code int} if this is an {@link Ok}, or propagate the error as an {@link IntResult.Err}.
     *
     * @param fn the function to apply to the ok value
     * @return an {@link IntResult} containing the mapped {@code int} or the existing error
     */
    @NonNull IntResult mapToInt(@NonNull ToIntFunction<OK> fn);
    /**
     * Map the ok value to an unboxed {@code long} if this is an {@link Ok}, or propagate the error as a {@link LongResult.Err}.
     *
     * @param fn the function to apply to the ok value
     * @return a {@link LongResult} containing the mapped {@code long} or the existing error
     */
    @NonNull LongResult mapToLong(@NonNull ToLongFunction<OK> fn);
    /**
     * Map the ok value to an unboxed {@code double} if this is an {@link Ok}, or propagate the error as a {@link DoubleResult.Err}.
     *
     * @param fn the function to apply to the ok value
     * @return a {@link DoubleResult} containing the mapped {@code double} or the existing error
     */
    @NonNull DoubleResult mapToDouble(@NonNull ToDoubleFunction<OK> fn);

    /**
     * Apply the supplied predicate to the wrapped ok value or return true if this is an err.
     * Semantically, {@code return (this instanceof Err || fn.test(ok))}
     * If you want {@code &&} semantics, use {@link #isOkAnd(Predicate)}
     * @param fn the predicate to apply to the ok value
     * @return true if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean filter(@NonNull Predicate<OK> fn) { return true; }

    /**
     * Apply the supplied predicate to the wrapped ok value or return false if this is an error.
     * Semantically, {@code return (this instanceof Ok && fn.test(ok))}
     * If you want {@code ||} semantics, use {@link #filter(Predicate)}
     * @param fn the predicate to apply to the ok value
     * @return false if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean isOkAnd(@NonNull Predicate<OK> fn) { return false; }

    @Override default @NonNull Result<OK> peek(@NonNull Consumer<Result<OK>> fn) {
        fn.accept(this);
        return this;
    }

    @Override default @NonNull Result<OK> ifErr(@NonNull Consumer<AnyError> fn) {
        return this;
    }

    /**
     * Apply the supplied consumer to the wrapped ok value, or if this is an error, perform no operation.
     * <strong>
     *     This function is used to achieve side effects.
     *     You are strongly encouraged to document the side effect if it involves mutating external state.
     * </strong>
     * In the most innocuous case, you're writing to a log.
     * In other cases, you could be modifying a collection, for example,
     * when comparing entries from a database and entries from some other source of truth,
     * collecting a delta as a side effect of some primary operation.
     * You could remove processed entries from a list, and then anything left over after the pipeline runs
     * are things that are not present in the other source.
     * @param fn the consumer to apply to the wrapped ok value, performing side effects
     * @return this, unmodified
     */
    default @NonNull Result<OK> ifOk(@NonNull Consumer<OK> fn) {
        return this;
    }

    /**
     * If this result is an err, apply the supplied predicate to determine if recovery is possible,
     * and if that returns true, apply the supplied mapping function to the err value
     * and return an ok result with the new value.
     * @param testFn the predicate to apply to the err value
     * @param mapFn the mapping function to apply to the err value
     * @return a new result with the err value mapped to an ok if this is an err and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default @NonNull Result<OK> recoverIf(@NonNull Predicate<AnyError> testFn, @NonNull Function<AnyError, OK> mapFn) { return this; }

    /**
     * If this result is an ok, apply the supplied predicate, and if that returns true, apply the
     * supplied mapping function to the ok value and return an err result with the supplied error.
     * @param testFn the predicate to apply to the ok value
     * @param mapFn the mapping function to apply to the ok value
     * @return a new result with the ok value mapped to an err if this is an ok and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default @NonNull Result<OK> failIf(@NonNull Predicate<OK> testFn, @NonNull Function<OK, AnyError> mapFn) { return this; }

    /**
     * If this result is an ok, apply the supplied predicate, and if that returns true, apply the
     * supplied mapping function to the ok value and return an err result, passing the message to {@link AnyError#from}.
     * @param testFn the predicate to apply to the ok value
     * @param mapFn the mapping function to apply to the ok value
     * @return a new result with the ok value mapped to an err if this is an ok and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default @NonNull Result<OK> failIfMsg(@NonNull Predicate<OK> testFn, @NonNull Function<OK, String> mapFn) { return this; }

    /**
     * If this result is an ok, apply the supplied predicate, and if that returns true, apply the
     * supplied mapping function to the ok value and return an err result, passing the exception to {@link AnyError#from}.
     * @param testFn the predicate to apply to the ok value
     * @param mapFn the mapping function to apply to the ok value
     * @return a new result with the ok value mapped to an err if this is an ok and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default @NonNull Result<OK> failIfEx(@NonNull Predicate<OK> testFn, @NonNull Function<OK, ? extends Exception> mapFn) { return this; }

    /**
     * Apply the supplied mapping function, which itself returns a {@link Result}, to this Result's err value
     * if it is an {@link Err}.
     * Comparable to {@link #flatMap(Function)}, except it operates on the {@link Err} value and returns a flat {@link Result}.
     *
     * @param fn a function that returns a {@link Result} with the same ok type as this {@code Result}
     * @return {@code this} if this {@code Result} is already an {@link Ok}, otherwise the result of applying {@code fn} to the err value
     */
    @NonNull Result<OK> flatRecover(@NonNull Function<AnyError, Result<OK>> fn);

    /**
     * Apply the supplied mapping function, which itself returns a {@link Result}, to this Result's ok value
     * if it is an {@link Ok}.
     * If the mapping function returns an {@link Err}, return that {@link Err} rather than a nested {@code Result<Result<NEWOK>>}.
     * In other words, whereas {@code map(fn)} would yield:
     * <pre>{@code
     * Result<Result<Foo>> res2 = res1.map(...);
     * }</pre>
     * this method flattens it to:
     * <pre>{@code
     * Result<Foo> res2 = res1.flatMap(...);
     * }</pre>
     * Comparable to {@link #flatRecover(Function)}, except it operates on the {@link Ok} value.
     *
     * @param fn a function that returns a {@link Result}
     * @return {@code this} (cast as {@code Result<NEWOK>}) if this {@code Result} is already an {@link Err},
     *         otherwise the result of applying {@code fn} to the ok value
     * @param <NEWOK> the type of the ok after mapping
     */
    <NEWOK> @NonNull Result<NEWOK> flatMap(@NonNull Function<OK, Result<NEWOK>> fn);

    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link IntResult},
     * or propagate this error as an {@link IntResult.Err}.
     *
     * @param fn the mapping function producing an {@link IntResult}
     * @return the resulting {@link IntResult}
     */
    @NonNull IntResult flatMapToInt(@NonNull Function<OK, IntResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link LongResult},
     * or propagate this error as a {@link LongResult.Err}.
     *
     * @param fn the mapping function producing a {@link LongResult}
     * @return the resulting {@link LongResult}
     */
    @NonNull LongResult flatMapToLong(@NonNull Function<OK, LongResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link DoubleResult},
     * or propagate this error as a {@link DoubleResult.Err}.
     *
     * @param fn the mapping function producing a {@link DoubleResult}
     * @return the resulting {@link DoubleResult}
     */
    @NonNull DoubleResult flatMapToDouble(@NonNull Function<OK, DoubleResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link VoidResult},
     * or propagate this error as a {@link VoidResult.Err}.
     *
     * @param fn the mapping function producing a {@link VoidResult}
     * @return the resulting {@link VoidResult}
     */
    @NonNull VoidResult flatMapToVoid(@NonNull Function<OK, VoidResult> fn);


    /**
     * Apply the appropriate mapping function and return the resulting value.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return a value of some common type, produced by applying the appropriate mapping function
     * @param <Z> the result type
     */
    <Z> Z reduce(@NonNull Function<AnyError, Z> fnErr, @NonNull Function<OK, Z> fnOk);

    /**
     * Call the appropriate side effect producing function and do not return anything.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     */
    void consume(Consumer<AnyError> fnErr, Consumer<OK> fnOk);

    /**
     * A {@link Result} variant wrapping an {@link AnyError}, obtained via {@link Result#err(AnyError)} and its overloads.
     *
     * @param <OK> the phantom ok value type
     * @param value the wrapped {@link AnyError}
     */
    record Err<OK>(@NonNull AnyError value) implements Result<OK>, AnyErrVariant {

        @Override public boolean isErr() { return true; }

        @Override public @NonNull String message() { return value.message(); }
        @Override public @NonNull Optional<Exception> exception() { return value.exception(); }
        @Override public @NonNull Exception toException() { return value.toException(); }
        @Override public @NonNull RuntimeException toRuntimeException() { return value.toRuntimeException(); }
        @Deprecated(forRemoval = true)
        @Override public @NonNull Exception except() { return value.except(); }
        @Deprecated(forRemoval = true)
        @Override public @NonNull RuntimeException exceptUnchecked() { return value.exceptUnchecked(); }
        @Deprecated(forRemoval = true)
        public @NonNull Err<OK> join(final @NonNull AnyError that) { return err(value.join(that)); }

        @Override public <Z> @NonNull Err<Z> into() { return err(value); }

        @Override public @NonNull IntResult.Err intoInt() { return IntResult.err(value); }
        @Override public @NonNull LongResult.Err intoLong() { return LongResult.err(value); }
        @Override public @NonNull DoubleResult.Err intoDouble() { return DoubleResult.err(value); }
        @Override public @NonNull VoidResult.Err intoVoid() { return VoidResult.err(value); }

        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { fn.accept(value); return false; }
        @Deprecated(forRemoval = true)
        @Override public @NonNull AnyError expectErr() { return value; }

        @Override public @NonNull Optional<AnyError> optErr() { return Optional.of(value); }

        @Override public <Q> @NonNull Result<Q> map(
                @NonNull final Function<AnyError, AnyError> fnErr,
                @NonNull final Function<OK, Q> fnOk) {
            return err(fnErr.apply(value));
        }

        @Override public <Z> @NonNull Result<Z> map(@NonNull final Function<OK, Z> fn) { return into(); }
        @Override public @NonNull IntResult mapToInt(@NonNull final ToIntFunction<OK> fn) { return IntResult.err(value); }
        @Override public @NonNull LongResult mapToLong(@NonNull final ToLongFunction<OK> fn) { return LongResult.err(value); }
        @Override public @NonNull DoubleResult mapToDouble(@NonNull final ToDoubleFunction<OK> fn) { return DoubleResult.err(value); }

        @Override public @NonNull Err<OK> mapErr(@NonNull final Function<AnyError, AnyError> fn) { return err(fn.apply(value)); }
        @Override public @NonNull Err<OK> withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) {
            return err(value.withContext(msgFormat, args));
        }

        @Override public boolean filterErr(@NonNull final Predicate<AnyError> fn) { return fn.test(value); }

        @Override public boolean isErrAnd(@NonNull final Predicate<AnyError> fn) { return fn.test(value); }

        @Override public @NonNull Result<OK> ifErr(@NonNull final Consumer<AnyError> fn) {
            fn.accept(value);
            return this;
        }

        @Override public @NonNull Result<OK> recoverIf(@NonNull final Predicate<AnyError> testFn, @NonNull final Function<AnyError, OK> mapFn) {
            if (testFn.test(value)) {
                return ok(mapFn.apply(value));
            }
            return this;
        }

        @Override public <Z> @NonNull Result<Z> flatMap(@NonNull final Function<OK, Result<Z>> fn) { return into(); }
        @Override public @NonNull IntResult flatMapToInt(@NonNull Function<OK, IntResult> fn) { return intoInt(); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull Function<OK, LongResult> fn) { return intoLong(); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull Function<OK, DoubleResult> fn) { return intoDouble(); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull Function<OK, VoidResult> fn) { return intoVoid(); }

        @Override public @NonNull Result<OK> flatRecover(@NonNull final Function<AnyError, Result<OK>> fn) {
            return fn.apply(value);
        }

        @Override public <Z> Z reduce(@NonNull final Function<AnyError, Z> fnErr, @NonNull final Function<OK, Z> fnOk) {
            return fnErr.apply(value);
        }
        @Override public void consume(@NonNull final Consumer<AnyError> fnErr, @NonNull final Consumer<OK> fnOk) {
            fnErr.accept(value);
        }
    }

    /**
     * A Result implementation that wraps an ok value, obtained by calling {@link Result#ok(Object)}.
     * To access {@link Ok#value}, obtain an {@code Ok} by pattern matching with {@code instanceof}:
     * <pre>{@code
     * final Result<Foo> res = ...;
     * if (res instanceof Ok<Foo> o) {
     *     final Foo value = o.value();
     * }
     * }</pre>
     * When assigning an outer {@code final} variable in Java 17 (which lacks exhaustive {@code if}
     * analysis on sealed types), close the chain with {@link Expect#exhaustiveMatchOnSealedType(Class)}:
     * <pre>{@code
     * final Foo value; {
     *     final Result<Foo> res = ...;
     *     if (res instanceof Err<Foo> asErr) return asErr.into();
     *     else if (res instanceof Ok<Foo> asOk) value = asOk.value();
     *     else throw Expect.exhaustiveMatchOnSealedType(Result.class);
     * }
     * }</pre>
     *
     * @param <OK> the ok value type
     * @param value the wrapped non-null ok value
     */
    record Ok<OK>(@NonNull OK value) implements Result<OK> {

        @Override public boolean isOk() { return true; }

        @Deprecated(forRemoval = true)
        @Override public @NonNull OK expectOk() { return value; }

        @Override public @NonNull Optional<OK> opt() { return Optional.of(value); }

        @Override public <Q> @NonNull Result<Q> map(
                @NonNull final Function<AnyError, AnyError> fnErr,
                @NonNull final Function<OK, Q> fnOk) {
            return ok(fnOk.apply(value));
        }

        @Override public <Z> @NonNull Result<Z> map(@NonNull final Function<OK, Z> fn) { return ok(fn.apply(value)); }
        @Override public @NonNull IntResult mapToInt(@NonNull final ToIntFunction<OK> fn) { return IntResult.ok(fn.applyAsInt(value)); }
        @Override public @NonNull LongResult mapToLong(@NonNull final ToLongFunction<OK> fn) { return LongResult.ok(fn.applyAsLong(value)); }
        @Override public @NonNull DoubleResult mapToDouble(@NonNull final ToDoubleFunction<OK> fn) { return DoubleResult.ok(fn.applyAsDouble(value)); }

        @Override public boolean filter(@NonNull final Predicate<OK> fn) { return fn.test(value); }
        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { return true; }
        @Override public boolean isOkAnd(@NonNull final Predicate<OK> fn) { return fn.test(value); }

        @Override public @NonNull Result<OK> ifOk(@NonNull final Consumer<OK> fn) {
            fn.accept(value);
            return this;
        }

        @Override public @NonNull Result<OK> failIf(@NonNull final Predicate<OK> testFn, @NonNull final Function<OK, AnyError> mapFn) {
            if (testFn.test(value)) {
                return err(mapFn.apply(value));
            }
            return this;
        }
        @Override public @NonNull Result<OK> failIfMsg(@NonNull final Predicate<OK> testFn, @NonNull final Function<OK, String> mapFn) {
            if (testFn.test(value)) {
                return AnyError.fail(mapFn.apply(value));
            }
            return this;
        }
        @Override public @NonNull Result<OK> failIfEx(@NonNull final Predicate<OK> testFn, @NonNull final Function<OK, ? extends Exception> mapFn) {
            if (testFn.test(value)) {
                return AnyError.fail(mapFn.apply(value));
            }
            return this;
        }

        @Override public @NonNull Result<OK> flatRecover(@NonNull final Function<AnyError, Result<OK>> fn) { return this; }
        @Override public <Z> @NonNull Result<Z> flatMap(@NonNull final Function<OK, Result<Z>> fn) { return fn.apply(value); }

        @Override public @NonNull IntResult flatMapToInt(@NonNull Function<OK, IntResult> fn) { return fn.apply(value); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull Function<OK, LongResult> fn) { return fn.apply(value); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull Function<OK, DoubleResult> fn) { return fn.apply(value); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull Function<OK, VoidResult> fn) { return fn.apply(value); }

        @Override public <Z> Z reduce(@NonNull final Function<AnyError, Z> fnErr, @NonNull final Function<OK, Z> fnOk) {
            return fnOk.apply(value);
        }

        @Override public void consume(@NonNull final Consumer<AnyError> fnErr, @NonNull final Consumer<OK> fnOk) {
            fnOk.accept(value);
        }
    }

    /**
     * Companion methods that return functions, for use in stream pipelines.
     * <pre>{@code
     * someStream
     *     .map(Errs.map(e -> fn(e)))
     *     .filter(Errs.filter(e -> !e.message().isEmpty()))
     *     .map(Errs.recoverIf(
     *         e -> e instanceof AnyError.ExceptionError<?> ex && ex.error() instanceof NumberFormatException,
     *         e -> -1))
     *     .forEach(Errs.ifErr(System.out::println));
     * }</pre>
     * Without these methods, the preceding would look like
     * <pre>{@code
     * someStream
     *     .map(res -> res.mapErr(e -> fn(e)))
     *     .filter(res -> res.filterErr(e -> !e.message().isEmpty()))
     *     .map(res -> res.recoverIf(
     *         e -> e instanceof AnyError.ExceptionError<?> ex && ex.error() instanceof NumberFormatException,
     *         e -> -1))
     *     .forEach(res -> res.ifErr(System.out::println));
     * }</pre>
     * Namely, the text {@code res -> res} is repeated to the point of becoming noise.
     */
    final class Errs {
        /**
         * Return a function that maps the error of a {@link Result} via {@link Result#mapErr(Function)}.
         *
         * @param fn the error mapping function
         * @param <OK> the ok value type
         * @return a function applying {@code res.mapErr(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, Result<OK>> map(@NonNull final Function<AnyError, AnyError> fn) {
            return res -> res.mapErr(fn);
        }

        /**
         * Return a predicate delegating to {@link Result#filterErr(Predicate)}.
         *
         * @param fn the error predicate
         * @param <OK> the ok value type
         * @return a predicate testing {@code res.filterErr(fn)}
         */
        public static <OK> @NonNull Predicate<Result<OK>> filter(@NonNull final Predicate<AnyError> fn) {
            return res -> res.filterErr(fn);
        }
        /**
         * Return a predicate delegating to {@link Result#isErrAnd(Predicate)}.
         *
         * @param fn the error predicate
         * @param <OK> the ok value type
         * @return a predicate testing {@code res.isErrAnd(fn)}
         */
        public static <OK> @NonNull Predicate<Result<OK>> isErrAnd(@NonNull final Predicate<AnyError> fn) {
            return res -> res.isErrAnd(fn);
        }

        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and drops {@link Ok} elements.
         *
         * @return a {@code mapMulti} extractor for error values
         */
        public static @NonNull BiConsumer<Result<?>, Consumer<AnyError>> extract() {
            return Result::ifErr;
        }
        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and passes each {@link Ok} value to {@code onOk}.
         *
         * @param onOk the consumer invoked for each {@link Ok} value
         * @param <OK> the ok value type
         * @return a {@code mapMulti} extractor for error values
         */
        public static <OK> @NonNull BiConsumer<Result<? extends OK>, Consumer<AnyError>> extractOr(
                @NonNull final Consumer<OK> onOk) {
            return (res, fnKeep) -> res.consume(fnKeep, onOk::accept);
        }

        /**
         * Return a function delegating to {@link Result#recoverIf(Predicate, Function)}.
         *
         * @param testFn the error predicate
         * @param mapFn the recovery mapping function
         * @param <OK> the ok value type
         * @return a function applying {@code res.recoverIf(testFn, mapFn)}
         */
        public static <OK> @NonNull Function<Result<OK>, Result<OK>> recoverIf(
                @NonNull final Predicate<AnyError> testFn, @NonNull final Function<AnyError, OK> mapFn) {
            return res -> res.recoverIf(testFn, mapFn);
        }

        /**
         * Return a function delegating to {@link Result#flatRecover(Function)}.
         *
         * @param fn the recovery mapping function
         * @param <OK> the ok value type
         * @return a function applying {@code res.flatRecover(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, Result<OK>> flatRecover(@NonNull final Function<AnyError, Result<OK>> fn) {
            return res -> res.flatRecover(fn);
        }

        /**
         * Return a consumer delegating to {@link Result#ifErr(Consumer)}.
         *
         * @param fn the error consumer
         * @param <OK> the ok value type
         * @return a consumer invoking {@code res.ifErr(fn)}
         */
        public static <OK> @NonNull Consumer<Result<OK>> ifErr(@NonNull final Consumer<AnyError> fn) {
            return res -> res.ifErr(fn);
        }

        private Errs() {Expect.staticConstructorNotCalled(Errs.class);}
    }

    /**
     * Companion methods that return functions, for use in stream pipelines.
     * <pre>{@code
     * someStream
     *     .map(Oks.map(o -> fn(o)))
     *     .filter(Oks.filter(not(o -> o == null)))
     *     .map(Oks.failIf(
     *         o -> o.isEmpty(),
     *         e -> AnyError.from("empty string")))
     *     .peek(Oks.ifOk(System.out::println));
     * }</pre>
     * Without these methods, the preceding would look like
     * <pre>{@code
     * someStream
     *     .map(res -> res.map(o -> fn(o)))
     *     .filter(not(res -> res.filter(o -> o == null)))
     *     .map(res -> res.failIf(
     *         o -> o.isEmpty(),
     *         o -> AnyError.from("empty string")))
     *     .peek(res -> res.ifOk(System.out::println));
     * }</pre>
     * Namely, the text {@code res -> res} is repeated to the point of becoming noise.
     */
    final class Oks {
        /**
         * Return a function delegating to {@link Result#map(Function)}.
         *
         * @param fn the ok mapping function
         * @param <OK> the input ok type
         * @param <Z> the output ok type
         * @return a function applying {@code res.map(fn)}
         */
        public static <OK, Z> @NonNull Function<Result<OK>, Result<Z>> map(@NonNull final Function<OK, Z> fn) {
            return res -> res.map(fn);
        }

        /**
         * Return a predicate delegating to {@link Result#filter(Predicate)}.
         *
         * @param fn the ok predicate
         * @param <OK> the ok value type
         * @return a predicate testing {@code res.filter(fn)}
         */
        public static <OK> @NonNull Predicate<Result<OK>> filter(@NonNull final Predicate<OK> fn) {
            return res -> res.filter(fn);
        }
        /**
         * Return a predicate delegating to {@link Result#isOkOrPeek(Consumer)}.
         *
         * @param fn the error consumer invoked for {@link Err} instances
         * @param <OK> the ok value type
         * @return a predicate testing {@code res.isOkOrPeek(fn)}
         * @deprecated Use {@link #extractOr(Consumer)} with {@link java.util.stream.Stream#mapMulti(BiConsumer)} instead.
         */
        @Deprecated(forRemoval = true)
        public static <OK> @NonNull Predicate<Result<OK>> isOkOrPeek(@NonNull final Consumer<AnyError> fn) {
            return res -> res.isOkOrPeek(fn);
        }
        /**
         * Return a predicate delegating to {@link Result#isOkAnd(Predicate)}.
         *
         * @param fn the ok predicate
         * @param <OK> the ok value type
         * @return a predicate testing {@code res.isOkAnd(fn)}
         */
        public static <OK> @NonNull Predicate<Result<OK>> isOkAnd(@NonNull final Predicate<OK> fn) {
            return res -> res.isOkAnd(fn);
        }

        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the ok value of each {@link Ok} and drops {@link Err} elements.
         *
         * @param <OK> the ok value type
         * @return a {@code mapMulti} extractor for ok values
         */
        public static <OK> @NonNull BiConsumer<Result<? extends OK>, Consumer<OK>> extract() {
            return (res, fnKeep) -> res.ifOk(fnKeep::accept);
        }
        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the ok value of each {@link Ok} and passes each {@link Err}'s error to {@code onErr}.
         *
         * @param onErr the consumer invoked for each {@link Err}
         * @param <OK> the ok value type
         * @return a {@code mapMulti} extractor for ok values
         */
        public static <OK> @NonNull BiConsumer<Result<? extends OK>, Consumer<OK>> extractOr(
                @NonNull final Consumer<AnyError> onErr) {
            return (res, fnKeep) -> res.consume(onErr, fnKeep::accept);
        }

        /**
         * Return a function delegating to {@link Result#failIf(Predicate, Function)}.
         *
         * @param testFn the ok predicate
         * @param mapFn the error mapping function
         * @param <OK> the ok value type
         * @return a function applying {@code res.failIf(testFn, mapFn)}
         */
        public static <OK> @NonNull Function<Result<OK>, Result<OK>> failIf(
                @NonNull final Predicate<OK> testFn, @NonNull final Function<OK, AnyError> mapFn) {
            return res -> res.failIf(testFn, mapFn);
        }
        /**
         * Return a function delegating to {@link Result#failIfMsg(Predicate, Function)}.
         *
         * @param testFn the ok predicate
         * @param mapFn the error message mapping function
         * @param <OK> the ok value type
         * @return a function applying {@code res.failIfMsg(testFn, mapFn)}
         */
        public static <OK> @NonNull Function<Result<OK>, Result<OK>> failIfMsg(
                @NonNull final Predicate<OK> testFn, @NonNull final Function<OK, String> mapFn) {
            return res -> res.failIfMsg(testFn, mapFn);
        }
        /**
         * Return a function delegating to {@link Result#failIfEx(Predicate, Function)}.
         *
         * @param testFn the ok predicate
         * @param mapFn the exception mapping function
         * @param <OK> the ok value type
         * @return a function applying {@code res.failIfEx(testFn, mapFn)}
         */
        public static <OK> @NonNull Function<Result<OK>, Result<OK>> failIfEx(
                @NonNull final Predicate<OK> testFn, @NonNull final Function<OK, ? extends Exception> mapFn) {
            return res -> res.failIfEx(testFn, mapFn);
        }

        /**
         * Return a function delegating to {@link Result#flatMap(Function)}.
         *
         * @param fn the flat-mapping function
         * @param <OK> the input ok type
         * @param <Z> the output ok type
         * @return a function applying {@code res.flatMap(fn)}
         */
        public static <OK, Z> @NonNull Function<Result<OK>, Result<Z>> flatMap(@NonNull final Function<OK, Result<Z>> fn) {
            return res -> res.flatMap(fn);
        }
        /**
         * Return a function delegating to {@link Result#flatMapToInt(Function)}.
         *
         * @param fn the flat-mapping function
         * @param <OK> the input ok type
         * @return a function applying {@code res.flatMapToInt(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, IntResult> flatMapToInt(@NonNull Function<OK, IntResult> fn) {
            return res -> res.flatMapToInt(fn);
        }
        /**
         * Return a function delegating to {@link Result#flatMapToLong(Function)}.
         *
         * @param fn the flat-mapping function
         * @param <OK> the input ok type
         * @return a function applying {@code res.flatMapToLong(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, LongResult> flatMapToLong(@NonNull Function<OK, LongResult> fn) {
            return res -> res.flatMapToLong(fn);
        }
        /**
         * Return a function delegating to {@link Result#flatMapToDouble(Function)}.
         *
         * @param fn the flat-mapping function
         * @param <OK> the input ok type
         * @return a function applying {@code res.flatMapToDouble(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, DoubleResult> flatMapToDouble(@NonNull Function<OK, DoubleResult> fn) {
            return res -> res.flatMapToDouble(fn);
        }
        /**
         * Return a function delegating to {@link Result#flatMapToVoid(Function)}.
         *
         * @param fn the flat-mapping function
         * @param <OK> the input ok type
         * @return a function applying {@code res.flatMapToVoid(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, VoidResult> flatMapToVoid(@NonNull Function<OK, VoidResult> fn) {
            return res -> res.flatMapToVoid(fn);
        }

        /**
         * Return a consumer delegating to {@link Result#ifOk(Consumer)}.
         *
         * @param fn the ok consumer
         * @param <OK> the ok value type
         * @return a consumer invoking {@code res.ifOk(fn)}
         */
        public static <OK> @NonNull Consumer<Result<OK>> ifOk(@NonNull final Consumer<OK> fn) {
            return res -> res.ifOk(fn);
        }
        /**
         * Return a function delegating to {@link Result#mapToInt(ToIntFunction)}.
         *
         * @param fn the mapping function
         * @param <OK> the input ok type
         * @return a function applying {@code res.mapToInt(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, IntResult> mapToInt(@NonNull ToIntFunction<OK> fn) {
            return res -> res.mapToInt(fn);
        }
        /**
         * Return a function delegating to {@link Result#mapToLong(ToLongFunction)}.
         *
         * @param fn the mapping function
         * @param <OK> the input ok type
         * @return a function applying {@code res.mapToLong(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, LongResult> mapToLong(@NonNull ToLongFunction<OK> fn) {
            return res -> res.mapToLong(fn);
        }
        /**
         * Return a function delegating to {@link Result#mapToDouble(ToDoubleFunction)}.
         *
         * @param fn the mapping function
         * @param <OK> the input ok type
         * @return a function applying {@code res.mapToDouble(fn)}
         */
        public static <OK> @NonNull Function<Result<OK>, DoubleResult> mapToDouble(@NonNull ToDoubleFunction<OK> fn) {
            return res -> res.mapToDouble(fn);
        }

        private Oks() {Expect.staticConstructorNotCalled(Oks.class);}
    }
}
