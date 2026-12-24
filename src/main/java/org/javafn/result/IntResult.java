package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import org.intellij.lang.annotations.PrintFormat;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntToLongFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.Collector;
import java.util.stream.IntStream;

/**
 * A primitive-specialized algebraic sum type representing either an {@link AnyError} ({@link Err}) or an
 * unboxed {@code int} success value ({@link Ok}).
 *
 * @see Result
 * @see IntResult.Err
 * @see IntResult.Ok
 */
public sealed interface IntResult extends AnyResult<Integer, IntResult> permits IntResult.Err, IntResult.Ok {
     /**
     * Create a new {@link Ok} wrapping an unboxed {@code int} value.
     *
     * @param ok the ok value
     * @return a new {@link Ok} wrapping {@code ok}
     */
    static Ok ok(final int ok) {
        return new Ok(ok);
    }
    /**
     * Create a new {@code IntResult} wrapping a successful value, typed as {@link IntResult} rather than {@link Ok}.
     *
     * @param ok the ok value
     * @return a new ok result typed as {@link IntResult}
     * @see #res()
     */
    static @NonNull IntResult okRes(final int ok) {
        return ok(ok);
    }

    /**
     * Create a new {@link Err} wrapping an {@link AnyError}.
     *
     * @param err the error value
     * @return a new {@link Err} wrapping {@code err}
     */
    static @NonNull Err err(@NonNull final AnyError err) {
        return new Err(err);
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
        return new Err(AnyError.from(errorMessages));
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

    @Override default IntResult res() { return this; }

    /**
     * Collect a stream of {@link IntResult}s into a {@link IntResultBatch}.
     * Since we don't have primitive lists, this function creates an array using an intermediate
     * {@link IntStream#builder}.
     * @return a collector that generates a ResultBatch
     */
    static Collector<IntResult, ?, IntResultBatch> batch() {
        return IntResultBatch.collector();
    }

    /**
     * Access the ok value or throw an exception if this result is not an Ok.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this Result is not actually an Ok
     * @deprecated Use exhaustive pattern matching ({@code instanceof IntResult.Ok} / {@code instanceof IntResult.Err}
     *     with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}), {@link ResultFold},
     *     {@link Oks#extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default int expectOk() {
        throw new IllegalStateException("Expected IntResult to be an Ok instance, but it was not");
    }

    /**
     * Return the ok value wrapped in an {@link OptionalInt}, or {@link OptionalInt#empty()} if this is an {@link Err}.
     *
     * @return an {@link OptionalInt} containing the ok value, or empty if this is an {@link Err}
     */
    default OptionalInt opt() {
        return OptionalInt.empty();
    }

    /**
     * Perform the appropriate mapping operation on this IntResult.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return the result with the appropriate function applied
     */
     IntResult map(Function<AnyError, AnyError> fnErr, IntUnaryOperator fnOk);

    @Override default @NotNull IntResult mapErr(final @NotNull Function<AnyError, AnyError> fn) { return this; }
    @Override default @NotNull IntResult withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) { return this; }

    /**
     * Apply the mapping function to the ok value if this is an Ok, otherwise return this
     * @param fn the function to apply to an ok value
     * @return a new result with the ok mapped or this unmodified if this is an err
     */
    default IntResult map(final IntUnaryOperator fn) { return this; }

    /**
     * Map the ok value to an unboxed {@code long} if this is an {@link Ok}, or propagate the error as a {@link LongResult.Err}.
     *
     * @param fn the mapping function
     * @return a {@link LongResult} containing the mapped {@code long} or the existing error
     */
    LongResult mapToLong(IntToLongFunction fn);

    /**
     * Map the ok value to an unboxed {@code double} if this is an {@link Ok}, or propagate the error as a {@link DoubleResult.Err}.
     *
     * @param fn the mapping function
     * @return a {@link DoubleResult} containing the mapped {@code double} or the existing error
     */
    DoubleResult mapToDouble(IntToDoubleFunction fn);
    /**
     * Convert this {@code IntResult} into a {@link Result} by applying {@code fn} to the ok value.
     *
     * @param fn the mapping function
     * @param <Z> the mapped ok type
     * @return a {@link Result} with this ok {@code int} mapped to an object, or the existing error
     */
    <Z> Result<Z> mapToObj(IntFunction<Z> fn);

    /**
     * Apply the supplied predicate to the wrapped ok value or return true if this is an err.
     * Semantically, {@code return (this instanceof Err || fn.test(ok))}
     * If you want {@code &&} semantics, use {@link #isOkAnd(IntPredicate)}
     * @param fn the predicate to apply to the ok value
     * @return true if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean filter(IntPredicate fn) {
        return true;
    }

    /**
     * Apply the supplied predicate to the wrapped ok value or return false if this is an error.
     * Semantically, {@code return (this instanceof Ok && fn.test(ok))}
     * If you want {@code ||} semantics, use {@link #filter(IntPredicate)}
     * @param fn the predicate to apply to the ok value
     * @return false if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean isOkAnd(IntPredicate fn) { return false; }

    @Override default @NonNull IntResult peek(@NonNull Consumer<IntResult> fn) {
        fn.accept(this);
        return this;
    }

    @Override default @NonNull IntResult ifErr(final @NonNull Consumer<AnyError> fn) {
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
    default IntResult ifOk(IntConsumer fn) {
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
    default IntResult recoverIf(Predicate<AnyError> testFn, ToIntFunction<AnyError> mapFn) { return this; }

    /**
     * If this result is an ok, apply the supplied predicate, and if that returns true, apply the
     * supplied mapping function to the ok value and return an err result with the result.
     * @param testFn the predicate to apply to the ok value
     * @param mapFn the mapping function to apply to the ok value
     * @return a new result with the ok value mapped to an err if this is an ok and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default IntResult failIf(IntPredicate testFn, IntFunction<AnyError> mapFn) { return this; }

    /**
     * Apply the supplied mapping function, which itself returns a {@link IntResult}, to this result's err value
     * if it is an {@link Err}.
     * Comparable to {@link #flatMap(IntFunction)}, except it operates on the {@link Err} value.
     *
     * @param fn a function returning a {@link IntResult}
     * @return {@code this} if this result is already an {@link Ok}, otherwise the result of applying {@code fn} to the err value
     */
    IntResult flatRecover(Function<AnyError, IntResult> fn);

    /**
     * Apply the supplied mapping function, which itself returns a {@link IntResult}, to this result's ok value
     * if it is an {@link Ok}.
     * Comparable to {@link #flatRecover(Function)}, except it operates on the {@link Ok} value.
     *
     * @param fn a function returning a {@link IntResult}
     * @return {@code this} if this result is already an {@link Err}, otherwise the result of applying {@code fn} to the ok value
     */
    IntResult flatMap(IntFunction<IntResult> fn);

    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link Result}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @param <Z> the output ok type
     * @return the resulting {@link Result}
     */
    @NonNull <Z> Result<Z> flatMapToObj(@NonNull IntFunction<Result<Z>> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link LongResult}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @return the resulting {@link LongResult}
     */
    @NonNull LongResult flatMapToLong(@NonNull IntFunction<LongResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link DoubleResult}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @return the resulting {@link DoubleResult}
     */
    @NonNull DoubleResult flatMapToDouble(@NonNull IntFunction<DoubleResult> fn);
    /**
     * Apply {@code fn} to the ok value if this is an {@link Ok}, returning its {@link VoidResult}, or propagate the error.
     *
     * @param fn the flat-mapping function
     * @return the resulting {@link VoidResult}
     */
    @NonNull VoidResult flatMapToVoid(@NonNull IntFunction<VoidResult> fn);


    /**
     * Apply the appropriate mapping function and return the resulting value.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return a value of some common type, produced by applying the appropriate mapping function
     * @param <Z> the result type
     */
    <Z> Z reduce(Function<AnyError, Z> fnErr, IntFunction<Z> fnOk);

    /**
     * Call the appropriate side effect producing function and do not return anything.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     */
    void consume(Consumer<AnyError> fnErr, IntConsumer fnOk);

    /**
     * A {@link IntResult} variant wrapping an {@link AnyError}, obtained via {@link IntResult#err(AnyError)} and its overloads.
     *
     * @param value the wrapped {@link AnyError}
     */
    record Err(AnyError value) implements IntResult, AnyErrVariant {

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
        @Override public @NonNull Err intoInt() { return this; }
        @Override public @NonNull LongResult.Err intoLong() { return LongResult.err(value); }
        @Override public @NonNull DoubleResult.Err intoDouble() { return DoubleResult.err(value); }
        @Override public @NonNull VoidResult.Err intoVoid() { return VoidResult.err(value); }

        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { fn.accept(value); return false; }
        @Deprecated(forRemoval = true)
        @Override public @NotNull AnyError expectErr() { return value; }

        @Override public @NotNull Optional<AnyError> optErr() { return Optional.ofNullable(value); }

        @Override public IntResult map(final Function<AnyError, AnyError> fnErr, final IntUnaryOperator fnOk) {
            return err(fnErr.apply(value));
        }

        @Override public LongResult mapToLong(IntToLongFunction fn) { return LongResult.err(value); }
        @Override public DoubleResult mapToDouble(IntToDoubleFunction fn) { return DoubleResult.err(value); }
        @Override public <Z> Result<Z> mapToObj(IntFunction<Z> fn) { return Result.err(value); }

        @Override public Result<Integer> boxed() { return Result.err(value); }

        @Override public @NonNull Err mapErr(final @NonNull Function<AnyError, AnyError> fn) { return err(fn.apply(value)); }
        @Override public @NonNull Err withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) {
            return err(value.withContext(msgFormat, args));
        }

        @Override public boolean filterErr(final @NotNull Predicate<AnyError> fn) { return fn.test(value); }

        @Override public boolean isErrAnd(final @NotNull Predicate<AnyError> fn) { return fn.test(value); }

        @Override public @NonNull IntResult ifErr(final @NonNull Consumer<AnyError> fn) {
            fn.accept(value);
            return this;
        }

        @Override public IntResult recoverIf(final Predicate<AnyError> testFn, final ToIntFunction<AnyError> mapFn) {
            if (testFn.test(value)) {
                return ok(mapFn.applyAsInt(value));
            }
            return this;
        }

        @Override public IntResult flatMap(final IntFunction<IntResult> fn) { return this; }
        @Override public @NonNull <Z> Result<Z> flatMapToObj(@NonNull IntFunction<Result<Z>> fn) { return into(); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull IntFunction<LongResult> fn) { return intoLong(); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull IntFunction<DoubleResult> fn) { return intoDouble(); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull IntFunction<VoidResult> fn) { return intoVoid(); }

        @Override public IntResult flatRecover(final Function<AnyError, IntResult> fn) {
            return fn.apply(value);
        }

        @Override public <Z> Z reduce(final Function<AnyError, Z> fnErr, final IntFunction<Z> fnOk) {
            return fnErr.apply(value);
        }
        @Override public void consume(final Consumer<AnyError> fnErr, final IntConsumer fnOk) {
            fnErr.accept(value);
        }
    }

    /**
     * An IntResult implementation that wraps an ok value, obtained by calling {@link IntResult#ok(int)}.
     * To access {@link Ok#value}, obtain an {@code Ok} by pattern matching with {@code instanceof}:
     * <pre>{@code
     * final IntResult res = ...;
     * if (res instanceof IntResult.Ok o) {
     *     final int value = o.value();
     * }
     * }</pre>
     * When assigning an outer {@code final} variable in Java 17 (which lacks exhaustive {@code if}
     * analysis on sealed types), close the chain with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}:
     * <pre>{@code
     * final int value; {
     *     final IntResult res = ...;
     *     if (res instanceof IntResult.Err e) return e;
     *     else if (res instanceof IntResult.Ok o) value = o.value();
     *     else throw Expect.exhaustiveMatchOnSealedType(IntResult.class);
     * }
     * }</pre>
     *
     * @param value the wrapped {@code int} ok value
     */
    record Ok(int value) implements IntResult {

        @Override public boolean isOk() { return true; }

        @Deprecated(forRemoval = true)
        @Override public int expectInt() { return value; }
        @Deprecated(forRemoval = true)
        @Override public int expectOk() { return value; }
        @Deprecated(forRemoval = true)
        @Override public @NotNull Integer expectObj() { return value; }

        @Override public OptionalInt opt() { return OptionalInt.of(value); }

        @Override public IntResult map(final Function<AnyError, AnyError> fnErr, final IntUnaryOperator fnOk) {
            return ok(fnOk.applyAsInt(value));
        }

        @Override public IntResult map(final IntUnaryOperator fn) { return ok(fn.applyAsInt(value)); }
        @Override public LongResult mapToLong(IntToLongFunction fn) { return LongResult.ok(fn.applyAsLong(value)); }
        @Override public DoubleResult mapToDouble(IntToDoubleFunction fn) { return DoubleResult.ok(fn.applyAsDouble(value)); }
        @Override public <Z> Result<Z> mapToObj(IntFunction<Z> fn) { return Result.ok(fn.apply(value)); }
        @Override public Result<Integer> boxed() { return Result.ok(value); }

        @Override public boolean filter(final IntPredicate fn) { return fn.test(value); }
        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { return true; }
        @Override public boolean isOkAnd(IntPredicate fn) { return fn.test(value); }

        @Override public IntResult ifOk(final IntConsumer fn) {
            fn.accept(value);
            return this;
        }

        @Override public IntResult failIf(final IntPredicate testFn, final IntFunction<AnyError> mapFn) {
            if (testFn.test(value)) {
                return err(mapFn.apply(value));
            }
            return this;
        }

        @Override public IntResult flatRecover(final Function<AnyError, IntResult> fn) {
            return this;
        }
        @Override public IntResult flatMap(final IntFunction<IntResult> fn) { return fn.apply(value); }
        @Override public @NonNull <Z> Result<Z> flatMapToObj(@NonNull IntFunction<Result<Z>> fn) { return fn.apply(value); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull IntFunction<LongResult> fn) { return fn.apply(value); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull IntFunction<DoubleResult> fn) { return fn.apply(value); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull IntFunction<VoidResult> fn) { return fn.apply(value); }

        @Override public <Z> Z reduce(final Function<AnyError, Z> fnErr, final IntFunction<Z> fnOk) {
            return fnOk.apply(value);
        }

        @Override public void consume(final Consumer<AnyError> fnErr, final IntConsumer fnOk) {
            fnOk.accept(value);
        }
    }

    /**
     * Companion methods returning functions operating on the {@link Err} side of {@link IntResult}, for use in stream pipelines.
     */
    final class Errs {
        /**
         * Return a function delegating to {@link IntResult#mapErr(Function)}.
         *
         * @param fn the error mapping function
         * @return a function applying {@code res.mapErr(fn)}
         */
        public static Function<IntResult, IntResult> map(final Function<AnyError, AnyError> fn) {
            return res -> res.mapErr(fn);
        }

        /**
         * Return a predicate delegating to {@link IntResult#filterErr(Predicate)}.
         *
         * @param fn the error predicate
         * @return a predicate testing {@code res.filterErr(fn)}
         */
        public static  Predicate<IntResult> filter(final Predicate<AnyError> fn) {
            return res -> res.filterErr(fn);
        }
        /**
         * Return a predicate delegating to {@link IntResult#isErrAnd(Predicate)}.
         *
         * @param fn the error predicate
         * @return a predicate testing {@code res.isErrAnd(fn)}
         */
        public static  Predicate<IntResult> isErrAnd(final Predicate<AnyError> fn) {
            return res -> res.isErrAnd(fn);
        }

        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and drops {@link Ok} elements.
         *
         * @return a {@code mapMulti} extractor for error values
         */
        public static @NonNull BiConsumer<IntResult, Consumer<AnyError>> extract() {
            return IntResult::ifErr;
        }
        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and passes each {@link Ok} value to {@code onOk}.
         *
         * @param onOk the consumer invoked for each {@link Ok} value
         * @return a {@code mapMulti} extractor for error values
         */
        public static @NonNull BiConsumer<IntResult, Consumer<AnyError>> extractOr(@NonNull final IntConsumer onOk) {
            return (res, fnKeep) -> res.consume(fnKeep, onOk);
        }

        /**
         * Return a function delegating to {@link IntResult#recoverIf(Predicate, ToIntFunction)}.
         *
         * @param testFn the error predicate
         * @param mapFn the recovery mapping function
         * @return a function applying {@code res.recoverIf(testFn, mapFn)}
         */
        public static  Function<IntResult, IntResult> recoverIf(
                final Predicate<AnyError> testFn, final ToIntFunction<AnyError> mapFn) {
            return res -> res.recoverIf(testFn, mapFn);
        }

        /**
         * Return a function delegating to {@link IntResult#flatRecover(Function)}.
         *
         * @param fn the recovery mapping function
         * @return a function applying {@code res.flatRecover(fn)}
         */
        public static Function<IntResult, IntResult> flatRecover(
                final Function<AnyError, IntResult> fn) {
            return res -> res.flatRecover(fn);
        }

        /**
         * Return a consumer delegating to {@link IntResult#ifErr(Consumer)}.
         *
         * @param fn the error consumer
         * @return a consumer invoking {@code res.ifErr(fn)}
         */
        public static Consumer<IntResult> ifErr(final Consumer<AnyError> fn) {
            return res -> res.ifErr(fn);
        }

        private Errs() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }

    /**
     * Companion methods returning functions operating on the {@link Ok} side of {@link IntResult}, for use in stream pipelines.
     */
    final class Oks {
        /**
         * Return a function delegating to {@link IntResult#map(IntUnaryOperator)}.
         *
         * @param fn the ok mapping operator
         * @return a function applying {@code res.map(fn)}
         */
        public static Function<IntResult, IntResult> map(final IntUnaryOperator fn) {
            return res -> res.map(fn);
        }

        /**
         * Return a predicate delegating to {@link IntResult#filter(IntPredicate)}.
         *
         * @param fn the ok predicate
         * @return a predicate testing {@code res.filter(fn)}
         */
        public static  Predicate<IntResult> filter(final IntPredicate fn) {
            return res -> res.filter(fn);
        }
        /**
         * Return a predicate delegating to {@link IntResult#isOkOrPeek(Consumer)}.
         *
         * @param fn the error consumer invoked for {@link Err} instances
         * @return a predicate testing {@code res.isOkOrPeek(fn)}
         * @deprecated Use {@link #extractOr(Consumer)} with {@code Stream#mapMultiToInt} instead.
         */
        @Deprecated(forRemoval = true)
        public static @NonNull Predicate<IntResult> isOkOrPeek(@NonNull final Consumer<AnyError> fn) {
            return res -> res.isOkOrPeek(fn);
        }
        /**
         * Return a predicate delegating to {@link IntResult#isOkAnd(IntPredicate)}.
         *
         * @param fn the ok predicate
         * @return a predicate testing {@code res.isOkAnd(fn)}
         */
        public static  Predicate<IntResult> isOkAnd(final IntPredicate fn) {
            return res -> res.isOkAnd(fn);
        }

        /**
         * Return a {@link BiConsumer} for {@code Stream#mapMultiToInt} that emits
         * the unboxed ok value of each {@link Ok} and drops {@link Err} elements.
         *
         * @return a {@code mapMultiToInt} extractor for ok values
         */
        public static @NonNull BiConsumer<IntResult, IntConsumer> extract() {
            return IntResult::ifOk;
        }
        /**
         * Return a {@link BiConsumer} for {@code Stream#mapMultiToInt} that emits
         * the unboxed ok value of each {@link Ok} and passes each {@link Err}'s error to {@code onErr}.
         *
         * @param onErr the consumer invoked for each {@link Err}
         * @return a {@code mapMultiToInt} extractor for ok values
         */
        public static @NonNull BiConsumer<IntResult, IntConsumer> extractOr(@NonNull final Consumer<AnyError> onErr) {
            return (res, fnKeep) -> res.consume(onErr, fnKeep);
        }

        /**
         * Return a function delegating to {@link IntResult#failIf(IntPredicate, IntFunction)}.
         *
         * @param testFn the ok predicate
         * @param mapFn the error mapping function
         * @return a function applying {@code res.failIf(testFn, mapFn)}
         */
        public static  Function<IntResult, IntResult> failIf(
                final IntPredicate testFn, final IntFunction<AnyError> mapFn) {
            return res -> res.failIf(testFn, mapFn);
        }

        /**
         * Return a function delegating to {@link IntResult#flatMap(IntFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMap(fn)}
         */
        public static Function<IntResult, IntResult> flatMap(final IntFunction<IntResult> fn) {
            return res -> res.flatMap(fn);
        }
        /**
         * Return a function delegating to {@link IntResult#flatMapToObj(IntFunction)}.
         *
         * @param fn the flat-mapping function
         * @param <Z> the output ok type
         * @return a function applying {@code res.flatMapToObj(fn)}
         */
        public static <Z> @NonNull Function<IntResult, Result<Z>> flatMapToObj(@NonNull IntFunction<Result<Z>> fn) {
            return res -> res.flatMapToObj(fn);
        }
        /**
         * Return a function delegating to {@link IntResult#flatMapToLong(IntFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMapToLong(fn)}
         */
        public static @NonNull Function<IntResult, LongResult> flatMapToLong(@NonNull IntFunction<LongResult> fn) {
            return res -> res.flatMapToLong(fn);
        }
        /**
         * Return a function delegating to {@link IntResult#flatMapToDouble(IntFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMapToDouble(fn)}
         */
        public static @NonNull Function<IntResult, DoubleResult> flatMapToDouble(@NonNull IntFunction<DoubleResult> fn) {
            return res -> res.flatMapToDouble(fn);
        }
        /**
         * Return a function delegating to {@link IntResult#flatMapToVoid(IntFunction)}.
         *
         * @param fn the flat-mapping function
         * @return a function applying {@code res.flatMapToVoid(fn)}
         */
        public static @NonNull Function<IntResult, VoidResult> flatMapToVoid(@NonNull IntFunction<VoidResult> fn) {
            return res -> res.flatMapToVoid(fn);
        }

        /**
         * Return a consumer delegating to {@link IntResult#ifOk(IntConsumer)}.
         *
         * @param fn the ok consumer
         * @return a consumer invoking {@code res.ifOk(fn)}
         */
        public static  Consumer<IntResult> ifOk(final IntConsumer fn) {
            return res -> res.ifOk(fn);
        }

        /**
         * Return a function delegating to {@link IntResult#mapToObj(IntFunction)}.
         *
         * @param fn the mapping function
         * @param <OK> the output ok type
         * @return a function applying {@code res.mapToObj(fn)}
         */
        public static <OK> Function<IntResult, Result<OK>> mapToObj(IntFunction<OK> fn) {
            return res -> res.mapToObj(fn);
        }
        /**
         * Return a function delegating to {@link IntResult#mapToLong(IntToLongFunction)}.
         *
         * @param fn the mapping function
         * @return a function applying {@code res.mapToLong(fn)}
         */
        public static Function<IntResult, LongResult> mapToLong(IntToLongFunction fn) {
            return res -> res.mapToLong(fn);
        }
        /**
         * Return a function delegating to {@link IntResult#mapToDouble(IntToDoubleFunction)}.
         *
         * @param fn the mapping function
         * @return a function applying {@code res.mapToDouble(fn)}
         */
        public static Function<IntResult, DoubleResult> mapToDouble(IntToDoubleFunction fn) {
            return res -> res.mapToDouble(fn);
        }

        private Oks() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }
}
