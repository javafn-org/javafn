package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import org.intellij.lang.annotations.PrintFormat;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.LongToDoubleFunction;
import java.util.function.LongToIntFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import java.util.stream.Collector;
import java.util.stream.LongStream;

/**
 * A primitive-specialized algebraic sum type representing either an {@link AnyError} ({@link Err}) or an
 * unboxed {@code long} success value ({@link Ok}).
 *
 * @see Result
 * @see LongResult.Err
 * @see LongResult.Ok
 */
public sealed interface LongResult extends AnyResult<Long, LongResult> permits LongResult.Err, LongResult.Ok {
    /**
     * Create a new {@link Ok} wrapping an unboxed {@code long} value.
     *
     * @param ok the ok value
     * @return a new {@link Ok} wrapping {@code ok}
     */
    static Ok ok(final long ok) {
        return new LongResult.Ok(ok);
    }
    /**
     * Create a new {@code LongResult} wrapping a successful value, typed as {@link LongResult} rather than {@link Ok}.
     *
     * @param ok the ok value
     * @return a new ok result typed as {@link LongResult}
     * @see #res()
     */
    static @NonNull LongResult okRes(final long ok) {
        return ok(ok);
    }

    /**
     * Create a new {@link Err} wrapping an {@link AnyError}.
     *
     * @param err the error value
     * @return a new {@link Err} wrapping {@code err}
     */
    static @NonNull Err err(@NonNull final AnyError err) {
        return new LongResult.Err(err);
    }
    /**
     * Create a new {@link Err} wrapping an {@link AnyError} with a formatted context message.
     *
     * @param err the error value
     * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @return a new {@link Err} wrapping {@code err} with context
     */
    static @NonNull Err err(
            @NonNull final AnyError err,
            @NonNull @PrintFormat final String contextFormat,
            final Object... args) {
        return new Err(err.withContext(contextFormat, args));
    }
    /**
     * Create a new {@link Err} from a formatted error message.
     *
     * @param errorMessage the format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @return a new {@link Err}
     */
    static @NonNull Err err(@NonNull @PrintFormat final String errorMessage, final Object... args) {
        return new Err(AnyError.from(errorMessage, args));
    }
    /**
     * Create a new {@link Err} wrapping a list of error messages.
     *
     * @param errorMessages the error messages
     * @return a new {@link Err}
     */
    static Err err(final List<String> errorMessages) {
        return new LongResult.Err(AnyError.from(errorMessages));
    }
    /**
     * Create a new {@link Err} wrapping an exception.
     *
     * @param e the exception
     * @param <E> the exception type
     * @return a new {@link Err}
     */
    static <E extends Exception> @NonNull Err err(@NonNull final E e) {return new Err(AnyError.from(e));}
    /**
     * Create a new {@link Err} wrapping an exception with a formatted context message.
     *
     * @param e the exception
     * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @param <E> the exception type
     * @return a new {@link Err} wrapping {@code e} with context
     */
    static <E extends Exception> @NonNull Err err(
            @NonNull final E e,
            @NonNull @PrintFormat final String contextFormat,
            final Object... args) {
        return new Err(AnyError.from(e, contextFormat, args));
    }
    /**
     * Create a new {@link Err} wrapping an enum value.
     *
     * @param e the enum value
     * @param <E> the enum type
     * @return a new {@link Err}
     */
    static <E extends Enum<E>> @NonNull Err err(@NonNull final E e) { return new Err(AnyError.from(e)); }
    /**
     * Create a new {@link Err} wrapping an enum value with a formatted context message.
     *
     * @param e the enum value
     * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @param <E> the enum type
     * @return a new {@link Err} wrapping {@code e} with context
     */
    static <E extends Enum<E>> @NonNull Err err(
            @NonNull final E e,
            @NonNull @PrintFormat final String contextFormat,
            final Object... args) {
        return new Err(AnyError.from(e, contextFormat, args));
    }

    @Override default LongResult res() { return this; }

    /**
     * Collect a stream of {@link LongResult}s into a {@link LongResultBatch}.
     * Since we don't have primitive lists, this function creates an array using an intermediate
     * {@link LongStream#builder}.
     * @return a collector that generates a LongResultBatch
     */
    static Collector<LongResult, ?, LongResultBatch> batch() {
        return LongResultBatch.collector();
    }

    /**
     * Access the ok value or throw an exception if this result is not an Ok.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this Result is not actually an Ok
     * @deprecated Use exhaustive pattern matching ({@code instanceof LongResult.Ok} / {@code instanceof LongResult.Err}
     *     with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}), {@link ResultFold},
     *     {@link Oks#extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default long expectOk() {
        throw new IllegalStateException("Expected LongResult to be an Ok instance, but it was not");
    }

    /**
     * Return the ok value wrapped in an {@link OptionalLong}, or {@link OptionalLong#empty()} if this is an {@link Err}.
     *
     * @return an {@link OptionalLong} containing the ok value, or empty if this is an {@link Err}
     */
    default OptionalLong opt() {
        return OptionalLong.empty();
    }

    /**
     * Perform the appropriate mapping operation on this LongResult.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return the result with the appropriate function applied
     */
    LongResult map(Function<AnyError, AnyError> fnErr, LongUnaryOperator fnOk);

    @Override default @NotNull LongResult mapErr(final @NonNull Function<AnyError, AnyError> fn) { return this; }
    @Override default @NonNull LongResult withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) { return this; }

    /**
     * Apply the mapping function to the ok value if this is an Ok, otherwise return this
     * @param fn the function to apply to an ok value
     * @return a new result with the ok mapped or this unmodified if this is an err
     */
    default LongResult map(final LongUnaryOperator fn) { return this; }
    /**
     * Convert this {@code LongResult} into a {@link Result} by applying {@code fn} to the ok value.
     *
     * @param fn the mapping function
     * @param <Z> the mapped ok type
     * @return a {@link Result} with this ok {@code long} mapped to an object, or the existing error
     */
    <Z> Result<Z> mapToObj(LongFunction<Z> fn);
    /**
     * Map the ok value to an unboxed {@code int} if this is an {@link Ok}, or propagate the error as an {@link IntResult.Err}.
     *
     * @param fn the mapping function
     * @return an {@link IntResult} containing the mapped {@code int} or the existing error
     */
    IntResult mapToInt(LongToIntFunction fn);
    /**
     * Map the ok value to an unboxed {@code double} if this is an {@link Ok}, or propagate the error as a {@link DoubleResult.Err}.
     *
     * @param fn the mapping function
     * @return a {@link DoubleResult} containing the mapped {@code double} or the existing error
     */
    DoubleResult mapToDouble(LongToDoubleFunction fn);

    /**
     * Apply the supplied predicate to the wrapped ok value or return true if this is an err.
     * Semantically, {@code return (this instanceof Err || fn.test(ok))}
     * If you want {@code &&} semantics, use {@link #isOkAnd(LongPredicate)}
     * @param fn the predicate to apply to the ok value
     * @return true if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean filter(LongPredicate fn) {
        return true;
    }

    /**
     * Apply the supplied predicate to the wrapped ok value or return false if this is an error.
     * Semantically, {@code return (this instanceof Ok && fn.test(ok))}
     * If you want {@code ||} semantics, use {@link #filter(LongPredicate)}
     * @param fn the predicate to apply to the ok value
     * @return false if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean isOkAnd(LongPredicate fn) { return false; }

    @Override default @NonNull LongResult peek(@NonNull Consumer<LongResult> fn) {
        fn.accept(this);
        return this;
    }

    @Override default @NotNull LongResult ifErr(final @NotNull Consumer<AnyError> fn) {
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
    default LongResult ifOk(LongConsumer fn) {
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
    default LongResult recoverIf(Predicate<AnyError> testFn, ToLongFunction<AnyError> mapFn) { return this; }

    /**
     * If this result is an ok, apply the supplied predicate, and if that returns true, apply the
     * supplied mapping function to the ok value and return an err result with the result.
     * @param testFn the predicate to apply to the ok value
     * @param mapFn the mapping function to apply to the ok value
     * @return a new result with the ok value mapped to an err if this is an ok and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default LongResult failIf(LongPredicate testFn, LongFunction<AnyError> mapFn) { return this; }

    /**
     * Apply the supplied mapping function, which itself returns a {@link LongResult}, to this result's err value
     * if it is an {@link Err}.
     * Comparable to {@link #flatMap(LongFunction)}, except it operates on the {@link Err} value.
     *
     * @param fn a function returning a {@link LongResult}
     * @return {@code this} if this result is already an {@link Ok}, otherwise the result of applying {@code fn} to the err value
     */
    LongResult flatRecover(Function<AnyError, LongResult> fn);

    /**
     * Apply the supplied mapping function, which itself returns a {@link LongResult}, to this result's ok value
     * if it is an {@link Ok}.
     * Comparable to {@link #flatRecover(Function)}, except it operates on the {@link Ok} value.
     *
     * @param fn a function returning a {@link LongResult}
     * @return {@code this} if this result is already an {@link Err}, otherwise the result of applying {@code fn} to the ok value
     */
    LongResult flatMap(LongFunction<LongResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link Result}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @param <Z> the output ok type
     * @return the resulting {@link Result}
     */
    @NonNull <Z> Result<Z> flatMapToObj(@NonNull LongFunction<Result<Z>> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link IntResult}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @return the resulting {@link IntResult}
     */
    @NonNull IntResult flatMapToInt(@NonNull LongFunction<IntResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link DoubleResult}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @return the resulting {@link DoubleResult}
     */
    @NonNull DoubleResult flatMapToDouble(@NonNull LongFunction<DoubleResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link VoidResult}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @return the resulting {@link VoidResult}
     */
    @NonNull VoidResult flatMapToVoid(@NonNull LongFunction<VoidResult> fn);

    /**
     * Apply the appropriate mapping function and return the resulting value.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return a value of some common type, produced by applying the appropriate mapping function
     * @param <Z> the result type
     */
    <Z> Z reduce(Function<AnyError, Z> fnErr, LongFunction<Z> fnOk);

    /**
     * Call the appropriate side effect producing function and do not return anything.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     */
    void consume(Consumer<AnyError> fnErr, LongConsumer fnOk);

    /**
     * A {@link LongResult} variant wrapping an {@link AnyError}, obtained via {@link LongResult#err(AnyError)} and its overloads.
     *
     * @param value the wrapped {@link AnyError}
     */
    record Err(AnyError value) implements LongResult, AnyErrVariant {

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
        public @NonNull Err join(final @NonNull AnyError that) { return err(value.join(that)); }

        @Override public <Z> @NonNull Result.Err<Z> into() { return Result.err(value); }
        @Override public @NonNull IntResult.Err intoInt() { return IntResult.err(value); }
        @Override public @NonNull Err intoLong() { return this; }
        @Override public @NonNull DoubleResult.Err intoDouble() { return DoubleResult.err(value); }
        @Override public @NonNull VoidResult.Err intoVoid() { return VoidResult.err(value); }

        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { fn.accept(value); return false; }
        @Deprecated(forRemoval = true)
        @Override public @NotNull AnyError expectErr() { return value; }

        @Override public @NotNull Optional<AnyError> optErr() { return Optional.ofNullable(value); }

        @Override public LongResult map(final Function<AnyError, AnyError> fnErr, final LongUnaryOperator fnOk) {
            return err(fnErr.apply(value));
        }

        @Override public <Z> Result<Z> mapToObj(LongFunction<Z> fn) { return Result.err(value); }
        @Override public IntResult mapToInt(LongToIntFunction fn) { return IntResult.err(value); }
        @Override public DoubleResult mapToDouble(LongToDoubleFunction fn) { return DoubleResult.err(value); }
        @Override public Result<Long> boxed() { return Result.err(value); }

        @Override public @NonNull Err mapErr(final @NonNull Function<AnyError, AnyError> fn) { return err(fn.apply(value)); }
        @Override public @NonNull Err withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) {
            return err(value.withContext(msgFormat, args));
        }

        @Override public boolean filterErr(final @NotNull Predicate<AnyError> fn) { return fn.test(value); }

        @Override public boolean isErrAnd(@NotNull Predicate<AnyError> fn) { return fn.test(value); }

        @Override public @NotNull LongResult ifErr(final @NonNull Consumer<AnyError> fn) {
            fn.accept(value);
            return this;
        }

        @Override public LongResult recoverIf(final Predicate<AnyError> testFn, final ToLongFunction<AnyError> mapFn) {
            if (testFn.test(value)) {
                return ok(mapFn.applyAsLong(value));
            }
            return this;
        }

        @Override public LongResult flatMap(final LongFunction<LongResult> fn) { return this; }
        @Override public @NonNull <Z> Result<Z> flatMapToObj(@NonNull LongFunction<Result<Z>> fn) { return into(); }
        @Override public @NonNull IntResult flatMapToInt(@NonNull LongFunction<IntResult> fn) { return intoInt(); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull LongFunction<DoubleResult> fn) { return intoDouble(); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull LongFunction<VoidResult> fn) { return intoVoid(); }

        @Override public LongResult flatRecover(final Function<AnyError, LongResult> fn) {
            return fn.apply(value);
        }

        @Override public <Z> Z reduce(final Function<AnyError, Z> fnErr, final LongFunction<Z> fnOk) {
            return fnErr.apply(value);
        }
        @Override public void consume(final Consumer<AnyError> fnErr, final LongConsumer fnOk) {
            fnErr.accept(value);
        }
    }

    /**
     * A LongResult implementation that wraps an ok value, obtained by calling {@link LongResult#ok(long)}.
     * To access {@link Ok#value}, obtain an {@code Ok} by pattern matching with {@code instanceof}:
     * <pre>{@code
     * final LongResult res = ...;
     * if (res instanceof LongResult.Ok o) {
     *     final long value = o.value();
     * }
     * }</pre>
     * When assigning an outer {@code final} variable in Java 17 (which lacks exhaustive {@code if}
     * analysis on sealed types), close the chain with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}:
     * <pre>{@code
     * final long value; {
     *     final LongResult res = ...;
     *     if (res instanceof LongResult.Err e) return e;
     *     else if (res instanceof LongResult.Ok o) value = o.value();
     *     else throw Expect.exhaustiveMatchOnSealedType(LongResult.class);
     * }
     * }</pre>
     *
     * @param value the wrapped {@code long} ok value
     */
    record Ok(long value) implements LongResult {

        @Override public boolean isOk() { return true; }

        @Deprecated(forRemoval = true)
        @Override public long expectLong() { return value; }
        @Deprecated(forRemoval = true)
        @Override public long expectOk() { return value; }
        @Deprecated(forRemoval = true)
        @Override public @NonNull Long expectObj() { return value; }

        @Override public OptionalLong opt() { return OptionalLong.of(value); }

        @Override public LongResult map(final Function<AnyError, AnyError> fnErr, final LongUnaryOperator fnOk) {
            return ok(fnOk.applyAsLong(value));
        }

        @Override public LongResult map(final LongUnaryOperator fn) { return ok(fn.applyAsLong(value)); }
        @Override public <Z> Result<Z> mapToObj(LongFunction<Z> fn) { return Result.ok(fn.apply(value)); }
        @Override public IntResult mapToInt(LongToIntFunction fn) { return IntResult.ok(fn.applyAsInt(value)); }
        @Override public DoubleResult mapToDouble(LongToDoubleFunction fn) { return DoubleResult.ok(fn.applyAsDouble(value)); }
        @Override public Result<Long> boxed() { return Result.ok(value); }

        @Override public boolean filter(final LongPredicate fn) { return fn.test(value); }
        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { return true; }
        @Override public boolean isOkAnd(LongPredicate fn) { return fn.test(value); }

        @Override public LongResult ifOk(final LongConsumer fn) {
            fn.accept(value);
            return this;
        }

        @Override public LongResult failIf(final LongPredicate testFn, final LongFunction<AnyError> mapFn) {
            if (testFn.test(value)) {
                return err(mapFn.apply(value));
            }
            return this;
        }

        @Override public LongResult flatRecover(final Function<AnyError, LongResult> fn) {
            return this;
        }
        @Override public LongResult flatMap(final LongFunction<LongResult> fn) { return fn.apply(value); }
        @Override public @NonNull <Z> Result<Z> flatMapToObj(@NonNull LongFunction<Result<Z>> fn) { return fn.apply(value); }
        @Override public @NonNull IntResult flatMapToInt(@NonNull LongFunction<IntResult> fn) { return fn.apply(value); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull LongFunction<DoubleResult> fn) { return fn.apply(value); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull LongFunction<VoidResult> fn) { return fn.apply(value); }

        @Override public <Z> Z reduce(final Function<AnyError, Z> fnErr, final LongFunction<Z> fnOk) {
            return fnOk.apply(value);
        }

        @Override public void consume(final Consumer<AnyError> fnErr, final LongConsumer fnOk) {
            fnOk.accept(value);
        }
    }

    /**
     * Companion methods returning functions operating on the {@link Err} side of {@link LongResult}, for use in stream pipelines.
     */
    final class Errs {
        /**
         * Return a function delegating to {@link LongResult#mapErr(Function)}.
         *
         * @param fn the error mapping function
         * @return a function applying {@code res.mapErr(fn)}
         */
        public static Function<LongResult, LongResult> map(final Function<AnyError, AnyError> fn) {
            return res -> res.mapErr(fn);
        }

        /**
         * Return a predicate delegating to {@link LongResult#filterErr(Predicate)}.
         *
         * @param fn the error predicate
         * @return a predicate testing {@code res.filterErr(fn)}
         */
        public static  Predicate<LongResult> filter(final Predicate<AnyError> fn) {
            return res -> res.filterErr(fn);
        }
        /**
         * Return a predicate delegating to {@link LongResult#isErrAnd(Predicate)}.
         *
         * @param fn the error predicate
         * @return a predicate testing {@code res.isErrAnd(fn)}
         */
        public static  Predicate<LongResult> isErrAnd(final Predicate<AnyError> fn) {
            return res -> res.isErrAnd(fn);
        }

        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and drops {@link Ok} elements.
         *
         * @return a {@code mapMulti} extractor for error values
         */
        public static @NonNull BiConsumer<LongResult, Consumer<AnyError>> extract() {
            return LongResult::ifErr;
        }
        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and passes each {@link Ok} value to {@code onOk}.
         *
         * @param onOk the consumer invoked for each {@link Ok} value
         * @return a {@code mapMulti} extractor for error values
         */
        public static @NonNull BiConsumer<LongResult, Consumer<AnyError>> extractOr(@NonNull final LongConsumer onOk) {
            return (res, fnKeep) -> res.consume(fnKeep, onOk);
        }

        /**
         * Return a function delegating to {@link LongResult#recoverIf(Predicate, ToLongFunction)}.
         *
         * @param testFn the error predicate
         * @param mapFn the recovery mapping function
         * @return a function applying {@code res.recoverIf(testFn, mapFn)}
         */
        public static  Function<LongResult, LongResult> recoverIf(
                final Predicate<AnyError> testFn, final ToLongFunction<AnyError> mapFn) {
            return res -> res.recoverIf(testFn, mapFn);
        }

        /**
         * Return a function delegating to {@link LongResult#flatRecover(Function)}.
         *
         * @param fn the recovery mapping function
         * @return a function applying {@code res.flatRecover(fn)}
         */
        public static Function<LongResult, LongResult> flatRecover(
                final Function<AnyError, LongResult> fn) {
            return res -> res.flatRecover(fn);
        }

        /**
         * Return a consumer delegating to {@link LongResult#ifErr(Consumer)}.
         *
         * @param fn the error consumer
         * @return a consumer invoking {@code res.ifErr(fn)}
         */
        public static Consumer<LongResult> ifErr(final Consumer<AnyError> fn) {
            return res -> res.ifErr(fn);
        }

        private Errs() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }

    /**
     * Companion methods returning functions operating on the {@link Ok} side of {@link LongResult}, for use in stream pipelines.
     */
    final class Oks {
        /**
         * Return a function delegating to {@link LongResult#map(LongUnaryOperator)}.
         *
         * @param fn the ok mapping operator
         * @return a function applying {@code res.map(fn)}
         */
        public static Function<LongResult, LongResult> map(final LongUnaryOperator fn) {
            return res -> res.map(fn);
        }

        /**
         * Return a predicate delegating to {@link LongResult#filter(LongPredicate)}.
         *
         * @param fn the ok predicate
         * @return a predicate testing {@code res.filter(fn)}
         */
        public static  Predicate<LongResult> filter(final LongPredicate fn) {
            return res -> res.filter(fn);
        }
        /**
         * Return a predicate delegating to {@link LongResult#isOkOrPeek(Consumer)}.
         *
         * @param fn the error consumer invoked for {@link Err} instances
         * @return a predicate testing {@code res.isOkOrPeek(fn)}
         * @deprecated Use {@link #extractOr(Consumer)} with {@code Stream#mapMultiToLong} instead.
         */
        @Deprecated(forRemoval = true)
        public static @NonNull Predicate<LongResult> isOkOrPeek(@NonNull final Consumer<AnyError> fn) {
            return res -> res.isOkOrPeek(fn);
        }
        /**
         * Return a predicate delegating to {@link LongResult#isOkAnd(LongPredicate)}.
         *
         * @param fn the ok predicate
         * @return a predicate testing {@code res.isOkAnd(fn)}
         */
        public static  Predicate<LongResult> isOkAnd(final LongPredicate fn) {
            return res -> res.isOkAnd(fn);
        }

        /**
         * Return a {@link BiConsumer} for {@code Stream#mapMultiToLong} that emits
         * the unboxed ok value of each {@link Ok} and drops {@link Err} elements.
         *
         * @return a {@code mapMultiToLong} extractor for ok values
         */
        public static @NonNull BiConsumer<LongResult, LongConsumer> extract() {
            return LongResult::ifOk;
        }
        /**
         * Return a {@link BiConsumer} for {@code Stream#mapMultiToLong} that emits
         * the unboxed ok value of each {@link Ok} and passes each {@link Err}'s error to {@code onErr}.
         *
         * @param onErr the consumer invoked for each {@link Err}
         * @return a {@code mapMultiToLong} extractor for ok values
         */
        public static @NonNull BiConsumer<LongResult, LongConsumer> extractOr(@NonNull final Consumer<AnyError> onErr) {
            return (res, fnKeep) -> res.consume(onErr, fnKeep);
        }

        /**
         * Return a function delegating to {@link LongResult#failIf(LongPredicate, LongFunction)}.
         *
         * @param testFn the ok predicate
         * @param mapFn the error mapping function
         * @return a function applying {@code res.failIf(testFn, mapFn)}
         */
        public static  Function<LongResult, LongResult> failIf(
                final LongPredicate testFn, final LongFunction<AnyError> mapFn) {
            return res -> res.failIf(testFn, mapFn);
        }

        /**
         * Return a function delegating to {@link LongResult#flatMap(LongFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMap(fn)}
         */
        public static Function<LongResult, LongResult> flatMap(final LongFunction<LongResult> fn) {
            return res -> res.flatMap(fn);
        }
        /**
         * Return a function delegating to {@link LongResult#flatMapToObj(LongFunction)}.
         *
         * @param fn the flat-mapping function
         * @param <Z> the output ok type
         * @return a function applying {@code res.flatMapToObj(fn)}
         */
        public static <Z> @NonNull Function<LongResult, Result<Z>> flatMapToObj(@NonNull LongFunction<Result<Z>> fn) {
            return res -> res.flatMapToObj(fn);
        }
        /**
         * Return a function delegating to {@link LongResult#flatMapToInt(LongFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMapToInt(fn)}
         */
        public static @NonNull Function<LongResult, IntResult> flatMapToInt(@NonNull LongFunction<IntResult> fn) {
            return res -> res.flatMapToInt(fn);
        }
        /**
         * Return a function delegating to {@link LongResult#flatMapToDouble(LongFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMapToDouble(fn)}
         */
        public static @NonNull Function<LongResult, DoubleResult> flatMapToDouble(@NonNull LongFunction<DoubleResult> fn) {
            return res -> res.flatMapToDouble(fn);
        }
        /**
         * Return a function delegating to {@link LongResult#flatMapToVoid(LongFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMapToVoid(fn)}
         */
        public static @NonNull Function<LongResult, VoidResult> flatMapToVoid(@NonNull LongFunction<VoidResult> fn) {
            return res -> res.flatMapToVoid(fn);
        }

        /**
         * Return a consumer delegating to {@link LongResult#ifOk(LongConsumer)}.
         *
         * @param fn the ok consumer
         * @return a consumer invoking {@code res.ifOk(fn)}
         */
        public static  Consumer<LongResult> ifOk(final LongConsumer fn) {
            return res -> res.ifOk(fn);
        }

        /**
         * Return a function delegating to {@link LongResult#mapToObj(LongFunction)}.
         *
         * @param fn the mapping function
         * @param <OK> the output ok type
         * @return a function applying {@code res.mapToObj(fn)}
         */
        public static <OK> Function<LongResult, Result<OK>> mapToObj(LongFunction<OK> fn) {
            return res -> res.mapToObj(fn);
        }
        /**
         * Return a function delegating to {@link LongResult#mapToInt(LongToIntFunction)}.
         *
         * @param fn the mapping function
         * @return a function applying {@code res.mapToInt(fn)}
         */
        public static Function<LongResult, IntResult> mapToInt(LongToIntFunction fn) {
            return res -> res.mapToInt(fn);
        }
        /**
         * Return a function delegating to {@link LongResult#mapToDouble(LongToDoubleFunction)}.
         *
         * @param fn the mapping function
         * @return a function applying {@code res.mapToDouble(fn)}
         */
        public static Function<LongResult, DoubleResult> mapToDouble(LongToDoubleFunction fn) {
            return res -> res.mapToDouble(fn);
        }

        private Oks() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }
}
