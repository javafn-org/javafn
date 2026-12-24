package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import org.intellij.lang.annotations.PrintFormat;

import java.util.Optional;
import java.util.function.Function;

/**
 * Any of the result implementations wrapping an error value,
 * obtained by calling e.g., {@link Result#err(AnyError)}.
 * To access {@link Result.Err#value()}, You should obtain an Err by doing an instanceof check
 * <pre>{@code
 * final Result<String> res = ...
 * if (res instanceof Err<?> e) {
 *     final AnyError value = e.value();
 * }
 * }</pre>
 */
public interface AnyErrVariant {

    /**
     * Get the wrapped {@link AnyError} value.
     *
     * @return the wrapped {@link AnyError}
     */
    @NonNull AnyError value();

    /**
     * Pass through to the underlying {@link AnyError#message()} method.
     *
     * @return the error message
     */
    @NonNull String message();

    /**
     * Transform the wrapped {@link AnyError}, preserving the {@code Err} variant type.
     *
     * @param fn function to transform the wrapped error
     * @return a new {@link AnyErrVariant} wrapping the transformed error
     */
    @NonNull AnyErrVariant mapErr(@NonNull Function<AnyError, AnyError> fn);

    /**
     * Wrap the underlying {@link AnyError} with a formatted context message, preserving the {@code Err} variant type.
     *
     * @param msgFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
     * @param args optional format arguments
     * @return a new {@link AnyErrVariant} wrapping the contextualized error
     */
    @NonNull AnyErrVariant withContext(@NonNull @PrintFormat String msgFormat, Object... args);

    /**
     * Pass through to the underlying {@link AnyError#exception()} function.
     */
    @NonNull Optional<Exception> exception();
    /**
     * Pass through to the underlying {@link AnyError#toException()} function.
     */
    @NonNull Exception toException();
    /**
     * Pass through to the underlying {@link AnyError#toRuntimeException()} function.
     */
    @NonNull RuntimeException toRuntimeException();
    /**
     * Pass through to the underlying {@link AnyError#except()} function.
     *
     * @deprecated Use {@link #exception()} to inspect for real exception(s) without fabricating one,
     *             or {@link #toException()} to explicitly convert this error into a throwable.
     */
    @Deprecated(forRemoval = true)
    @NonNull Exception except();

    /**
     * Pass through to the underlying {@link AnyError#exceptUnchecked()} function.
     *
     * @deprecated Use {@link #exception()} to inspect for real exception(s) without fabricating one,
     *             or {@link #toRuntimeException()} to explicitly convert this error into an unchecked exception.
     */
    @Deprecated(forRemoval = true)
    @NonNull RuntimeException exceptUnchecked();

    /**
     * Coerce the OK type to a new type and return this error as a {@link Result.Err}.
     * This function is only defined for Err variants.
     * You should obtain an Err by doing an {@code instanceof} check:
     * <pre>{@code
     * public Result<Foo> demoFunction() {
     *     final Bar bar; {
     *         final Result<Bar> res = someOperation();
     *         if (res instanceof Result.Err<Bar> e) return e.into();
     *         else if (res instanceof Result.Ok<Bar> o) bar = o.value();
     *         else throw Expect.exhaustiveMatchOnSealedType(Result.class);
     *     }
     *     ...
     * }
     * }</pre>
     * For primitive result types, this converts into a {@link Result.Err} with the required type.
     *
     * @param <Z> the target {@link Result} ok type
     * @return a {@link Result.Err} wrapping the same {@link AnyError}
     */
    <Z> @NonNull Result.Err<Z> into();

    /**
     * Coerce this error variant into an {@link IntResult.Err}.
     *
     * @return an {@link IntResult.Err} wrapping the same {@link AnyError}
     */
    @NonNull IntResult.Err intoInt();

    /**
     * Coerce this error variant into a {@link LongResult.Err}.
     *
     * @return a {@link LongResult.Err} wrapping the same {@link AnyError}
     */
    @NonNull LongResult.Err intoLong();

    /**
     * Coerce this error variant into a {@link DoubleResult.Err}.
     *
     * @return a {@link DoubleResult.Err} wrapping the same {@link AnyError}
     */
    @NonNull DoubleResult.Err intoDouble();

    /**
     * Coerce this error variant into a {@link VoidResult.Err}.
     *
     * @return a {@link VoidResult.Err} wrapping the same {@link AnyError}
     */
    @NonNull VoidResult.Err intoVoid();
}
