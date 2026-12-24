package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.javafn.utils.Expect;

/**
 * Framework-agnostic test assertions for {@link Result} and its specialized variants.
 * Throws {@link AssertionError} on failure so it integrates cleanly with JUnit 4, JUnit 5,
 * TestNG, and other JVM test frameworks without introducing any test-framework dependency.
 */
public final class ResultAssertions {
	private ResultAssertions() {}

	/**
	 * Assert that the given {@link Result} is {@link Result.Ok} and return its wrapped value.
	 *
	 * @param res the result to assert
	 * @param <OK> the success value type
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link Result.Err}
	 */
	public static <OK> @NonNull OK assertOk(@NonNull final Result<OK> res) {
		return assertOk(res, null);
	}

	/**
	 * Assert that the given {@link Result} is {@link Result.Ok} and return its wrapped value.
	 *
	 * @param res the result to assert
	 * @param message optional context message prefixed to the failure message
	 * @param <OK> the success value type
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link Result.Err}
	 */
	public static <OK> @NonNull OK assertOk(@NonNull final Result<OK> res, @Nullable final String message) {
		if (res instanceof Result.Ok<OK> ok) {
			return ok.value();
		} else if (res instanceof Result.Err<OK> err) {
			throw failExpectedOk(err.value(), message);
		} else throw Expect.exhaustiveMatchOnSealedType(Result.class);
	}

	/**
	 * Assert that the given {@link IntResult} is {@link IntResult.Ok} and return its wrapped {@code int}.
	 *
	 * @param res the result to assert
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link IntResult.Err}
	 */
	public static int assertOk(@NonNull final IntResult res) {
		return assertOk(res, null);
	}

	/**
	 * Assert that the given {@link IntResult} is {@link IntResult.Ok} and return its wrapped {@code int}.
	 *
	 * @param res the result to assert
	 * @param message optional context message prefixed to the failure message
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link IntResult.Err}
	 */
	public static int assertOk(@NonNull final IntResult res, @Nullable final String message) {
		if (res instanceof IntResult.Ok ok) {
			return ok.value();
		} else if (res instanceof IntResult.Err err) {
			throw failExpectedOk(err.value(), message);
		} else throw Expect.exhaustiveMatchOnSealedType(IntResult.class);
	}

	/**
	 * Assert that the given {@link LongResult} is {@link LongResult.Ok} and return its wrapped {@code long}.
	 *
	 * @param res the result to assert
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link LongResult.Err}
	 */
	public static long assertOk(@NonNull final LongResult res) {
		return assertOk(res, null);
	}

	/**
	 * Assert that the given {@link LongResult} is {@link LongResult.Ok} and return its wrapped {@code long}.
	 *
	 * @param res the result to assert
	 * @param message optional context message prefixed to the failure message
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link LongResult.Err}
	 */
	public static long assertOk(@NonNull final LongResult res, @Nullable final String message) {
		if (res instanceof LongResult.Ok ok) {
			return ok.value();
		} else if (res instanceof LongResult.Err err) {
			throw failExpectedOk(err.value(), message);
		} else throw Expect.exhaustiveMatchOnSealedType(LongResult.class);
	}

	/**
	 * Assert that the given {@link DoubleResult} is {@link DoubleResult.Ok} and return its wrapped {@code double}.
	 *
	 * @param res the result to assert
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link DoubleResult.Err}
	 */
	public static double assertOk(@NonNull final DoubleResult res) {
		return assertOk(res, null);
	}

	/**
	 * Assert that the given {@link DoubleResult} is {@link DoubleResult.Ok} and return its wrapped {@code double}.
	 *
	 * @param res the result to assert
	 * @param message optional context message prefixed to the failure message
	 * @return the wrapped {@code Ok} value
	 * @throws AssertionError if {@code res} is {@link DoubleResult.Err}
	 */
	public static double assertOk(@NonNull final DoubleResult res, @Nullable final String message) {
		if (res instanceof DoubleResult.Ok ok) {
			return ok.value();
		} else if (res instanceof DoubleResult.Err err) {
			throw failExpectedOk(err.value(), message);
		} else throw Expect.exhaustiveMatchOnSealedType(DoubleResult.class);
	}

	/**
	 * Assert that the given {@link VoidResult} is {@link VoidResult.Ok}.
	 *
	 * @param res the result to assert
	 * @throws AssertionError if {@code res} is {@link VoidResult.Err}
	 */
	public static void assertOk(@NonNull final VoidResult res) {
		assertOk(res, null);
	}

	/**
	 * Assert that the given {@link VoidResult} is {@link VoidResult.Ok}.
	 *
	 * @param res the result to assert
	 * @param message optional context message prefixed to the failure message
	 * @throws AssertionError if {@code res} is {@link VoidResult.Err}
	 */
	public static void assertOk(@NonNull final VoidResult res, @Nullable final String message) {
		if (res instanceof VoidResult.Ok) {
			return;
		} else if (res instanceof VoidResult.Err err) {
			throw failExpectedOk(err.value(), message);
		} else throw Expect.exhaustiveMatchOnSealedType(VoidResult.class);
	}

	/**
	 * Assert that the given {@link AnyResult} is an error variant and return its {@link AnyError}.
	 *
	 * @param res the result to assert
	 * @return the wrapped {@link AnyError}
	 * @throws AssertionError if {@code res} is an {@code Ok} variant
	 */
	public static @NonNull AnyError assertErr(@NonNull final AnyResult<?, ?> res) {
		return assertErr(res, null);
	}

	/**
	 * Assert that the given {@link AnyResult} is an error variant and return its {@link AnyError}.
	 *
	 * @param res the result to assert
	 * @param message optional context message prefixed to the failure message
	 * @return the wrapped {@link AnyError}
	 * @throws AssertionError if {@code res} is an {@code Ok} variant
	 */
	public static @NonNull AnyError assertErr(@NonNull final AnyResult<?, ?> res, @Nullable final String message) {
		if (res instanceof AnyErrVariant err) {
			return err.value();
		} else {
			final String prefix = (message == null || message.isEmpty()) ? "" : message + " — ";
			throw new AssertionError(prefix + "Expected Err, but got Ok: " + res);
		}
	}

	private static AssertionError failExpectedOk(@NonNull final AnyError err, @Nullable final String message) {
		final String prefix = (message == null || message.isEmpty()) ? "" : message + " — ";
		final Throwable cause = extractCause(err);
		final String detail = prefix + "Expected Ok, but got Err: " + err.message();
		return cause != null ? new AssertionError(detail, cause) : new AssertionError(detail);
	}

	private static @Nullable Throwable extractCause(@NonNull final AnyError err) {
		if (err instanceof AnyError.ExceptionError<?> x) {
			return x.error();
		} else if (err instanceof AnyError.ErrorList x) {
			return x.errors().stream()
					.<Throwable>mapMulti((subErr, fnKeep) -> {
						final Throwable t = extractCause(subErr);
						if (t != null) fnKeep.accept(t);
					})
					.findFirst()
					.orElse(null);
		} else if (err instanceof AnyError.ErrorWithContext ctx) {
			return extractCause(ctx.err());
		}
		return null;
	}
}
