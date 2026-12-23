package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.intellij.lang.annotations.PrintFormat;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;
import java.util.function.DoubleToIntFunction;
import java.util.function.DoubleToLongFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collector;
import java.util.stream.DoubleStream;

public sealed interface DoubleResult extends AnyResult<Double, DoubleResult> permits DoubleResult.Err, DoubleResult.Ok {
    /** Create a new Result wrapping a successful integer value. */
    static Ok ok(final double ok) {
        return new DoubleResult.Ok(ok);
    }
    /**
     * Create a new DoubleResult wrapping a successful value, dropping type information
     * so that the return value is an DoubleResult, not an Ok.
     * see {@link #res()}
     */
    static @NonNull DoubleResult okRes(final double ok) {
        return ok(ok);
    }

    /** Create a new DoubleResult wrapping an error value. */
    static Err err(final AnyError err) {
        return new DoubleResult.Err(err);
    }
    /** Create a new DoubleResult wrapping an error message. */
    static @NonNull Err err(@NonNull @PrintFormat final String errorMessage, final Object... args) {
        return new Err(AnyError.from(errorMessage, args));
    }
    /** Create a new DoubleResult wrapping a list of error messages. */
    static Err err(final List<String> errorMessages) {
        return new DoubleResult.Err(AnyError.from(errorMessages));
    }
    /** Create a new DoubleResult wrapping an exception. */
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

    @Override default DoubleResult res() { return this; }

    /**
     * Collect a stream of {@link DoubleResult}s into a {@link DoubleResultBatch}.
     * Since we don't have primitive lists, this function creates an array using an intermediate
     * {@link DoubleStream#builder}.
     * @return a collector that generates a ResultBatch
     */
    static Collector<DoubleResult, ?, DoubleResultBatch> batch() {
        return DoubleResultBatch.collector();
    }

    /**
     * Access the ok value or throw an exception if this result is not an Ok.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this Result is not actually an Ok
     * @deprecated Use exhaustive pattern matching ({@code instanceof DoubleResult.Ok} / {@code instanceof DoubleResult.Err}
     *     with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}), {@link ResultFold},
     *     {@link Oks#extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default double expectOk() {
        throw new IllegalStateException("Expected DoubleResult to be an Ok instance, but it was not");
    }

    default OptionalDouble opt() {
        return OptionalDouble.empty();
    }

    /**
     * Perform the appropriate mapping operation on this DoubleResult.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return the result with the appropriate function applied
     */
    DoubleResult map(Function<AnyError, AnyError> fnErr, DoubleUnaryOperator fnOk);

    @Override default @NotNull DoubleResult mapErr(final @NonNull Function<AnyError, AnyError> fn) { return this; }
    @Override default @NonNull DoubleResult withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) { return this; }

    /**
     * Apply the mapping function to the ok value if this is an Ok, otherwise return this
     * @param fn the function to apply to an ok value
     * @return a new result with the ok mapped or this unmodified if this is an err
     */
    default DoubleResult map(final DoubleUnaryOperator fn) { return this; }

    IntResult mapToInt(DoubleToIntFunction fn);
    LongResult mapToLong(DoubleToLongFunction fn);
    /**
     * Convert this DoubleResult into a {@link Result<Z>} by calling the supplied mapping function.
     * @return a Result with this ok double value mapped to an object or the err value unchanged
     */
    <Z> Result<Z> mapToObj(DoubleFunction<Z> fn);

    /**
     * Apply the supplied predicate to the wrapped ok value or return true if this is an err.
     * Semantically, {@code return (this instanceof Err || fn.test(ok))}
     * If you want {@code &&} semantics, use {@link #isOkAnd(DoublePredicate)}
     * @param fn the predicate to apply to the ok value
     * @return true if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean filter(DoublePredicate fn) {
        return true;
    }

    /**
     * Apply the supplied predicate to the wrapped ok value or return false if this is an error.
     * Semantically, {@code return (this instanceof Ok && fn.test(ok))}
     * If you want {@code ||} semantics, use {@link #filter(DoublePredicate)}
     * @param fn the predicate to apply to the ok value
     * @return false if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean isOkAnd(DoublePredicate fn) { return false; }

    @Override default @NonNull DoubleResult peek(@NonNull Consumer<DoubleResult> fn) {
        fn.accept(this);
        return this;
    }

    @Override default @NotNull DoubleResult ifErr(final @NotNull Consumer<AnyError> fn) {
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
    default DoubleResult ifOk(DoubleConsumer fn) {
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
    default DoubleResult recoverIf(Predicate<AnyError> testFn, ToDoubleFunction<AnyError> mapFn) { return this; }

    /**
     * If this result is an ok, apply the supplied predicate, and if that returns true, apply the
     * supplied mapping function to the ok value and return an err result with the result.
     * @param testFn the predicate to apply to the ok value
     * @param mapFn the mapping function to apply to the ok value
     * @return a new result with the ok value mapped to an err if this is an ok and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default DoubleResult failIf(DoublePredicate testFn, DoubleFunction<AnyError> mapFn) { return this; }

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
     * Comparable to {@link #flatMap(DoubleFunction)}, except calling the function on the Err value and returning a flat Result.
     * @param fn a function that returns a result with the same ok type as this Result
     * @return this, if this Result is already an ok, otherwise, the result of applying the function to the err value
     */
    DoubleResult flatRecover(Function<AnyError, DoubleResult> fn);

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
    DoubleResult flatMap(DoubleFunction<DoubleResult> fn);
    @NonNull <Z> Result<Z> flatMapToObj(@NonNull DoubleFunction<Result<Z>> fn);
    @NonNull IntResult flatMapToInt(@NonNull DoubleFunction<IntResult> fn);
    @NonNull LongResult flatMapToLong(@NonNull DoubleFunction<LongResult> fn);
    @NonNull VoidResult flatMapToVoid(@NonNull DoubleFunction<VoidResult> fn);

    /**
     * Apply the appropriate mapping function and return the resulting value.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return a value of some common type, produced by applying the appropriate mapping function
     * @param <Z> the result type
     */
    <Z> Z reduce(Function<AnyError, Z> fnErr, DoubleFunction<Z> fnOk);

    /**
     * Call the appropriate side effect producing function and do not return anything.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     */
    void consume(Consumer<AnyError> fnErr, DoubleConsumer fnOk);

    record Err(AnyError value) implements DoubleResult, AnyErrVariant {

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
        public @NonNull LongResult.Err intoLong() { return LongResult.err(value); }
        public @NonNull Err intoDouble() { return this; }
        public @NonNull VoidResult.Err intoVoid() { return VoidResult.err(value); }

        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { fn.accept(value); return false; }
        @Deprecated(forRemoval = true)
        @Override public @NotNull AnyError expectErr() { return value; }

        @Override public @NotNull Optional<AnyError> optErr() { return Optional.ofNullable(value); }

        @Override public DoubleResult map(final Function<AnyError, AnyError> fnErr, final DoubleUnaryOperator fnOk) {
            return err(fnErr.apply(value));
        }

        @Override public IntResult mapToInt(DoubleToIntFunction fn) { return IntResult.err(value); }
        @Override public LongResult mapToLong(DoubleToLongFunction fn) { return LongResult.err(value); }
        @Override public <Z> Result<Z> mapToObj(DoubleFunction<Z> fn) { return Result.err(value); }
        @Override public Result<Double> boxed() { return Result.err(value); }

        @Override public @NotNull DoubleResult mapErr(final @NonNull Function<AnyError, AnyError> fn) { return err(fn.apply(value)); }
        @Override public @NonNull DoubleResult withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) {
            return err(value.withContext(msgFormat, args));
        }

        @Override public boolean filterErr(final @NotNull Predicate<AnyError> fn) { return fn.test(value); }

        @Override public boolean isErrAnd(@NotNull Predicate<AnyError> fn) { return fn.test(value); }

        @Override public @NonNull DoubleResult ifErr(final @NonNull Consumer<AnyError> fn) {
            fn.accept(value);
            return this;
        }

        @Override public DoubleResult recoverIf(final Predicate<AnyError> testFn, final ToDoubleFunction<AnyError> mapFn) {
            if (testFn.test(value)) {
                return ok(mapFn.applyAsDouble(value));
            }
            return this;
        }

        @Override public DoubleResult flatMap(final DoubleFunction<DoubleResult> fn) { return this; }
        @Override public @NonNull <Z> Result<Z> flatMapToObj(@NonNull DoubleFunction<Result<Z>> fn) { return into(); }
        @Override public @NonNull IntResult flatMapToInt(@NonNull DoubleFunction<IntResult> fn) { return intoInt(); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull DoubleFunction<LongResult> fn) { return intoLong(); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull DoubleFunction<VoidResult> fn) { return intoVoid(); }

        @Override public DoubleResult flatRecover(final Function<AnyError, DoubleResult> fn) {
            return fn.apply(value);
        }

        @Override public <Z> Z reduce(final Function<AnyError, Z> fnErr, final DoubleFunction<Z> fnOk) {
            return fnErr.apply(value);
        }
        @Override public void consume(final Consumer<AnyError> fnErr, final DoubleConsumer fnOk) {
            fnErr.accept(value);
        }
    }

    /**
     * A DoubleResult implementation that wraps an ok value, obtained by calling {@link DoubleResult#ok(double)}.
     * To access {@link Ok#value}, obtain an {@code Ok} by pattern matching with {@code instanceof}:
     * <pre>{@code
     * final DoubleResult res = ...;
     * if (res instanceof DoubleResult.Ok o) {
     *     final double value = o.value();
     * }
     * }</pre>
     * When assigning an outer {@code final} variable in Java 17 (which lacks exhaustive {@code if}
     * analysis on sealed types), close the chain with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}:
     * <pre>{@code
     * final double value; {
     *     final DoubleResult res = ...;
     *     if (res instanceof DoubleResult.Err e) return e;
     *     else if (res instanceof DoubleResult.Ok o) value = o.value();
     *     else throw Expect.exhaustiveMatchOnSealedType(DoubleResult.class);
     * }
     * }</pre>
     */
    record Ok(double value) implements DoubleResult {

        @Override public boolean isOk() { return true; }

        @Deprecated(forRemoval = true)
        @Override public double expectDouble() { return value; }
        @Deprecated(forRemoval = true)
        @Override public double expectOk() { return value; }
        @Deprecated(forRemoval = true)
        @Override public @NonNull Double expectObj() { return value; }

        @Override public OptionalDouble opt() { return OptionalDouble.of(value); }

        @Override public DoubleResult map(final Function<AnyError, AnyError> fnErr, final DoubleUnaryOperator fnOk) {
            return ok(fnOk.applyAsDouble(value));
        }

        @Override public DoubleResult map(final DoubleUnaryOperator fn) { return ok(fn.applyAsDouble(value)); }
        @Override public IntResult mapToInt(DoubleToIntFunction fn) { return IntResult.ok(fn.applyAsInt(value)); }
        @Override public LongResult mapToLong(DoubleToLongFunction fn) { return LongResult.ok(fn.applyAsLong(value)); }
        @Override public <Z> Result<Z> mapToObj(DoubleFunction<Z> fn) { return Result.ok(fn.apply(value)); }
        @Override public Result<Double> boxed() { return Result.ok(value); }

        @Override public boolean filter(final DoublePredicate fn) { return fn.test(value); }
        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { return true; }
        @Override public boolean isOkAnd(DoublePredicate fn) { return fn.test(value); }

        @Override public DoubleResult ifOk(final DoubleConsumer fn) {
            fn.accept(value);
            return this;
        }

        @Override public DoubleResult failIf(final DoublePredicate testFn, final DoubleFunction<AnyError> mapFn) {
            if (testFn.test(value)) {
                return err(mapFn.apply(value));
            }
            return this;
        }

        @Override public DoubleResult flatRecover(final Function<AnyError, DoubleResult> fn) {
            return this;
        }
        @Override public DoubleResult flatMap(final DoubleFunction<DoubleResult> fn) { return fn.apply(value); }
        @Override public @NonNull <Z> Result<Z> flatMapToObj(@NonNull DoubleFunction<Result<Z>> fn) { return fn.apply(value); }
        @Override public @NonNull IntResult flatMapToInt(@NonNull DoubleFunction<IntResult> fn) { return fn.apply(value); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull DoubleFunction<LongResult> fn) { return fn.apply(value); }
        @Override public @NonNull VoidResult flatMapToVoid(@NonNull DoubleFunction<VoidResult> fn) { return fn.apply(value); }

        @Override public <Z> Z reduce(final Function<AnyError, Z> fnErr, final DoubleFunction<Z> fnOk) {
            return fnOk.apply(value);
        }

        @Override public void consume(final Consumer<AnyError> fnErr, final DoubleConsumer fnOk) {
            fnOk.accept(value);
        }
    }

    final class Errs {
        public static Function<DoubleResult, DoubleResult> map(final Function<AnyError, AnyError> fn) {
            return res -> res.mapErr(fn);
        }

        public static  Predicate<DoubleResult> filter(final Predicate<AnyError> fn) {
            return res -> res.filterErr(fn);
        }
        public static  Predicate<DoubleResult> isErrAnd(final Predicate<AnyError> fn) {
            return res -> res.isErrAnd(fn);
        }

        public static @NonNull BiConsumer<DoubleResult, Consumer<AnyError>> extract() {
            return DoubleResult::ifErr;
        }
        public static @NonNull BiConsumer<DoubleResult, Consumer<AnyError>> extractOr(@NonNull final DoubleConsumer onOk) {
            return (res, fnKeep) -> res.consume(fnKeep, onOk);
        }

        public static  Function<DoubleResult, DoubleResult> recoverIf(
                final Predicate<AnyError> testFn, final ToDoubleFunction<AnyError> mapFn) {
            return res -> res.recoverIf(testFn, mapFn);
        }

        public static Function<DoubleResult, DoubleResult> flatRecover(
                final Function<AnyError, DoubleResult> fn) {
            return res -> res.flatRecover(fn);
        }

        public static Consumer<DoubleResult> ifErr(final Consumer<AnyError> fn) {
            return res -> res.ifErr(fn);
        }

        private Errs() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }

    final class Oks {
        public static Function<DoubleResult, DoubleResult> map(final DoubleUnaryOperator fn) {
            return res -> res.map(fn);
        }

        public static  Predicate<DoubleResult> filter(final DoublePredicate fn) {
            return res -> res.filter(fn);
        }
        @Deprecated(forRemoval = true)
        public static @NonNull Predicate<DoubleResult> isOkOrPeek(@NonNull final Consumer<AnyError> fn) {
            return res -> res.isOkOrPeek(fn);
        }
        public static  Predicate<DoubleResult> isOkAnd(final DoublePredicate fn) {
            return res -> res.isOkAnd(fn);
        }

        public static @NonNull BiConsumer<DoubleResult, DoubleConsumer> extract() {
            return DoubleResult::ifOk;
        }
        public static @NonNull BiConsumer<DoubleResult, DoubleConsumer> extractOr(@NonNull final Consumer<AnyError> onErr) {
            return (res, fnKeep) -> res.consume(onErr, fnKeep);
        }

        public static  Function<DoubleResult, DoubleResult> failIf(
                final DoublePredicate testFn, final DoubleFunction<AnyError> mapFn) {
            return res -> res.failIf(testFn, mapFn);
        }

        public static Function<DoubleResult, DoubleResult> flatMap(final DoubleFunction<DoubleResult> fn) {
            return res -> res.flatMap(fn);
        }
        public static <Z> @NonNull Function<DoubleResult, Result<Z>> flatMapToObj(@NonNull DoubleFunction<Result<Z>> fn) {
            return res -> res.flatMapToObj(fn);
        }
        public static @NonNull Function<DoubleResult, IntResult> flatMapToInt(@NonNull DoubleFunction<IntResult> fn) {
            return res -> res.flatMapToInt(fn);
        }
        public static @NonNull Function<DoubleResult, LongResult> flatMapToLong(@NonNull DoubleFunction<LongResult> fn) {
            return res -> res.flatMapToLong(fn);
        }
        public static @NonNull Function<DoubleResult, VoidResult> flatMapToVoid(@NonNull DoubleFunction<VoidResult> fn) {
            return res -> res.flatMapToVoid(fn);
        }

        public static  Consumer<DoubleResult> ifOk(final DoubleConsumer fn) {
            return res -> res.ifOk(fn);
        }

        public static <OK> Function<DoubleResult, Result<OK>> mapToObj(DoubleFunction<OK> fn) {
            return res -> res.mapToObj(fn);
        }
        public static Function<DoubleResult, IntResult> mapToInt(DoubleToIntFunction fn) {
            return res -> res.mapToInt(fn);
        }
        public static Function<DoubleResult, LongResult> mapToLong(DoubleToLongFunction fn) {
            return res -> res.mapToLong(fn);
        }

        private Oks() {
            throw new IllegalStateException("This is a static class and should never be instantiated");
        }
    }
}
