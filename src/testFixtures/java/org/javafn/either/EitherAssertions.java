package org.javafn.either;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.javafn.utils.Expect;

/**
 * Framework-agnostic test assertions for {@link Either}. Throws {@link AssertionError}
 * on failure so it integrates cleanly with JUnit 4, JUnit 5, TestNG, and other JVM test
 * frameworks without introducing any test-framework dependency.
 */
public final class EitherAssertions {
	private EitherAssertions() {}

	/**
	 * Assert that the given {@link Either} is {@link Either.Left} and return its wrapped value.
	 *
	 * @param either the {@code Either} to assert
	 * @param <L> the left value type
	 * @param <R> the right value type
	 * @return the wrapped {@code Left} value
	 * @throws AssertionError if {@code either} is {@link Either.Right}
	 */
	public static <L, R> L assertLeft(@NonNull final Either<L, R> either) {
		return assertLeft(either, null);
	}

	/**
	 * Assert that the given {@link Either} is {@link Either.Left} and return its wrapped value.
	 *
	 * @param either the {@code Either} to assert
	 * @param message optional context message prefixed to the failure message
	 * @param <L> the left value type
	 * @param <R> the right value type
	 * @return the wrapped {@code Left} value
	 * @throws AssertionError if {@code either} is {@link Either.Right}
	 */
	public static <L, R> L assertLeft(@NonNull final Either<L, R> either, @Nullable final String message) {
		if (either instanceof Either.Left<L, R> left) {
			return left.value();
		} else if (either instanceof Either.Right<L, R> right) {
			final String prefix = (message == null || message.isEmpty()) ? "" : message + " — ";
			throw new AssertionError(prefix + "Expected Left, but got Right: " + right.value());
		} else throw Expect.exhaustiveMatchOnSealedType(Either.class);
	}

	/**
	 * Assert that the given {@link Either} is {@link Either.Right} and return its wrapped value.
	 *
	 * @param either the {@code Either} to assert
	 * @param <L> the left value type
	 * @param <R> the right value type
	 * @return the wrapped {@code Right} value
	 * @throws AssertionError if {@code either} is {@link Either.Left}
	 */
	public static <L, R> R assertRight(@NonNull final Either<L, R> either) {
		return assertRight(either, null);
	}

	/**
	 * Assert that the given {@link Either} is {@link Either.Right} and return its wrapped value.
	 *
	 * @param either the {@code Either} to assert
	 * @param message optional context message prefixed to the failure message
	 * @param <L> the left value type
	 * @param <R> the right value type
	 * @return the wrapped {@code Right} value
	 * @throws AssertionError if {@code either} is {@link Either.Left}
	 */
	public static <L, R> R assertRight(@NonNull final Either<L, R> either, @Nullable final String message) {
		if (either instanceof Either.Right<L, R> right) {
			return right.value();
		} else if (either instanceof Either.Left<L, R> left) {
			final String prefix = (message == null || message.isEmpty()) ? "" : message + " — ";
			throw new AssertionError(prefix + "Expected Right, but got Left: " + left.value());
		} else throw Expect.exhaustiveMatchOnSealedType(Either.class);
	}
}
