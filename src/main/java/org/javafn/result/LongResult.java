package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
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

public sealed interface LongResult extends AnyResult<Long, LongResult> permits LongResult.Err, LongResult.Ok {
    /** Create a new Result wrapping a successful integer value. */
    static Ok ok(final long ok) {
        return new LongResult.Ok(ok);
    }
    /**
     * Create a new LongResult wrapping a successful value, dropping type information
     * so that the return value is an LongResult, not an Ok.
     * see {@link #res()}
     */
    static @NonNull LongResult okRes(final long ok) {
        return ok(ok);
    }

    /** Create a new LongResult wrapping an error value. */
    static Err err(final AnyError err) {
        return new LongResult.Err(err);
    }
    /** Create a new LongResult wrapping an error message. */
    static @NonNull Err err(@NonNull @PrintFormat final String errorMessage, final Object... args) {
        return new Err(AnyError.from(errorMessage, args));
    }
    /** Create a new LongResult wrapping a list of error messages. */
    static Err err(final List<String> errorMessages) {
        return new LongResult.Err(AnyError.from(errorMessages));
    }
    /** Create a new LongResult wrapping an exception. */
    static <E extends Exception> @NonNull Err err(@NonNull final E e) {return new Err(AnyError.from(e));}
    @Deprecated(forRemoval = true)
    static <E extends Exception> @NonNull Err err(@NonNull final E e, @Nullable final String errorMessage) {
        return new Err(AnyError.from(e, errorMessage));
    }
    static <E extends Enum<E>> @NonNull Err err(@NonNull final E e) { return new Err(AnyError.from(e)); }
    @Deprecated(forRemoval = true)
    static <E extends Enum<E>> @NonNull Err err(@NonNull final E e, @Nullable final String errorMessage) {
        return new Err(AnyError.from(e, errorMessage));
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
    <Z> Result<Z> mapToObj(LongFunction<Z> fn);
    IntResult mapToInt(LongToIntFunction fn);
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
     * Comparable to {@link #flatMap(LongFunction)}, except calling the function on the Err value and returning a flat Result.
     * @param fn a function that returns a result with the same ok type as this Result
     * @return this, if this Result is already an ok, otherwise, the result of applying the function to the err value
     */
    LongResult flatRecover(Function<AnyError, LongResult> fn);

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
    LongResult flatMap(LongFunction<LongResult> fn);
    @NonNull <Z> Result<Z> flatMapToObj(@NonNull LongFunction<Result<Z>> fn);
    @NonNull IntResult flatMapToInt(@NonNull LongFunction<IntResult> fn);
    @NonNull DoubleResult flatMapToDouble(@NonNull LongFunction<DoubleResult> fn);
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

        public <Z> @NonNull Result.Err<Z> into() { return Result.err(value); }
        public @NonNull IntResult.Err intoInt() { return IntResult.err(value); }
        public @NonNull Err intoLong() { return this; }
        public @NonNull DoubleResult.Err intoDouble() { return DoubleResult.err(value); }
        public @NonNull VoidResult.Err intoVoid() { return VoidResult.err(value); }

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

        @Override public @NotNull LongResult mapErr(final @NonNull Function<AnyError, AnyError> fn) { return err(fn.apply(value)); }
        @Override public @NonNull LongResult withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) {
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

    final class Errs {
        public static Function<LongResult, LongResult> map(final Function<AnyError, AnyError> fn) {
            return res -> res.mapErr(fn);
        }

        public static  Predicate<LongResult> filter(final Predicate<AnyError> fn) {
            return res -> res.filterErr(fn);
        }
        public static  Predicate<LongResult> isErrAnd(final Predicate<AnyError> fn) {
            return res -> res.isErrAnd(fn);
        }

        public static @NonNull BiConsumer<LongResult, Consumer<AnyError>> extract() {
            return LongResult::ifErr;
        }
        public static @NonNull BiConsumer<LongResult, Consumer<AnyError>> extractOr(@NonNull final LongConsumer onOk) {
            return (res, fnKeep) -> res.consume(fnKeep, onOk);
        }

        public static  Function<LongResult, LongResult> recoverIf(
                final Predicate<AnyError> testFn, final ToLongFunction<AnyError> mapFn) {
            return res -> res.recoverIf(testFn, mapFn);
        }

        public static Function<LongResult, LongResult> flatRecover(
                final Function<AnyError, LongResult> fn) {
            return res -> res.flatRecover(fn);
        }

        public static Consumer<LongResult> ifErr(final Consumer<AnyError> fn) {
            return res -> res.ifErr(fn);
        }

        private Errs() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }

    final class Oks {
        public static Function<LongResult, LongResult> map(final LongUnaryOperator fn) {
            return res -> res.map(fn);
        }

        public static  Predicate<LongResult> filter(final LongPredicate fn) {
            return res -> res.filter(fn);
        }
        @Deprecated(forRemoval = true)
        public static @NonNull Predicate<LongResult> isOkOrPeek(@NonNull final Consumer<AnyError> fn) {
            return res -> res.isOkOrPeek(fn);
        }
        public static  Predicate<LongResult> isOkAnd(final LongPredicate fn) {
            return res -> res.isOkAnd(fn);
        }

        public static @NonNull BiConsumer<LongResult, LongConsumer> extract() {
            return LongResult::ifOk;
        }
        public static @NonNull BiConsumer<LongResult, LongConsumer> extractOr(@NonNull final Consumer<AnyError> onErr) {
            return (res, fnKeep) -> res.consume(onErr, fnKeep);
        }

        public static  Function<LongResult, LongResult> failIf(
                final LongPredicate testFn, final LongFunction<AnyError> mapFn) {
            return res -> res.failIf(testFn, mapFn);
        }

        public static Function<LongResult, LongResult> flatMap(final LongFunction<LongResult> fn) {
            return res -> res.flatMap(fn);
        }
        public static <Z> @NonNull Function<LongResult, Result<Z>> flatMapToObj(@NonNull LongFunction<Result<Z>> fn) {
            return res -> res.flatMapToObj(fn);
        }
        public static @NonNull Function<LongResult, IntResult> flatMapToInt(@NonNull LongFunction<IntResult> fn) {
            return res -> res.flatMapToInt(fn);
        }
        public static @NonNull Function<LongResult, DoubleResult> flatMapToDouble(@NonNull LongFunction<DoubleResult> fn) {
            return res -> res.flatMapToDouble(fn);
        }
        public static @NonNull Function<LongResult, VoidResult> flatMapToVoid(@NonNull LongFunction<VoidResult> fn) {
            return res -> res.flatMapToVoid(fn);
        }

        public static  Consumer<LongResult> ifOk(final LongConsumer fn) {
            return res -> res.ifOk(fn);
        }

        public static <OK> Function<LongResult, Result<OK>> mapToObj(LongFunction<OK> fn) {
            return res -> res.mapToObj(fn);
        }
        public static Function<LongResult, IntResult> mapToInt(LongToIntFunction fn) {
            return res -> res.mapToInt(fn);
        }
        public static Function<LongResult, DoubleResult> mapToDouble(LongToDoubleFunction fn) {
            return res -> res.mapToDouble(fn);
        }

        private Oks() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }
}
