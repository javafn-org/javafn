package org.javafn.either;

import org.javafn.result.Result;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * An algebraic sum type that represents one of two possible values, neither of which is "better" than the other.
 *
 * <pre>{@code
 * final Either<Km, In> dist = ...;
 * final Meters dm = dist.reduce(
 *      km -> new Meters(km / 1000),
 *      inches -> new Meters(inches * 0.0254));
 * }</pre>
 * This class is very nearly identical to the {@link org.javafn.result.Result} class with a few minor exceptions.
 * In order to reduce documentation drift, this class is not heavily documented. Refer to the {@link Result}
 * documentation, treating {@link Left} values as {@code Err}s and {@link Right} values as {@code Ok}s.
 *
 * @param <L> the left value type
 * @param <R> the right value type
 */
public sealed interface Either<L, R> permits Either.Left, Either.Right {

	/**
	 * Create a new {@code Either} wrapping a {@link Right} value.
	 *
	 * @param right the right value
	 * @param <L> the left value type
	 * @param <R> the right value type
	 * @return a {@link Right} wrapping {@code right}
	 */
	static <L, R> Either<L, R> right(final R right) {
		return new Right<>(right);
	}

	/**
	 * Create a new {@code Either} wrapping a {@link Left} value.
	 *
	 * @param left the left value
	 * @param <L> the left value type
	 * @param <R> the right value type
	 * @return a {@link Left} wrapping {@code left}
	 */
	static <L, R> Either<L, R> left(final L left) {
		return new Left<>(left);
	}

	/**
	 * Try to produce a {@link Left} from {@code maybeLeft}; if it fails, fall back to producing a
	 * {@link Right} from {@code maybeRight}.
	 *
	 * @param maybeLeft supplier attempted first for a {@link Left} value
	 * @param maybeRight fallback supplier attempted if {@code maybeLeft} returns an error
	 * @param <L> the left value type
	 * @param <R> the right value type
	 * @return {@link Result.Ok} containing the produced {@code Either}, or {@link Result.Err} if both fail
	 */
	static <L, R> Result<Either<L, R>> of(final Supplier<Result<L>> maybeLeft, final Supplier<Result<R>> maybeRight) {
		return maybeLeft.get()
				.map(Either::<L, R>left)
				.flatRecover(err -> maybeRight.get().map(Right::new));
	}
	/**
	 * After performing an instanceof check, turn this Either into a concrete Left type.
	 * <pre>{@code
	 * final Either<LType, RType> either = ...;
	 * if (either instanceof Left<?, ?> l) {
	 *     final Left<LType, RType> left = either.as(l);
	 *     final LType value = left.value();
	 * }
	 * }</pre>
	 * When the type arguments are known at the call site, you can also pattern-match directly
	 * with {@code if (either instanceof Left<LType, RType> left)} and call {@code left.value()}
	 * without needing {@code as(...)}.
	 * You should never cast an {@code Either} directly to pass to this method; always pass the
	 * pattern variable bound by {@code instanceof}.
	 * @param thiz the same object this method is being called on after performing a pattern match
	 * @return this with the type parameters restored
	 * @throws IllegalArgumentException if the parameter is anything except the method receiver
	 * @see Left#value()
	 * @see Left#into()
	 */
	default Left<L, R> as(Left<?, ?> thiz) {
		throw new IllegalArgumentException("as(Left) called on non-Left instance; use instanceof Left and its pattern variable");
	}

	/**
	 * After performing an instanceof check, turn this Either into a concrete Right type.
	 * <pre>{@code
	 * final Either<LType, RType> either = ...;
	 * if (either instanceof Right<?, ?> r) {
	 *     final Right<LType, RType> right = either.as(r);
	 *     final RType value = right.value();
	 * }
	 * }</pre>
	 * When the type arguments are known at the call site, you can also pattern-match directly
	 * with {@code if (either instanceof Right<LType, RType> right)} and call {@code right.value()}
	 * without needing {@code as(...)}.
	 * You should never cast an {@code Either} directly to pass to this method; always pass the
	 * pattern variable bound by {@code instanceof}.
	 * @param thiz the same object this method is being called on after performing a pattern match
	 * @return this with the type parameters restored
	 * @throws IllegalArgumentException if the parameter is anything except the method receiver
	 * @see Right#value()
	 * @see Right#into()
	 */
	default Right<L, R> as(Right<?, ?> thiz) {
		throw new IllegalArgumentException("as(Right) called on non-Right instance; use instanceof Right and its pattern variable");
	}

	/**
	 * Return true if this is a left variant, false otherwise.  This function is useful in a stream pipeline.
	 * More general usage would involve an instanceof check with pattern matching followed by {@link #as(Left)}.
	 * @return true iff this is a left variant
	 */
	default boolean isLeft() { return false; }

	/**
	 * Return true if this is a right variant, false otherwise.  This function is useful in a stream pipeline.
	 * More general usage would involve an instanceof check with pattern matching followed by {@link #as(Right)}.
	 * @return true iff this is a right variant
	 */
	default boolean isRight() { return false; }

	/**
	 * Unsafe operation that accesses the left value or throws an exception if this is a {@link Right}.
	 *
	 * @deprecated Unsafe runtime unwrap; scheduled for removal. Use {@link #reduce(Function, Function)},
	 * {@link #use(Consumer, Consumer)}, {@link #optLeft()}, or exhaustive pattern matching on
	 * {@link Left}/{@link Right} instead. In unit tests, use {@code org.javafn.either.EitherAssertions#assertLeft}.
	 * @return the left value in this Either
	 * @throws IllegalStateException if this Either is not actually a Left
	 */
	@Deprecated(forRemoval = true)
	default L expectLeft() {
		throw new IllegalStateException("Expected Either to be a Left instance, but it was not");
	}

	/**
	 * Unsafe operation that accesses the right value or throws an exception if this is a {@link Left}.
	 *
	 * @deprecated Unsafe runtime unwrap; scheduled for removal. Use {@link #reduce(Function, Function)},
	 * {@link #use(Consumer, Consumer)}, {@link #optRight()}, or exhaustive pattern matching on
	 * {@link Left}/{@link Right} instead. In unit tests, use {@code org.javafn.either.EitherAssertions#assertRight}.
	 * @return the right value in this Either
	 * @throws IllegalStateException if this Either is not actually a Right
	 */
	@Deprecated(forRemoval = true)
	default R expectRight() {
		throw new IllegalStateException("Expected Either to be a Right instance, but it was not");
	}

	/**
	 * Get the non-null left value of this {@code Either} wrapped in an {@link Optional}, or an empty
	 * {@link Optional} if this {@code Either} is not a {@link Left} or the wrapped left value is {@code null}.
	 *
	 * @return an {@link Optional} containing the left value if present
	 */
	default Optional<L> optLeft() {
		return Optional.empty();
	}

	/**
	 * Get the non-null right value of this {@code Either} wrapped in an {@link Optional}, or an empty
	 * {@link Optional} if this {@code Either} is not a {@link Right} or the wrapped right value is {@code null}.
	 *
	 * @return an {@link Optional} containing the right value if present
	 */
	default Optional<R> optRight() {
		return Optional.empty();
	}

	/**
	 * Perform the appropriate mapping operation on this {@code Either}.
	 * @param fnLeft the function to apply if this is a {@link Left}
	 * @param fnRight the function to apply if this is a {@link Right}
	 * @return a new {@code Either} with the appropriate function applied
	 * @param <NEWL> the type of the left after applying the function
	 * @param <NEWR> the type of the right after applying the function
	 */
	<NEWL, NEWR> Either<NEWL, NEWR> map(Function<L, NEWL> fnLeft, Function<R, NEWR> fnRight);

	/**
	 * Apply the mapping function to the left value if this is a {@link Left}, otherwise return this with the new left type.
	 * @param fn the function to apply to a left value
	 * @return a new {@code Either} with the left mapped, or a {@link Right} carrying the same value if this is a right
	 * @param <Z> the new left type
	 */
	<Z> Either<Z, R> mapLeft(Function<L, Z> fn);

	/**
	 * Apply the mapping function to the right value if this is a {@link Right}, otherwise return this with the new right type.
	 * @param fn the function to apply to a right value
	 * @return a new {@code Either} with the right mapped, or a {@link Left} carrying the same value if this is a left
	 * @param <Z> the new right type
	 */
	<Z> Either<L, Z> mapRight(Function<R, Z> fn);

	/**
	 * Apply the supplied predicate to the wrapped left value or return true if this is a right.
	 * Semantically, {@code return (this instanceof Right || fn.test(left))}.
	 * If you want {@code &&} semantics, use {@code reduce(fn::test, r -> false)} or pattern matching
	 * ({@code either instanceof Left<L, R> l && fn.test(l.value())}).
	 * @param fn the predicate to apply to the left value
	 * @return true if this is not a left or the result of applying the predicate to the left value
	 */
	default boolean filterLeft(Predicate<L> fn) {
		return true;
	}

	/**
	 * Apply the supplied predicate to the wrapped right value or return true if this is a left.
	 * Semantically, {@code return (this instanceof Left || fn.test(right))}.
	 * If you want {@code &&} semantics, use {@code reduce(l -> false, fn::test)} or pattern matching
	 * ({@code either instanceof Right<L, R> r && fn.test(r.value())}).
	 * @param fn the predicate to apply to the right value
	 * @return true if this is not a right or the result of applying the predicate to the right value
	 */
	default boolean filterRight(Predicate<R> fn) {
		return true;
	}

	/**
	 * Apply the supplied consumer to the wrapped left value, or if this is a right, perform no operation.
	 * <strong>This function is used to achieve side effects.
	 * You are strongly encouraged to document the side effect if it involves mutating external state.</strong>
	 * In the most innocuous case, you're writing to a log.
	 * In other cases, you could be modifying a collection, for example,
	 * collecting a list of lefts before filtering them from the pipeline.
	 * @param fn the consumer to apply to the wrapped left value, performing side effects
	 * @return this, unmodified
	 */
	default Either<L, R> ifLeft(Consumer<L> fn) {
		return this;
	}

	/**
	 * Apply the supplied consumer to the wrapped right value, or if this is a left, perform no operation.
	 * <strong>This function is used to achieve side effects.
	 * You are strongly encouraged to document the side effect if it involves mutating external state.</strong>
	 * In the most innocuous case, you're writing to a log.
	 * In other cases, you could be modifying a collection, for example,
	 * when comparing entries from a database and entries from some other source of truth,
	 * collecting a delta as a side effect of some primary operation.
	 * You could remove processed entries from a list, and then anything left over after the pipeline runs
	 * are things that are not present in the other source.
	 * @param fn the consumer to apply to the wrapped right value, performing side effects
	 * @return this, unmodified
	 */
	default Either<L, R> ifRight(Consumer<R> fn) {
		return this;
	}

	/**
	 * If this {@code Either} is a {@link Left}, apply the supplied predicate to determine whether to convert it,
	 * and if it returns {@code true}, apply the supplied mapping function to the left value
	 * and return a {@link Right} with the new value.
	 * @param testFn the predicate to apply to the left value
	 * @param mapFn the mapping function to apply to the left value
	 * @return a new {@link Right} with the mapped value if this is a left and {@code testFn} matches,
	 * otherwise return this unmodified
	 */
	default Either<L, R> toRightIf(Predicate<L> testFn, Function<L, R> mapFn) { return this; }

	/**
	 * If this {@code Either} is a {@link Right}, apply the supplied predicate, and if it returns {@code true}, apply the
	 * supplied mapping function to the right value and return a {@link Left} with the new value.
	 * @param testFn the predicate to apply to the right value
	 * @param mapFn the mapping function to apply to the right value
	 * @return a new {@link Left} with the mapped value if this is a right and {@code testFn} matches,
	 * otherwise return this unmodified
	 */
	default Either<L, R> toLeftIf(Predicate<R> testFn, Function<R, L> mapFn) { return this; }

	/**
	 * Apply the appropriate mapping function and return the resulting value.
	 * @param fnLeft the function to apply if this is a Left
	 * @param fnRight the function to apply if this is a Right
	 * @return a value of some common type, produced by applying the appropriate mapping function
	 * @param <Z> the result type
	 */
	<Z> Z reduce(Function<L, Z> fnLeft, Function<R, Z> fnRight);

	/**
	 * Invoke {@code fnLeft} if this is a {@link Left}, or {@code fnRight} if this is a {@link Right}.
	 *
	 * @param fnLeft consumer to run on the left value
	 * @param fnRight consumer to run on the right value
	 */
	void use(Consumer<L> fnLeft, Consumer<R> fnRight);

	/**
	 * Swap the type parameters and convert this into the opposing variant.
	 *
	 * @return a {@link Right} wrapping the left value, or a {@link Left} wrapping the right value
	 */
	Either<R, L> swap();

	/**
	 * The {@code Left} variant of {@link Either}.
	 *
	 * @param value the wrapped left value
	 * @param <L> the left value type
	 * @param <R> the right value type
	 */
	record Left<L, R>(L value) implements Either<L, R> {

		@Override public Left<L, R> as(final Left<?, ?> thiz) {
			if (thiz != this)
				throw new IllegalArgumentException("Left.as: argument must be the pattern variable bound to this Left");
			return this;
		}

		@Override public boolean isLeft() { return true; }

		/**
		 * Coerce the unused right type parameter to {@code Z}.
		 *
		 * @param <Z> the new right value type
		 * @return a {@link Left} carrying the same value with right type {@code Z}
		 */
		public <Z> Either<L, Z> into() { return left(value); }

		@Deprecated(forRemoval = true)
		@Override public L expectLeft() { return value; }

		@Override public Optional<L> optLeft() { return Optional.ofNullable(value); }

		@Override public <P, Q> Either<P, Q> map(Function<L, P> fnLeft, Function<R, Q> fnRight) {
			return left(fnLeft.apply(value));
		}

		@Override public <Z> Either<L, Z> mapRight(final Function<R, Z> fn) { return left(value); }

		@Override public <Z> Either<Z, R> mapLeft(final Function<L, Z> fn) { return left(fn.apply(value)); }

		@Override public boolean filterLeft(final Predicate<L> fn) { return fn.test(value); }

		@Override public Either<L, R> ifLeft(final Consumer<L> fn) {
			fn.accept(value);
			return this;
		}

		@Override public Either<L, R> toRightIf(final Predicate<L> testFn, final Function<L, R> mapFn) {
			if (testFn.test(value)) {
				return right(mapFn.apply(value));
			} else {
				return this;
			}
		}

		@Override public <Z> Z reduce(Function<L, Z> fnLeft, Function<R, Z> fnRight) { return fnLeft.apply(value); }
		@Override public void use(final Consumer<L> fnLeft, final Consumer<R> fnRight) { fnLeft.accept(value); }

		@Override public Either<R, L> swap() { return right(value); }
	}

	/**
	 * The {@code Right} variant of {@link Either}.
	 *
	 * @param value the wrapped right value
	 * @param <L> the left value type
	 * @param <R> the right value type
	 */
	record Right<L, R>(R value) implements Either<L, R> {

		@Override
		public Right<L, R> as(final Right<?, ?> thiz) {
			if (thiz != this)
				throw new IllegalArgumentException("Right.as: argument must be the pattern variable bound to this Right");
			return this;
		}

		@Override public boolean isRight() { return true; }

		/**
		 * Coerce the unused left type parameter to {@code Z}.
		 *
		 * @param <Z> the new left value type
		 * @return a {@link Right} carrying the same value with left type {@code Z}
		 */
		public <Z> Either<Z, R> into() { return right(value); }

		@Deprecated(forRemoval = true)
		@Override public R expectRight() { return value; }

		@Override public Optional<R> optRight() { return Optional.ofNullable(value); }

		@Override public <P, Q> Either<P, Q> map(final Function<L, P> fnLeft, final Function<R, Q> fnRight) {
			return right(fnRight.apply(value));
		}

		@Override public <Z> Either<L, Z> mapRight(final Function<R, Z> fn) { return right(fn.apply(value)); }

		@Override public <Z> Either<Z, R> mapLeft(final Function<L, Z> fn) { return right(value); }

		@Override public boolean filterRight(final Predicate<R> fn) { return fn.test(value); }

		@Override public Either<L, R> ifRight(final Consumer<R> fn) {
			fn.accept(value);
			return this;
		}

		@Override public Either<L, R> toLeftIf(final Predicate<R> testFn, final Function<R, L> mapFn) {
			if (testFn.test(value)) {
				return left(mapFn.apply(value));
			} else {
				return this;
			}
		}

		@Override public <Z> Z reduce(final Function<L, Z> fnLeft, final Function<R, Z> fnRight) {
			return fnRight.apply(value);
		}

		@Override public void use(final Consumer<L> fnLeft, final Consumer<R> fnRight) { fnRight.accept(value); }

		@Override public Either<R, L> swap() { return left(value); }
	}

	/**
	 * Companion helpers for operating on {@link Left} values in stream pipelines.
	 */
	final class Lefts {
		/**
		 * Return a function that maps the left value of an {@link Either} via {@link Either#mapLeft(Function)}.
		 *
		 * @param fn the mapping function to apply to left values
		 * @param <L> the input left type
		 * @param <R> the right type
		 * @param <Z> the output left type
		 * @return a stream-friendly mapping function
		 */
		public static <L, R, Z> Function<Either<L, R>, Either<Z, R>> map(final Function<L, Z> fn) {
			return res -> res.mapLeft(fn);
		}

		/**
		 * Return a predicate that tests the left value of an {@link Either} via {@link Either#filterLeft(Predicate)}.
		 *
		 * @param fn the predicate to apply to left values
		 * @param <L> the left type
		 * @param <R> the right type
		 * @return a stream-friendly predicate
		 */
		public static <L, R> Predicate<Either<L, R>> filter(final Predicate<L> fn) {
			return res -> res.filterLeft(fn);
		}

		/**
		 * Return a function that conditionally converts a {@link Left} to a {@link Right} via
		 * {@link Either#toRightIf(Predicate, Function)}.
		 *
		 * @param testFn predicate tested against left values
		 * @param mapFn mapping function producing a right value when {@code testFn} returns {@code true}
		 * @param <L> the left type
		 * @param <R> the right type
		 * @return a stream-friendly conversion function
		 */
		public static <L, R> Function<Either<L, R>, Either<L, R>> toRightIf(
				final Predicate<L> testFn, final Function<L, R> mapFn) {
			return res -> res.toRightIf(testFn, mapFn);
		}

		/**
		 * Return a function that swaps each {@link Either} via {@link Either#swap()}.
		 *
		 * @param <L> the input left type
		 * @param <R> the input right type
		 * @return a stream-friendly swap function
		 */
		public static <L, R> Function<Either<L, R>, Either<R, L>> swap() {
			return Either::swap;
		}

		/**
		 * Return a consumer that invokes {@code fn} on {@link Left} values via {@link Either#ifLeft(Consumer)}.
		 *
		 * @param fn the side-effecting consumer for left values
		 * @param <L> the left type
		 * @param <R> the right type
		 * @return a stream-friendly consumer
		 */
		public static <L, R> Consumer<Either<L, R>> ifLeft(final Consumer<L> fn) {
			return res -> res.ifLeft(fn);
		}

		private Lefts() {
			throw new IllegalStateException("This is a static class and should never be instantiated");
		}
	}

	/**
	 * Companion helpers for operating on {@link Right} values in stream pipelines.
	 */
	final class Rights {
		/**
		 * Return a function that maps the right value of an {@link Either} via {@link Either#mapRight(Function)}.
		 *
		 * @param fn the mapping function to apply to right values
		 * @param <L> the left type
		 * @param <R> the input right type
		 * @param <Z> the output right type
		 * @return a stream-friendly mapping function
		 */
		public static <L, R, Z> Function<Either<L, R>, Either<L, Z>> map(final Function<R, Z> fn) {
			return res -> res.mapRight(fn);
		}

		/**
		 * Return a predicate that tests the right value of an {@link Either} via {@link Either#filterRight(Predicate)}.
		 *
		 * @param fn the predicate to apply to right values
		 * @param <L> the left type
		 * @param <R> the right type
		 * @return a stream-friendly predicate
		 */
		public static <L, R> Predicate<Either<L, R>> filter(final Predicate<R> fn) {
			return res -> res.filterRight(fn);
		}

		/**
		 * Return a function that conditionally converts a {@link Right} to a {@link Left} via
		 * {@link Either#toLeftIf(Predicate, Function)}.
		 *
		 * @param testFn predicate tested against right values
		 * @param mapFn mapping function producing a left value when {@code testFn} returns {@code true}
		 * @param <L> the left type
		 * @param <R> the right type
		 * @return a stream-friendly conversion function
		 */
		public static <L, R> Function<Either<L, R>, Either<L, R>> toLeftIf(
				final Predicate<R> testFn, final Function<R, L> mapFn) {
			return res -> res.toLeftIf(testFn, mapFn);
		}

		/**
		 * Return a function that swaps each {@link Either} via {@link Either#swap()}.
		 *
		 * @param <L> the input left type
		 * @param <R> the input right type
		 * @return a stream-friendly swap function
		 */
		public static <L, R> Function<Either<L, R>, Either<R, L>> swap() {
			return Either::swap;
		}

		/**
		 * Return a consumer that invokes {@code fn} on {@link Right} values via {@link Either#ifRight(Consumer)}.
		 *
		 * @param fn the side-effecting consumer for right values
		 * @param <L> the left type
		 * @param <R> the right type
		 * @return a stream-friendly consumer
		 */
		public static <L, R> Consumer<Either<L, R>> ifRight(final Consumer<R> fn) {
			return res -> res.ifRight(fn);
		}

		private Rights() {
			throw new IllegalStateException("This is a static class and should never be instantiated");
		}
	}
}
