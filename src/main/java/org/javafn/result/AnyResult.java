package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import org.intellij.lang.annotations.PrintFormat;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Common superinterface implemented by {@link Result}, {@link IntResult}, {@link LongResult},
 * {@link DoubleResult}, and {@link VoidResult}.
 *
 * @param <OK> the boxed success value type (or {@link VoidResult.Unit} for {@link VoidResult})
 * @param <THIS> the concrete self-type of the result implementation
 */
public interface AnyResult<OK, THIS extends AnyResult<OK, THIS>> {

    /**
     * Return true if this is an ok variant, false otherwise.
     * Useful when you only need a predicate (for example, {@code stream.allMatch(Result::isOk)}).
     * When unwrapping values in a stream pipeline, prefer {@code mapMulti} with the companion extractors:
     * <pre>{@code
     * someStreamOfResults.mapMulti(Result.Oks.extract())...
     * }</pre>
     * For general usage outside a stream, use pattern matching with {@code instanceof}:
     * <pre>{@code
     * final Result<SomeType> res = doWork();
     * if (res instanceof Result.Ok<SomeType> asOk) {
     *     asOk.value().methodOnSomeType();
     * }
     * }</pre>
     * @return true if this is an ok variant
     */
    default boolean isOk() { return false; }

    /**
     * Similar to {@link #isOk()}, return {@code true} if this is an ok variant, {@code false} otherwise,
     * executing the side effect for the error case.
     *
     * @param fn consumer invoked with the {@link AnyError} if this is an error variant
     * @return {@code true} if this is an ok variant, {@code false} otherwise
     * @deprecated Use {@code mapMulti} with the companion {@code Oks.extractOr(Consumer)} extractor instead:
     * <pre>{@code
     * someStreamOfResults
     *     .mapMulti(Result.Oks.extractOr(err -> System.err.println(err.message())))
     *     ...
     * }</pre>
     */
    @Deprecated(forRemoval = true)
    boolean isOkOrPeek(Consumer<AnyError> fn);

    /**
     * Return true if this is an err variant, false otherwise.
     * Useful when you only need a predicate (for example, {@code stream.anyMatch(Result::isErr)}).
     * When extracting errors in a stream pipeline, prefer {@code mapMulti} with the companion extractors:
     * <pre>{@code
     * someStreamOfResults.mapMulti(Result.Errs.extract())...
     * }</pre>
     * For general usage outside a stream, use exhaustive pattern matching with {@code instanceof}:
     * <pre>{@code
     * final SomeType st; {
     *     final Result<SomeType> res = doWork();
     *     if (res instanceof Result.Err<SomeType> asErr) return asErr.into();
     *     else if (res instanceof Result.Ok<SomeType> asOk) st = asOk.value();
     *     else throw Expect.exhaustiveMatchOnSealedType(Result.class);
     * }
     * st.methodOnSomeType();
     * }</pre>
     * @return true if this is an err variant
     */
    default boolean isErr() { return false; }

    /**
     * Get the non-null error value of this result wrapped in an {@link Optional}, or an empty {@link Optional}
     * if this result is not an error variant.
     *
     * @return an {@link Optional} containing the {@link AnyError}, or {@link Optional#empty()} if this is ok
     */
    default @NonNull Optional<AnyError> optErr() { return Optional.empty(); }

    /**
     * Access the error value or throw an exception if this result is not an Err.
     *
     * @return the error value in this Result
     * @throws IllegalStateException if this Result is not actually an Err
     * @deprecated Use exhaustive pattern matching ({@code instanceof Err} / {@code instanceof Ok}
     *     with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}),
     *     {@code Errs.extract()} in stream pipelines, or {@code ResultAssertions.assertErr(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default @NonNull AnyError expectErr() {
        throw new IllegalStateException("Expected result to be an Err instance, but it was not");
    }

    /**
     * Apply the supplied predicate to the wrapped error value or return true if this is an ok.
     * Semantically, {@code return (this instanceof Ok || fn.test(err))}
     * If you want {@code &&} semantics, use {@link #isErrAnd(Predicate)}
     * @param fn the predicate to apply to the error value
     * @return true if this is not an error or the result of applying the predicate to the error value
     */
    default boolean filterErr(@NonNull Predicate<AnyError> fn) { return true; }

    /**
     * Apply the supplied predicate to the wrapped error value or return false if this is an ok.
     * Semantically, {@code return (this instanceof Err && fn.test(err))}
     * If you want {@code ||} semantics, use {@link #filterErr(Predicate)}
     * @param fn the predicate to apply to the error value
     * @return false if this is not an error or the result of applying the predicate to the error value
     */
    default boolean isErrAnd(@NonNull Predicate<AnyError> fn) { return false; }

    /**
     * Drop any variant type information and treat this as the sum type,
     * e.g, Result vice Ok or Err.
     * <pre>{@code
     *  Optional.of(foo)
     *      .map(f -> Result.ok(foo)) // Ok<Foo>
     *      // Does not compile because Err<Foo> is not an Ok
     *      .orElseGet(() -> err("Not a foo"));
     * }</pre>
     * <pre>{@code
     *  Optional.of(foo)
     *      .map(f -> Result.ok(foo).res())      // Result<Foo>
     *      .orElseGet(() -> err("Not a foo"));  // Result<Foo>
     * }</pre>
     * or with type hints:
     * <pre>{@code
     *  Optional.of(foo)
     *      .<Result<Foo>>map(f -> Result.ok(foo))// Result<Foo>
     *      .orElseGet(() -> err("Not a foo"));   // Result<Foo>
     * }</pre>
     * @return this as a Result rather than an Ok or Err
     */
    THIS res();

    /**
     * Convert this {@code AnyResult} into a {@link Result}. If this is already a {@link Result},
     * it returns this unmodified. Otherwise, if it is a primitive result, it returns a {@link Result}
     * with the primitive boxed. {@link VoidResult} boxes to {@code Result<VoidResult.Unit>} using
     * {@link VoidResult.Unit#NIL}, since {@code null} is not a valid value for {@link Result#ok(Object)}.
     *
     * @return this result as a boxed {@link Result}
     */
    Result<OK> boxed();

    /**
     * Apply the mapping function to the error value if this is an Err, otherwise return this
     * @param fn the function to apply to an error value
     * @return a new result with the error mapped or this unmodified if this is an ok
     */
    @NonNull THIS mapErr(@NonNull Function<AnyError, AnyError> fn);

    /**
     * If this is an err, perform the equivalent of {@code res.mapErr(e -> e.withContext(msgFormat, args))};
     * if this is an ok, return this unmodified.
     *
     * @param msgFormat a {@link String#formatted(Object...)} format string describing the surrounding context
     * @param args format arguments referenced by {@code msgFormat}
     * @return a new error result with added context if this is an err, or this unmodified if this is an ok
     */
    @NonNull THIS withContext(@NonNull @PrintFormat String msgFormat, Object... args);

    /**
     * Pass this result to the supplied consumer for side effects and return this unmodified.
     *
     * @param fn the consumer to invoke with this result
     * @return this, unmodified
     */
    @NonNull THIS peek(@NonNull Consumer<THIS> fn);

    /**
     * Apply the supplied consumer to the wrapped err value, or if this is an ok, perform no operation.
     * <strong>
     *     This function is used to achieve side effects.
     *     You are strongly encouraged to document the side effect if it involves mutating external state.
     * </strong>
     * In the most innocuous case, you're writing to a log.
     * In other cases, you could be modifying a collection, for example,
     * collecting a list of errors before filtering them from the pipeline.
     *
     * @param fn the consumer to apply to the wrapped error value
     * @return this, unmodified
     */
    @NonNull THIS ifErr(@NonNull Consumer<AnyError> fn);

    /**
     * Access the ok value as an object (boxing any primitives) or throw an exception.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this AnyResult is not actually an Ok
     * @deprecated Use exhaustive pattern matching ({@code instanceof Ok} / {@code instanceof Err}
     *     with {@link org.javafn.utils.Expect#exhaustiveMatchOnSealedType(Class)}), {@link ResultFold},
     *     {@code Oks.extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default @NonNull OK expectObj() { throw new IllegalStateException("Called expectObj on AnyResult that was not an Ok variant"); }
    /**
     * Access the ok int value or throw an exception.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this AnyResult is not actually an IntResult.Ok
     * @deprecated Use exhaustive pattern matching on {@link IntResult}, {@link ResultFold},
     *     {@link IntResult.Oks#extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default int expectInt() { throw new IllegalStateException("Called expectInt on AnyResult that was not an Ok int variant"); }
    /**
     * Access the ok long value or throw an exception.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this AnyResult is not actually a LongResult.Ok
     * @deprecated Use exhaustive pattern matching on {@link LongResult}, {@link ResultFold},
     *     {@link LongResult.Oks#extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default long expectLong() { throw new IllegalStateException("Called expectLong on AnyResult that was not an Ok long variant"); }
    /**
     * Access the ok double value or throw an exception.
     *
     * @return the ok value in this Result
     * @throws IllegalStateException if this AnyResult is not actually a DoubleResult.Ok
     * @deprecated Use exhaustive pattern matching on {@link DoubleResult}, {@link ResultFold},
     *     {@link DoubleResult.Oks#extract()} in stream pipelines, or {@code ResultAssertions.assertOk(...)} in tests.
     */
    @Deprecated(forRemoval = true)
    default double expectDouble() { throw new IllegalStateException("Called expectDouble on AnyResult that was not an Ok double variant"); }
}
