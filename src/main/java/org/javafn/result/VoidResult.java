package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.intellij.lang.annotations.PrintFormat;
import org.javafn.utils.Expect;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collector;

/**
 * An algebraic sum type that represents the possibly unsuccessful execution of an operation
 * that does not return a value on success.
 * <pre>{@code
 * someVoidOperation()
 *      .ifErr(ex -> System.err.println("An error occurred: " + ex.message()))
 *      .ifOk(() -> System.out.println("Operation completed successfully"));
 * }</pre>
 *
 * The {@link AnyResult#boxed()} method turns any result into the canonical {@link Result} type,
 * however {@code null} is not a valid value for {@link Result.Ok}.  Instead, VoidResult defines
 * a {@link Unit} type with a single value {@link Unit#NIL} so that the "boxed" version has a value.
 *
 * @see VoidResult.Err
 * @see VoidResult.Ok
 */
public sealed interface VoidResult extends AnyResult<VoidResult.Unit, VoidResult> permits VoidResult.Err, VoidResult.Ok {
    /**
     * Singleton placeholder type used when boxing a {@link VoidResult} into a {@link Result} via {@link #boxed()}.
     */
    enum Unit {
        /** The single {@code Unit} value. */
        NIL
    }

    /**
     * Return the singleton {@link Ok} indicating success with no associated value.
     *
     * @return {@link Ok#INSTANCE}
     */
    static @NonNull Ok ok() {return Ok.INSTANCE;}

    /**
     * Create a new {@link Err} wrapping an {@link AnyError}.
     *
     * @param err the error value
     * @return a new {@link Err}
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
    static  @NonNull Err err(@NonNull final List<String> errorMessages) {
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
    /**
     * Collect a stream of {@link VoidResult}s into a {@link VoidResultBatch}.
     *
     * @return a collector that produces a {@link VoidResultBatch}
     */
    static @NonNull Collector<VoidResult, ?, VoidResultBatch> batch() {
        return VoidResultBatch.collector();
    }

    /**
     * Access the singular ok value or throw an exception if this VoidResult is not an Ok.
     *
     * @return the ok value in this VoidResult
     * @throws IllegalStateException if this VoidResult is not actually an Ok
     * @deprecated Use pattern matching ({@code instanceof VoidResult.Err}), {@link ResultFold},
     *     or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default @NonNull Unit expectOk() {
        throw new IllegalStateException("Expected VoidResult to be an Ok instance, but it was not");
    }

    @Override default VoidResult res() { return this; }

    @Override default Result<Unit> boxed() { return Result.ok(Unit.NIL); }

    /**
     * Perform the appropriate mapping operation on this Result.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the supplier to apply if this is an Ok
     * @return a Result with the appropriate function applied
     * @param <NEWOK> the type of the ok after applying the function
     */
    <NEWOK> @NonNull Result<NEWOK> map(@NonNull Function<AnyError, AnyError> fnErr, @NonNull Supplier<NEWOK> fnOk);

    @Override default @NonNull VoidResult mapErr(@NonNull Function<AnyError, AnyError> fn) {
        return this;
    }
    @Override default @NonNull VoidResult withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) { return this; }

    /**
     * Apply the mapping function to the ok value if this is an Ok, otherwise return this
     * @param fn the function to apply to an ok value
     * @return a new result with the ok mapped or this unmodified if this is an err
     * @param <Z> the new ok type
     */
    <Z> @NonNull Result<Z> map(@NonNull Supplier<Z> fn);
    /**
     * Supply an unboxed {@code int} if this is an {@link Ok}, or propagate the error as an {@link IntResult.Err}.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @return an {@link IntResult} containing the supplied value or the existing error
     */
    @NonNull IntResult mapToInt(@NonNull IntSupplier fn);
    /**
     * Supply an unboxed {@code long} if this is an {@link Ok}, or propagate the error as a {@link LongResult.Err}.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @return a {@link LongResult} containing the supplied value or the existing error
     */
    @NonNull LongResult mapToLong(@NonNull LongSupplier fn);
    /**
     * Supply an unboxed {@code double} if this is an {@link Ok}, or propagate the error as a {@link DoubleResult.Err}.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @return a {@link DoubleResult} containing the supplied value or the existing error
     */
    @NonNull DoubleResult mapToDouble(@NonNull DoubleSupplier fn);

    /**
     * Apply the supplied predicate to the wrapped ok value or return true if this is an err.
     * Semantically, {@code return (this instanceof Err || fn.getAsBoolean)}
     * If you want {@code &&} semantics, use {@link #isOkAnd(BooleanSupplier)}
     * @param fn the predicate to apply to the ok value
     * @return true if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean filter(@NonNull BooleanSupplier fn) {
        return true;
    }

    /**
     * Apply the supplied predicate to the wrapped ok value or return false if this is an error.
     * Semantically, {@code return (this instanceof Ok && fn.getAsBoolean())}
     * If you want {@code ||} semantics, use {@link #filter(BooleanSupplier)}
     * @param fn the predicate to apply to the ok value
     * @return false if this is not an ok or the result of applying the predicate to the ok value
     */
    default boolean isOkAnd(@NonNull BooleanSupplier fn) { return false; }

    @Override default @NonNull VoidResult peek(@NonNull Consumer<VoidResult> fn) {
        fn.accept(this);
        return this;
    }

    @Override default @NonNull VoidResult ifErr(@NonNull Consumer<AnyError> fn) {
        return this;
    }

    /**
     * Execute the supplied runnable, or if this is an error, perform no operation.
     * <strong>
     *     This function is used to achieve side effects.
     *     You are strongly encouraged to document the side effect if it involves mutating external state.
     * </strong>
     * @param fn the runnable to execute
     * @return this, unmodified
     */
    default @NonNull VoidResult ifOk(@NonNull Runnable fn) {
        return this;
    }

    /**
     * If this result is an err, apply the supplied predicate to determine if recovery is possible,
     * and if that returns true, return an ok VoidResult.
     * @param testFn the predicate to apply to the err value
     * @return a new result with the err value mapped to an ok if this is an err and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default @NonNull VoidResult recoverIf(@NonNull Predicate<AnyError> testFn) { return this; }

    /**
     * If this result is an ok, apply the supplied predicate, and if that returns true, apply the
     * supplied mapping function to the ok value and return an err result with the result.
     * @param testFn the predicate to apply to the ok value
     * @param mapFn the mapping function to apply to the ok value
     * @return a new result with the ok value mapped to an err if this is an ok and the supplied predicate matches,
     * otherwise return this unmodified
     */
    default @NonNull VoidResult failIf(@NonNull BooleanSupplier testFn, @NonNull Supplier<AnyError> mapFn) { return this; }

    /**
     * Apply the supplied recovery function, which itself returns a {@link VoidResult}, to this result's err value
     * if it is an {@link Err}.
     * Comparable to {@link #flatMap(Supplier)}, except it operates on the {@link Err} value.
     *
     * @param fn a function returning a {@link VoidResult}
     * @return {@code this} if this result is already an {@link Ok}, otherwise the result of applying {@code fn} to the err value
     */
    @NonNull
    VoidResult flatRecover(@NonNull Function<AnyError, VoidResult> fn);

    /**
     * Invoke {@code fn} if this is an {@link Ok}, returning its {@link VoidResult}, or propagate the error.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @return the resulting {@link VoidResult}
     */
    @NonNull VoidResult flatMap(@NonNull Supplier<VoidResult> fn);
    /**
     * Invoke {@code fn} if this is an {@link Ok}, returning its {@link Result}, or propagate the error.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @param <NEWOK> the output ok type
     * @return the resulting {@link Result}
     */
    <NEWOK> @NonNull Result<NEWOK> flatMapToObj(@NonNull Supplier<Result<NEWOK>> fn);

    /**
     * Invoke {@code fn} if this is an {@link Ok}, returning its {@link IntResult}, or propagate the error.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @return the resulting {@link IntResult}
     */
    @NonNull IntResult flatMapToInt(@NonNull Supplier<IntResult> fn);
    /**
     * Invoke {@code fn} if this is an {@link Ok}, returning its {@link LongResult}, or propagate the error.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @return the resulting {@link LongResult}
     */
    @NonNull LongResult flatMapToLong(@NonNull Supplier<LongResult> fn);
    /**
     * Invoke {@code fn} if this is an {@link Ok}, returning its {@link DoubleResult}, or propagate the error.
     *
     * @param fn the supplier invoked if this is an {@link Ok}
     * @return the resulting {@link DoubleResult}
     */
    @NonNull DoubleResult flatMapToDouble(@NonNull Supplier<DoubleResult> fn);

    /**
     * Apply the appropriate mapping function and return the resulting value.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     * @return a value of some common type, produced by applying the appropriate mapping function
     * @param <Z> the result type
     */
    <Z> @Nullable Z reduce(@NonNull Function<AnyError, Z> fnErr, @NonNull Supplier<Z> fnOk);

    /**
     * Call the appropriate side effect producing function and do not return anything.
     * @param fnErr the function to apply if this is an Err
     * @param fnOk the function to apply if this is an Ok
     */
    void consume(Consumer<AnyError> fnErr, Runnable fnOk);

    /**
     * A {@link VoidResult} variant wrapping an {@link AnyError}, obtained via {@link VoidResult#err(AnyError)} and its overloads.
     *
     * @param value the wrapped {@link AnyError}
     */
    record Err(@NonNull AnyError value) implements VoidResult, AnyErrVariant {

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
        public @NonNull AnyError join(final @NonNull AnyError that) { return value.join(that); }

        @Override public <Z> @NonNull Result.Err<Z> into() { return Result.err(value); }
        @Override public @NonNull IntResult.Err intoInt() { return IntResult.err(value); }
        @Override public @NonNull LongResult.Err intoLong() { return LongResult.err(value); }
        @Override public @NonNull DoubleResult.Err intoDouble() { return DoubleResult.err(value); }
        @Override public @NonNull VoidResult.Err intoVoid() { return this; }

        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { fn.accept(value); return false; }
        @Deprecated(forRemoval = true)
        @Override public @NonNull AnyError expectErr() { return value; }

        @Override public @NonNull Optional<AnyError> optErr() { return Optional.of(value); }

        @Override public <Q> @NonNull Result<Q> map(@NonNull final Function<AnyError, AnyError> fnErr, @NonNull final Supplier<Q> fnOk) {
            return Result.err(fnErr.apply(value));
        }

        @Override public <Z> @NonNull Result<Z> map(@NonNull final Supplier<Z> fn) { return into(); }
        @Override public @NonNull IntResult mapToInt(@NonNull final IntSupplier fn) { return IntResult.err(value); }
        @Override public @NonNull LongResult mapToLong(@NonNull final LongSupplier fn) { return LongResult.err(value); }
        @Override public @NonNull DoubleResult mapToDouble(@NonNull final DoubleSupplier fn) { return DoubleResult.err(value); }
        @Override public Result<Unit> boxed() { return Result.err(value); }

        @Override public @NonNull Err mapErr(@NonNull final Function<AnyError, AnyError> fn) { return err(fn.apply(value)); }
        @Override public @NonNull Err withContext(final @NonNull @PrintFormat String msgFormat, final Object... args) {
            return err(value.withContext(msgFormat, args));
        }

        @Override public boolean filterErr(@NonNull final Predicate<AnyError> fn) { return fn.test(value); }

        @Override public boolean isErrAnd(@NonNull final Predicate<AnyError> fn) { return fn.test(value); }

        @Override public @NonNull VoidResult ifErr(@NonNull final Consumer<AnyError> fn) {
            fn.accept(value);
            return this;
        }

        @Override public @NonNull VoidResult recoverIf(@NonNull final Predicate<AnyError> testFn) {
            if (testFn.test(value)) {
                return ok();
            }
            return this;
        }

        @Override public @NonNull VoidResult flatMap(@NonNull final Supplier<VoidResult> fn) { return this; }
        @Override public <NEWOK> @NonNull Result<NEWOK> flatMapToObj(@NonNull Supplier<Result<NEWOK>> fn) { return into(); }
        @Override public @NonNull IntResult flatMapToInt(@NonNull Supplier<IntResult> fn) { return intoInt(); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull Supplier<LongResult> fn) { return intoLong(); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull Supplier<DoubleResult> fn) { return intoDouble(); }

        @Override public  @NonNull VoidResult flatRecover(@NonNull final Function<AnyError, VoidResult> fn) {
            return fn.apply(value);
        }

        @Override public <Z> @Nullable Z reduce(@NonNull final Function<AnyError, Z> fnErr, @NonNull final Supplier<Z> fnOk) {
            return fnErr.apply(value);
        }
        @Override public void consume(@NonNull final Consumer<AnyError> fnErr, @NonNull final Runnable fnOk) {
            fnErr.accept(value);
        }
    }

    /**
     * Singleton {@link VoidResult} variant representing success with no value, obtained via {@link VoidResult#ok()}.
     */
    enum Ok implements VoidResult {
        /** The singleton {@code Ok} instance. */
        INSTANCE ;
        @Override public boolean isOk() { return true; }

        @Deprecated(forRemoval = true)
        @Override public @NotNull Unit expectOk() { return Unit.NIL; }
        @Deprecated(forRemoval = true)
        @Override public @NotNull Unit expectObj() { return Unit.NIL; }

        @Override public <Q> @NonNull Result<Q> map(@NonNull final Function<AnyError, AnyError> fnErr, @NonNull final Supplier<Q> fnOk) {
            return Result.ok(fnOk.get());
        }

        @Override public <Z> @NonNull Result<Z> map(@NonNull final Supplier<Z> fn) { return Result.ok(fn.get()); }
        @Override public @NonNull IntResult mapToInt(@NonNull final IntSupplier fn) { return IntResult.ok(fn.getAsInt()); }
        @Override public @NonNull LongResult mapToLong(@NonNull final LongSupplier fn) { return LongResult.ok(fn.getAsLong()); }
        @Override public @NonNull DoubleResult mapToDouble(@NonNull final DoubleSupplier fn) { return DoubleResult.ok(fn.getAsDouble()); }

        @Override public boolean filter(@NonNull final BooleanSupplier fn) { return fn.getAsBoolean(); }
        @Deprecated(forRemoval = true)
        @Override public boolean isOkOrPeek(final Consumer<AnyError> fn) { return true; }
        @Override public boolean isOkAnd(@NonNull final BooleanSupplier fn) { return fn.getAsBoolean(); }

        @Override public @NonNull VoidResult ifOk(@NonNull final Runnable fn) {
            fn.run();
            return this;
        }

        @Override public @NonNull VoidResult failIf(@NonNull final BooleanSupplier testFn, @NonNull final Supplier<AnyError> mapFn) {
            if (testFn.getAsBoolean()) {
                return err(mapFn.get());
            }
            return this;
        }

        @Override public @NonNull VoidResult flatRecover(@NonNull final Function<AnyError, VoidResult> fn) {
            return this;
        }
        @Override public @NonNull VoidResult flatMap(@NonNull final Supplier<VoidResult> fn) { return fn.get(); }
        @Override public <NEWOK> @NonNull Result<NEWOK> flatMapToObj(@NonNull Supplier<Result<NEWOK>> fn) { return fn.get(); }
        @Override public @NonNull IntResult flatMapToInt(@NonNull Supplier<IntResult> fn) { return fn.get(); }
        @Override public @NonNull LongResult flatMapToLong(@NonNull Supplier<LongResult> fn) { return fn.get(); }
        @Override public @NonNull DoubleResult flatMapToDouble(@NonNull Supplier<DoubleResult> fn) { return fn.get(); }

        @Override public <Z> @Nullable Z reduce(@NonNull final Function<AnyError, Z> fnErr, @NonNull final Supplier<Z> fnOk) {
            return fnOk.get();
        }

        @Override public void consume(@NonNull final Consumer<AnyError> fnErr, @NonNull final Runnable fnOk) {
            fnOk.run();
        }
    }

    /**
     * Companion methods returning functions operating on the {@link Err} side of {@link VoidResult}, for use in stream pipelines.
     * <pre>{@code
     * someStream
     *     .map(Errs.map(e -> fn(e)))
     *     .filter(Errs.filter(e -> !e.message().isEmpty()))
     *     .map(Errs.recoverIf(e -> e.message().contains("ignore")))
     *     .forEach(Errs.ifErr(System.out::println));
     * }</pre>
     */
    final class Errs {
        /**
         * Return a function delegating to {@link VoidResult#mapErr(Function)}.
         *
         * @param fn the error mapping function
         * @return a function applying {@code res.mapErr(fn)}
         */
        public static  @NonNull Function<VoidResult, VoidResult> map(@NonNull final Function<AnyError, AnyError> fn) {
            return res -> res.mapErr(fn);
        }

        /**
         * Return a predicate delegating to {@link VoidResult#filterErr(Predicate)}.
         *
         * @param fn the error predicate
         * @return a predicate testing {@code res.filterErr(fn)}
         */
        public static  @NonNull Predicate<VoidResult> filter(@NonNull final Predicate<AnyError> fn) {
            return res -> res.filterErr(fn);
        }
        /**
         * Return a predicate delegating to {@link VoidResult#isErrAnd(Predicate)}.
         *
         * @param fn the error predicate
         * @return a predicate testing {@code res.isErrAnd(fn)}
         */
        public static  @NonNull Predicate<VoidResult> isErrAnd(@NonNull final Predicate<AnyError> fn) {
            return res -> res.isErrAnd(fn);
        }

        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and drops {@link Ok} elements.
         *
         * @return a {@code mapMulti} extractor for error values
         */
        public static @NonNull BiConsumer<VoidResult, Consumer<AnyError>> extract() {
            return VoidResult::ifErr;
        }
        /**
         * Return a {@link BiConsumer} for {@link java.util.stream.Stream#mapMulti(BiConsumer)} that emits
         * the {@link AnyError} of each {@link Err} and invokes {@code onOk} for each {@link Ok}.
         *
         * @param onOk the runnable invoked for each {@link Ok}
         * @return a {@code mapMulti} extractor for error values
         */
        public static @NonNull BiConsumer<VoidResult, Consumer<AnyError>> extractOr(@NonNull final Runnable onOk) {
            return (res, fnKeep) -> res.consume(fnKeep, onOk);
        }

        /**
         * Return a function delegating to {@link VoidResult#recoverIf(Predicate)}.
         *
         * @param testFn the error predicate
         * @return a function applying {@code res.recoverIf(testFn)}
         */
        public static  @NonNull Function<VoidResult, VoidResult> recoverIf(
                @NonNull final Predicate<AnyError> testFn) {
            return res -> res.recoverIf(testFn);
        }

        /**
         * Return a function delegating to {@link VoidResult#flatRecover(Function)}.
         *
         * @param fn the recovery function
         * @return a function applying {@code res.flatRecover(fn)}
         */
        public static  @NonNull Function<VoidResult, VoidResult> flatRecover(@NonNull final Function<AnyError, VoidResult> fn) {
            return res -> res.flatRecover(fn);
        }

        /**
         * Return a consumer delegating to {@link VoidResult#ifErr(Consumer)}.
         *
         * @param fn the error consumer
         * @return a consumer invoking {@code res.ifErr(fn)}
         */
        public static  @NonNull Consumer<VoidResult> ifErr(@NonNull final Consumer<AnyError> fn) {
            return res -> res.ifErr(fn);
        }

        private Errs() {Expect.staticConstructorNotCalled(Errs.class);}
    }

    /**
     * Companion methods returning functions operating on the {@link Ok} side of {@link VoidResult}, for use in stream pipelines.
     */
    final class Oks {
        /**
         * Return a function delegating to {@link VoidResult#map(Supplier)}.
         *
         * @param fn the supplier invoked for {@link Ok} instances
         * @param <Z> the output ok type
         * @return a function applying {@code res.map(fn)}
         */
        public static <Z> @NonNull Function<VoidResult, Result<Z>> map(@NonNull final Supplier<Z> fn) {
            return res -> res.map(fn);
        }

        /**
         * Return a predicate delegating to {@link VoidResult#filter(BooleanSupplier)}.
         *
         * @param fn the boolean supplier tested for {@link Ok} instances
         * @return a predicate testing {@code res.filter(fn)}
         */
        public static  @NonNull Predicate<VoidResult> filter(@NonNull final BooleanSupplier fn) {
            return res -> res.filter(fn);
        }
        /**
         * Return a predicate delegating to {@link VoidResult#isOkOrPeek(Consumer)}.
         *
         * @param fn the error consumer invoked for {@link Err} instances
         * @return a predicate testing {@code res.isOkOrPeek(fn)}
         * @deprecated Use {@link Errs#extract()} or {@link VoidResult#batch()} instead.
         */
        @Deprecated(forRemoval = true)
        public static @NonNull Predicate<VoidResult> isOkOrPeek(@NonNull final Consumer<AnyError> fn) {
            return res -> res.isOkOrPeek(fn);
        }
        /**
         * Return a predicate delegating to {@link VoidResult#isOkAnd(BooleanSupplier)}.
         *
         * @param fn the boolean supplier tested for {@link Ok} instances
         * @return a predicate testing {@code res.isOkAnd(fn)}
         */
        public static  @NonNull Predicate<VoidResult> isOkAnd(@NonNull final BooleanSupplier fn) {
            return res -> res.isOkAnd(fn);
        }

        /**
         * Return a function delegating to {@link VoidResult#failIf(BooleanSupplier, Supplier)}.
         *
         * @param testFn the failure condition tested on {@link Ok}
         * @param mapFn the error supplier invoked when {@code testFn} returns {@code true}
         * @return a function applying {@code res.failIf(testFn, mapFn)}
         */
        public static  @NonNull Function<VoidResult, VoidResult> failIf(
                @NonNull final BooleanSupplier testFn, @NonNull final Supplier<AnyError> mapFn) {
            return res -> res.failIf(testFn, mapFn);
        }

        /**
         * Return a function delegating to {@link VoidResult#flatMap(Supplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @return a function applying {@code res.flatMap(fn)}
         */
        public static @NonNull Function<VoidResult, VoidResult> flatMap(@NonNull final Supplier<VoidResult> fn) {
            return res -> res.flatMap(fn);
        }
        /**
         * Return a function delegating to {@link VoidResult#flatMapToObj(Supplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @param <Z> the output ok type
         * @return a function applying {@code res.flatMapToObj(fn)}
         */
        public static <Z> @NonNull Function<VoidResult, Result<Z>> flatMapToObj(@NonNull final Supplier<Result<Z>> fn) {
            return res -> res.flatMapToObj(fn);
        }
        /**
         * Return a function delegating to {@link VoidResult#flatMapToInt(Supplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @return a function applying {@code res.flatMapToInt(fn)}
         */
        public static @NonNull Function<VoidResult, IntResult> flatMapToInt(@NonNull final Supplier<IntResult> fn) {
            return res -> res.flatMapToInt(fn);
        }
        /**
         * Return a function delegating to {@link VoidResult#flatMapToLong(Supplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @return a function applying {@code res.flatMapToLong(fn)}
         */
        public static @NonNull Function<VoidResult, LongResult> flatMapToLong(@NonNull final Supplier<LongResult> fn) {
            return res -> res.flatMapToLong(fn);
        }
        /**
         * Return a function delegating to {@link VoidResult#flatMapToDouble(Supplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @return a function applying {@code res.flatMapToDouble(fn)}
         */
        public static @NonNull Function<VoidResult, DoubleResult> flatMapToDouble(@NonNull final Supplier<DoubleResult> fn) {
            return res -> res.flatMapToDouble(fn);
        }

        /**
         * Return a consumer delegating to {@link VoidResult#ifOk(Runnable)}.
         *
         * @param fn the runnable invoked on {@link Ok}
         * @return a consumer invoking {@code res.ifOk(fn)}
         */
        public static @NonNull Consumer<VoidResult> ifOk(@NonNull final Runnable fn) {
            return res -> res.ifOk(fn);
        }
        /**
         * Return a function delegating to {@link VoidResult#mapToInt(IntSupplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @return a function applying {@code res.mapToInt(fn)}
         */
        public static @NonNull Function<VoidResult, IntResult> mapToInt(@NonNull IntSupplier fn) {
            return res -> res.mapToInt(fn);
        }
        /**
         * Return a function delegating to {@link VoidResult#mapToLong(LongSupplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @return a function applying {@code res.mapToLong(fn)}
         */
        public static @NonNull Function<VoidResult, LongResult> mapToLong(@NonNull LongSupplier fn) {
            return res -> res.mapToLong(fn);
        }
        /**
         * Return a function delegating to {@link VoidResult#mapToDouble(DoubleSupplier)}.
         *
         * @param fn the supplier invoked on {@link Ok}
         * @return a function applying {@code res.mapToDouble(fn)}
         */
        public static @NonNull Function<VoidResult, DoubleResult> mapToDouble(@NonNull DoubleSupplier fn) {
            return res -> res.mapToDouble(fn);
        }

        private Oks() {Expect.staticConstructorNotCalled(Oks.class);}
    }
}
