package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.stream.Collector;

import static org.javafn.result.ResultBatch.addSaturating;
import static org.javafn.result.ResultBatch.copyValidatedCounts;
import static org.javafn.result.ResultBatch.countFailures;
import static org.javafn.result.ResultBatch.mapErrorCounts;
import static org.javafn.result.ResultBatch.mergeErrorCounts;
import static org.javafn.result.ResultBatch.toOptionalFailure;
import static org.javafn.result.ResultBatch.totalErrorCount;

/**
 * A product-type collection of multiple {@link VoidResult}s, capturing both deduplicated
 * {@link Failure}s (with occurrence counts) and the count of successes. Typically produced from a
 * {@link java.util.stream.Stream} of {@link VoidResult}s via {@link VoidResult#batch()}.
 *
 * @param errorCounts unmodifiable map of distinct {@link Failure}s to their positive occurrence counts
 * @param okCount the number of {@link VoidResult} ok values
 */
public record VoidResultBatch(@NonNull Map<Failure, Integer> errorCounts, int okCount) {

	/**
	 * Functional interface taking an object argument and a primitive {@code int} argument and returning a result.
	 *
	 * @param <A> the object argument type
	 * @param <R> the return type
	 */
	@FunctionalInterface
	public interface ObjIntFunction<A, R> {
		/**
		 * Apply this function to the given arguments.
		 *
		 * @param a the object argument
		 * @param b the {@code int} argument
		 * @return the function result
		 */
		R apply(A a, int b);
	}

	/**
	 * Construct a {@code VoidResultBatch} defensively copying the supplied failure counts (treating {@code null} as empty).
	 *
	 * @param errorCounts the failure counts, or {@code null} for empty
	 * @param okCount the number of successful {@link VoidResult}s
	 */
	public VoidResultBatch(@Nullable final Map<Failure, Integer> errorCounts, final int okCount) {
		this.errorCounts = copyValidatedCounts(errorCounts);
		this.okCount = okCount;
	}

	/**
	 * Convenience constructor accepting a list of failures, collapsing duplicates into occurrence counts.
	 *
	 * @param errors the failure values, or {@code null} for empty
	 * @param okCount the number of successful {@link VoidResult}s
	 */
	public VoidResultBatch(@Nullable final List<Failure> errors, final int okCount) {
		this(countFailures(errors), okCount);
	}

	/**
	 * Construct an empty {@code VoidResultBatch}, useful for APIs that require a batch when there is nothing to report.
	 *
	 * @return an empty {@code VoidResultBatch}
	 */
	public static @NonNull VoidResultBatch empty() { return new VoidResultBatch(Map.of(), 0); }

	/**
	 * Construct a {@code VoidResultBatch} from the supplied results.
	 *
	 * @param results the results to partition into failures and ok count
	 * @return a {@code VoidResultBatch} containing the failures and ok count from {@code results}
	 */
	public static @NonNull VoidResultBatch of(@NonNull final VoidResult... results) {
		return Arrays.stream(results).collect(collector());
	}

	/**
	 * Return a {@link Collector} over a stream of {@link VoidResult}s producing a {@code VoidResultBatch}.
	 * Duplicate failures are collapsed during accumulation to keep memory bounded.
	 *
	 * @return a {@link Collector} accumulating {@link VoidResult}s into a {@code VoidResultBatch}
	 * @see VoidResult#batch()
	 */
	public static @NonNull Collector<VoidResult, ?, VoidResultBatch> collector() {
		return Collector.of(Acc::new, Acc::add, Acc::merge, Acc::finish);
	}

	/** Return the distinct {@link Failure} values in this batch as an unmodifiable list. */
	public @NonNull List<Failure> errors() {
		return List.copyOf(errorCounts.keySet());
	}

	/** Return the total number of failure occurrences in this batch. */
	public int errorCount() {
		return totalErrorCount(errorCounts);
	}

	/** Return the joined {@link Failure} (preserving occurrence counts), or {@link Optional#empty()} if error-free. */
	public @NonNull Optional<Failure> joinedError() {
		return toOptionalFailure(errorCounts);
	}

	/** Check whether this batch contains any failures. */
	public boolean hasErrors() { return !errorCounts.isEmpty(); }
	/** Check whether this batch recorded any ok results. */
	public boolean hasOks() { return okCount > 0; }
	/** Check whether this batch contains only failures and no ok results. */
	public boolean isOnlyErrors() { return !errorCounts.isEmpty() && okCount == 0; }
	/** Check whether this batch contains only ok results and no failures. */
	public boolean isOnlyOks() { return errorCounts.isEmpty() && okCount > 0; }
	/** Check whether this batch contains both failures and ok results. */
	public boolean hasBoth() { return !errorCounts.isEmpty() && okCount > 0; }

	/** Return the total number of failure occurrences and ok results in this batch. */
	public int size() { return addSaturating(errorCount(), okCount); }

	/**
	 * Apply {@code errFn} to each distinct failure and {@code okFn} to {@link #okCount} to produce a new {@link ResultBatch}.
	 */
	public <O> @NonNull ResultBatch<O> map(@NonNull final Function<Failure, Failure> errFn, @NonNull final IntFunction<List<O>> okFn) {
		return new ResultBatch<>(
				mapErrorCounts(errorCounts, errFn),
				okFn.apply(okCount));
	}

	/**
	 * Apply the supplied mapping function to the distinct failure elements and produce a new {@code VoidResultBatch}.
	 */
	public @NonNull VoidResultBatch mapErrs(@NonNull final Function<Failure, Failure> fn) {
		return new VoidResultBatch(mapErrorCounts(errorCounts, fn), okCount);
	}

	/**
	 * Apply {@code fn} to {@link #okCount} to produce a {@link ResultBatch} preserving the failure counts.
	 */
	public <Z> @NonNull ResultBatch<Z> mapOks(@NonNull final IntFunction<List<Z>> fn) {
		return new ResultBatch<>(errorCounts, fn.apply(okCount));
	}

	/**
	 * Turn this {@code VoidResultBatch} into a {@link VoidResult}. If any failures occurred, return a
	 * {@link VoidResult.Err} containing {@link #joinedError()} (preserving occurrence counts).
	 * Otherwise, return {@link VoidResult#ok()}.
	 */
	public @NonNull VoidResult fold() {
		return joinedError()
				.<VoidResult>map(VoidResult::err)
				.orElseGet(VoidResult::ok);
	}

	/**
	 * Combine the distinct failures and ok count into a single value.
	 */
	public <Z> @NonNull Z reduce(@NonNull final ObjIntFunction<List<Failure>, Z> fn) {
		return fn.apply(errors(), okCount);
	}

	/**
	 * Operate on the distinct failures and ok count without producing a new value.
	 */
	public void consume(@NonNull final ObjIntConsumer<List<Failure>> fn) {
		fn.accept(errors(), okCount);
	}

	/**
	 * Return a new {@code VoidResultBatch} combining the failure counts and summing the ok counts of
	 * {@code this} and {@code that}.
	 */
	public @NonNull VoidResultBatch append(@Nullable final VoidResultBatch that) {
		if (that == null) return this;
		return new VoidResultBatch(
				mergeErrorCounts(errorCounts, that.errorCounts),
				okCount + that.okCount);
	}

	private record Acc(Failure.FailureAccumulator errors, AtomicInteger okCount) {
		Acc() { this(new Failure.FailureAccumulator(), new AtomicInteger(0)); }
		void add(final VoidResult result) { result.consume(errors::add, okCount::incrementAndGet); }
		Acc merge(final Acc other) {
			errors.merge(other.errors);
			okCount.addAndGet(other.okCount.get());
			return this;
		}
		VoidResultBatch finish() { return new VoidResultBatch(errors.toUnmodifiableCounts(), okCount.get()); }
	}
}
