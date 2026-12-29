package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.intellij.lang.annotations.PrintFormat;

import java.util.Optional;
import java.util.function.Function;

/**
 * Any of the result implementations wrapping a {@link Failure} value,
 * obtained by calling e.g., {@link Result#err(Failure)}.
 * To access {@link Result.Err#value()}, obtain an {@code Err} via an {@code instanceof} check:
 * <pre>{@code
 * final Result<String> res = ...
 * if (res instanceof Result.Err<?> e) {
 *     final Failure value = e.value();
 * }
 * }</pre>
 */
public interface AnyErrVariant {

	/**
	 * Get the wrapped {@link Failure} value.
	 *
	 * @return the wrapped {@link Failure}
	 */
	@NonNull Failure value();

	/**
	 * Pass through to the underlying {@link Failure#message()} method.
	 *
	 * @return the failure message
	 */
	@NonNull String message();

	/**
	 * Transform the wrapped {@link Failure}, preserving the {@code Err} variant type.
	 *
	 * @param fn function to transform the wrapped failure
	 * @return a new {@link AnyErrVariant} wrapping the transformed failure
	 */
	@NonNull AnyErrVariant mapErr(@NonNull Function<Failure, Failure> fn);

	/**
	 * Wrap the underlying {@link Failure} with a formatted context message, preserving the {@code Err} variant type.
	 *
	 * @param msgFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
	 * @param args optional format arguments
	 * @return a new {@link AnyErrVariant} wrapping the contextualized failure
	 */
	@NonNull AnyErrVariant withContext(@NonNull @PrintFormat String msgFormat, Object... args);

	/**
	 * Pass through to the underlying {@link Failure#exception()} method.
	 */
	@NonNull Optional<Exception> exception();

	/**
	 * Pass through to the underlying {@link Failure#exceptionOrNull()} method.
	 * Designed for SLF4J logging: {@code logger.error(err.message(), err.exceptionOrNull());}.
	 */
	@Nullable Exception exceptionOrNull();

	/**
	 * Pass through to the underlying {@link Failure#toException()} method.
	 */
	@NonNull Exception toException();

	/**
	 * Pass through to the underlying {@link Failure#toRuntimeException()} method.
	 */
	@NonNull RuntimeException toRuntimeException();

	/**
	 * Coerce the OK type to a new type and return this failure as a {@link Result.Err}.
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
	 * @return a {@link Result.Err} wrapping the same {@link Failure}
	 */
	<Z> @NonNull Result.Err<Z> into();

	/**
	 * Coerce this error variant into an {@link IntResult.Err}.
	 *
	 * @return an {@link IntResult.Err} wrapping the same {@link Failure}
	 */
	@NonNull IntResult.Err intoInt();

	/**
	 * Coerce this error variant into a {@link LongResult.Err}.
	 *
	 * @return a {@link LongResult.Err} wrapping the same {@link Failure}
	 */
	@NonNull LongResult.Err intoLong();

	/**
	 * Coerce this error variant into a {@link DoubleResult.Err}.
	 *
	 * @return a {@link DoubleResult.Err} wrapping the same {@link Failure}
	 */
	@NonNull DoubleResult.Err intoDouble();

	/**
	 * Coerce this error variant into a {@link VoidResult.Err}.
	 *
	 * @return a {@link VoidResult.Err} wrapping the same {@link Failure}
	 */
	@NonNull VoidResult.Err intoVoid();
}
