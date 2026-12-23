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

	public static <L, R> L assertLeft(@NonNull final Either<L, R> either) {
		return assertLeft(either, null);
	}

	public static <L, R> L assertLeft(@NonNull final Either<L, R> either, @Nullable final String message) {
		if (either instanceof Either.Left<L, R> left) {
			return left.value();
		} else if (either instanceof Either.Right<L, R> right) {
			final String prefix = (message == null || message.isEmpty()) ? "" : message + " — ";
			throw new AssertionError(prefix + "Expected Left, but got Right: " + right.value());
		} else throw Expect.exhaustiveMatchOnSealedType(Either.class);
	}

	public static <L, R> R assertRight(@NonNull final Either<L, R> either) {
		return assertRight(either, null);
	}

	public static <L, R> R assertRight(@NonNull final Either<L, R> either, @Nullable final String message) {
		if (either instanceof Either.Right<L, R> right) {
			return right.value();
		} else if (either instanceof Either.Left<L, R> left) {
			final String prefix = (message == null || message.isEmpty()) ? "" : message + " — ";
			throw new AssertionError(prefix + "Expected Right, but got Left: " + left.value());
		} else throw Expect.exhaustiveMatchOnSealedType(Either.class);
	}
}
