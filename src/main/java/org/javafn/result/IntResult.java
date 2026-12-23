package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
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

public sealed interface IntResult extends AnyResult<Integer, IntResult> permits IntResult.Err, IntResult.Ok {
     /** Create a new Result wrapping a successful integer value. */
    static Ok ok(final int ok) {
        return new Ok(ok);
    }
    /**
     * Create a new IntResult wrapping a successful value, dropping type information
     * so that the return value is an IntResult, not an Ok.
     * see {@link #res()}
     */
    static @NonNull IntResult okRes(final int ok) {
        return ok(ok);
    }

    /** Create a new IntResult wrapping an error value. */
    static Err err(final AnyError err) {
        return new Err(err);
    }
    /** Create a new IntResult wrapping an error message. */
    static @NonNull Err err(@NonNull @PrintFormat final String errorMessage, final Object... args) {
        return new Err(AnyError.from(errorMessage, args));
    }
    /** Create a new IntResult wrapping a list of error messages. */
    static Err err(final List<String> errorMessages) {
        return new Err(AnyError.from(errorMessages));
    }
    /** Create a new IntResult wrapping an exception. */
    static <E extends Exception> @NonNull Err err(@NonNull final E e) {return new Err(AnyError.from(e));}
    @Deprecated(forRemoval = true)
    static <E extends Exception> @NonNull Err err(@NonNull final E e, @Nullable final String errorMessage) {
        return new Err(AnyError.from(e, errorMessage));
    }
    static <E extends Enum<E>> @NonNull Err err(@NonNull final E e) { return new Err(AnyError.from(e)); }
    @Deprecated(forRemoval = true)
    static <E extends Enum<E>> @NonNull IntResult err(@NonNull final E e, @Nullable final String errorMessage) {
        return new Err(AnyError.from(e, errorMessage));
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

    LongResult mapToLong(IntToLongFunction fn);

    DoubleResult mapToDouble(IntToDoubleFunction fn);
    /**
     * Convert this IntResult into a {@link Result<Z>} by calling the supplied mapping function.
     * @return a Result with this ok int value mapped to an object or the err value unchanged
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
     * Apply the supplied mapping function, which itself returns a Result, to this Result's err value if it is an err.
     * If the mapping function returns an Err, return that err rather than an <pre>{@code Err<Err<o>,o>}</pre>.
     * In other words, if the supplied mapping function would result in
     * <pre>{@code
     * Result<Result<Foo>, Foo> res2 = res1.mapOk(...);
     * }</pre>
     * this function "flattens" it to
     * <pre>{@code
     * Result<Foo> res2 = res1.flatRecover(...);
     * }</pre>
     * Comparable to {@link #flatMap(IntFunction)}, except calling the function on the Err value and returning a flat Result.
     * @param fn a function that returns a result with the same ok type as this Result
     * @return this, if this Result is already an ok, otherwise, the result of applying the function to the err value
     */
    IntResult flatRecover(Function<AnyError, IntResult> fn);

    /**
     * Apply the supplied mapping function, which itself returns a Result, to this Result's ok value if it is an ok.
     * If the mapping function returns an Err, turn this into an Err rather than an <pre>{@code Ok<Err<o>>}</pre>.
     * In other words, if the supplied mapping function would result in
     * <pre>{@code
     * Result<Result<Foo>> res2 = res1.mapOk(...);
     * }</pre>
     * this function "flattens" it to
     * <pre>{@code
     * Result<Foo> res2 = res1.flatMap(...);
     * }</pre>
     * Comparable to {@link #flatRecover(Function)}, except calling the function on the Ok value and returning a flat Result.
     * @param fn a function that returns a result with the same error type as this Result
     * @return this, if this Result is already an Err, otherwise, the result of applying the function to the ok value
     */
    IntResult flatMap(IntFunction<IntResult> fn);

    @NonNull <Z> Result<Z> flatMapToObj(@NonNull IntFunction<Result<Z>> fn);
    @NonNull LongResult flatMapToLong(@NonNull IntFunction<LongResult> fn);
    @NonNull DoubleResult flatMapToDouble(@NonNull IntFunction<DoubleResult> fn);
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

        public <Z> @NonNull Result.Err<Z> into() { return Result.err(value); }
        public @NonNull Err intoInt() { return this; }
        public @NonNull LongResult.Err intoLong() { return LongResult.err(value); }
        public @NonNull DoubleResult.Err intoDouble() { return DoubleResult.err(value); }
        public @NonNull VoidResult.Err intoVoid() { return VoidResult.err(value); }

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

        @Override public @NotNull IntResult mapErr(final @NonNull Function<AnyError, AnyError> fn) { return err(fn.apply(value)); }
        @Override public @NotNull IntResult withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) {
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

    final class Errs {
        public static Function<IntResult, IntResult> map(final Function<AnyError, AnyError> fn) {
            return res -> res.mapErr(fn);
        }

        public static  Predicate<IntResult> filter(final Predicate<AnyError> fn) {
            return res -> res.filterErr(fn);
        }
        public static  Predicate<IntResult> isErrAnd(final Predicate<AnyError> fn) {
            return res -> res.isErrAnd(fn);
        }

        public static @NonNull BiConsumer<IntResult, Consumer<AnyError>> extract() {
            return IntResult::ifErr;
        }
        public static @NonNull BiConsumer<IntResult, Consumer<AnyError>> extractOr(@NonNull final IntConsumer onOk) {
            return (res, fnKeep) -> res.consume(fnKeep, onOk);
        }

        public static  Function<IntResult, IntResult> recoverIf(
                final Predicate<AnyError> testFn, final ToIntFunction<AnyError> mapFn) {
            return res -> res.recoverIf(testFn, mapFn);
        }

        public static Function<IntResult, IntResult> flatRecover(
                final Function<AnyError, IntResult> fn) {
            return res -> res.flatRecover(fn);
        }

        public static Consumer<IntResult> ifErr(final Consumer<AnyError> fn) {
            return res -> res.ifErr(fn);
        }

        private Errs() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }

    final class Oks {
        public static Function<IntResult, IntResult> map(final IntUnaryOperator fn) {
            return res -> res.map(fn);
        }

        public static  Predicate<IntResult> filter(final IntPredicate fn) {
            return res -> res.filter(fn);
        }
        @Deprecated(forRemoval = true)
        public static @NonNull Predicate<IntResult> isOkOrPeek(@NonNull final Consumer<AnyError> fn) {
            return res -> res.isOkOrPeek(fn);
        }
        public static  Predicate<IntResult> isOkAnd(final IntPredicate fn) {
            return res -> res.isOkAnd(fn);
        }

        public static @NonNull BiConsumer<IntResult, IntConsumer> extract() {
            return IntResult::ifOk;
        }
        public static @NonNull BiConsumer<IntResult, IntConsumer> extractOr(@NonNull final Consumer<AnyError> onErr) {
            return (res, fnKeep) -> res.consume(onErr, fnKeep);
        }

        public static  Function<IntResult, IntResult> failIf(
                final IntPredicate testFn, final IntFunction<AnyError> mapFn) {
            return res -> res.failIf(testFn, mapFn);
        }

        public static Function<IntResult, IntResult> flatMap(final IntFunction<IntResult> fn) {
            return res -> res.flatMap(fn);
        }
        public static <Z> @NonNull Function<IntResult, Result<Z>> flatMapToObj(@NonNull IntFunction<Result<Z>> fn) {
            return res -> res.flatMapToObj(fn);
        }
        public static @NonNull Function<IntResult, LongResult> flatMapToLong(@NonNull IntFunction<LongResult> fn) {
            return res -> res.flatMapToLong(fn);
        }
        public static @NonNull Function<IntResult, DoubleResult> flatMapToDouble(@NonNull IntFunction<DoubleResult> fn) {
            return res -> res.flatMapToDouble(fn);
        }
        public static @NonNull Function<IntResult, VoidResult> flatMapToVoid(@NonNull IntFunction<VoidResult> fn) {
            return res -> res.flatMapToVoid(fn);
        }

        public static  Consumer<IntResult> ifOk(final IntConsumer fn) {
            return res -> res.ifOk(fn);
        }

        public static <OK> Function<IntResult, Result<OK>> mapToObj(IntFunction<OK> fn) {
            return res -> res.mapToObj(fn);
        }
        public static Function<IntResult, LongResult> mapToLong(IntToLongFunction fn) {
            return res -> res.mapToLong(fn);
        }
        public static Function<IntResult, DoubleResult> mapToDouble(IntToDoubleFunction fn) {
            return res -> res.mapToDouble(fn);
        }

        private Oks() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }
}
