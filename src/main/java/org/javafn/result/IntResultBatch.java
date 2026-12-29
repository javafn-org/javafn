package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.javafn.utils.Data;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collector;
import java.util.stream.IntStream;

import static org.javafn.result.ResultBatch.addSaturating;
import static org.javafn.result.ResultBatch.copyValidatedCounts;
import static org.javafn.result.ResultBatch.countFailures;
import static org.javafn.result.ResultBatch.mapErrorCounts;
import static org.javafn.result.ResultBatch.mergeErrorCounts;
import static org.javafn.result.ResultBatch.toOptionalFailure;
import static org.javafn.result.ResultBatch.totalErrorCount;

/**
 * A product-type collection of multiple {@link IntResult}s, capturing both deduplicated
 * {@link Failure}s (with occurrence counts) and unboxed {@code int} successes. Typically produced
 * from a {@link java.util.stream.Stream} of {@link IntResult}s via {@link IntResult#batch()}.
 *
 * @param errorCounts unmodifiable map of distinct {@link Failure}s to their positive occurrence counts
 * @param oks the {@link IntResult} ok values
 */
public record IntResultBatch(@NonNull Map<Failure, Integer> errorCounts, @NonNull int[] oks) {

	/**
	 * Construct a {@code IntResultBatch} defensively copying the supplied failure counts and ok array
	 * (treating {@code null} as empty).
	 *
	 * @param errorCounts the failure counts, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public IntResultBatch(@Nullable final Map<Failure, Integer> errorCounts, @Nullable final int[] oks) {
		this.errorCounts = copyValidatedCounts(errorCounts);
		this.oks = oks == null ? new int[0] : Arrays.copyOf(oks, oks.length);
	}

	/**
	 * Convenience constructor accepting a list of failures, collapsing duplicates into occurrence counts.
	 *
	 * @param errors the failure values, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public IntResultBatch(@Nullable final List<Failure> errors, @Nullable final int[] oks) {
		this(countFailures(errors), oks);
	}

	/**
	 * Construct an empty {@code IntResultBatch}, useful for APIs that require a batch when there is nothing to report.
	 *
	 * @return an empty {@code IntResultBatch}
	 */
	public static @NonNull IntResultBatch empty() { return new IntResultBatch(Map.of(), new int[0]); }

	/**
	 * Construct a {@code IntResultBatch} from the supplied results.
	 *
	 * @param results the results to partition into failures and oks
	 * @return a {@code IntResultBatch} containing the failures and oks from {@code results}
	 */
	public static @NonNull IntResultBatch of(@NonNull final IntResult... results) {
		return Arrays.stream(results).collect(collector());
	}

	/**
	 * Return a {@link Collector} over a stream of {@link IntResult}s producing a {@code IntResultBatch}.
	 * Duplicate failures are collapsed during accumulation to keep memory bounded.
	 *
	 * @return a {@link Collector} accumulating {@link IntResult}s into a {@code IntResultBatch}
	 * @see IntResult#batch()
	 */
	public static @NonNull Collector<IntResult, ?, IntResultBatch> collector() {
		return Collector.of(
				IntResultBatch.Acc::new,
				Acc::add,
				IntResultBatch.Acc::merge,
				IntResultBatch.Acc::finish);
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
	/** Check whether this batch contains any ok values. */
	public boolean hasOks() { return oks.length > 0; }
	/** Check whether this batch contains only failures and no ok values. */
	public boolean isOnlyErrors() { return !errorCounts.isEmpty() && oks.length == 0; }
	/** Check whether this batch contains only ok values and no failures. */
	public boolean isOnlyOks() { return errorCounts.isEmpty() && oks.length > 0; }
	/** Check whether this batch contains both failures and ok values. */
	public boolean hasBoth() { return !errorCounts.isEmpty() && oks.length > 0; }

	/** Return the total number of failure occurrences and ok values in this batch. */
	public int size() { return addSaturating(errorCount(), oks.length); }

	/**
	 * Apply the supplied mapping functions to the distinct failures and ok elements and produce a new {@code IntResultBatch}.
	 */
	public @NonNull IntResultBatch map(@NonNull final Function<Failure, Failure> errFn, @NonNull final IntUnaryOperator okFn) {
		return new IntResultBatch(
				mapErrorCounts(errorCounts, errFn),
				Arrays.stream(oks).map(okFn).toArray());
	}

	/**
	 * Apply the supplied mapping function to the distinct failure elements and produce a new {@code IntResultBatch}.
	 */
	public @NonNull IntResultBatch mapErrs(@NonNull final Function<Failure, Failure> fn) {
		return new IntResultBatch(mapErrorCounts(errorCounts, fn), oks);
	}

	/**
	 * Apply the supplied mapping operator to the ok elements and produce a new {@code IntResultBatch}.
	 */
	public @NonNull IntResultBatch mapOks(@NonNull final IntUnaryOperator fn) {
		return new IntResultBatch(errorCounts, Arrays.stream(oks).map(fn).toArray());
	}

	/**
	 * Map each primitive ok element to an object and return a {@link ResultBatch} preserving the failure counts.
	 */
	public <O> @NonNull ResultBatch<O> mapOksToObjs(@NonNull final IntFunction<O> fn) {
		return new ResultBatch<>(errorCounts, Arrays.stream(oks).mapToObj(fn).toList());
	}

	/**
	 * Turn this {@code IntResultBatch} into a {@link Result}. If any failures occurred, return a
	 * {@link Result.Err} containing {@link #joinedError()} (preserving occurrence counts), dropping the oks.
	 * Otherwise, return a {@link Result.Ok} containing the array of oks.
	 */
	public @NonNull Result<int[]> fold() {
		return joinedError()
				.<Result<int[]>>map(Result::err)
				.orElseGet(() -> Result.ok(oks));
	}

	/**
	 * Combine the distinct failures and oks into a single value.
	 */
	public <Z> @NonNull Z reduce(@NonNull final BiFunction<List<Failure>, int[], Z> fn) {
		return fn.apply(errors(), oks);
	}

	/**
	 * Operate on the distinct failures and ok array without producing a new value.
	 */
	public void consume(@NonNull final BiConsumer<List<Failure>, int[]> fn) {
		fn.accept(errors(), oks);
	}

	/**
	 * Return a new {@code IntResultBatch} combining the failure counts and concatenating the oks of {@code this} and {@code that}.
	 */
	public @NonNull IntResultBatch append(@Nullable final IntResultBatch that) {
		if (that == null) return this;
		return new IntResultBatch(
				mergeErrorCounts(errorCounts, that.errorCounts),
				Data.append(oks, that.oks));
	}

	record Acc(Failure.FailureAccumulator errors, IntStream.Builder oks) {
		Acc() { this(new Failure.FailureAccumulator(), IntStream.builder()); }
		void add(final IntResult result) { result.consume(errors::add, oks::add); }
		IntResultBatch.Acc merge(final IntResultBatch.Acc other) {
			errors.merge(other.errors);
			other.oks.build().forEachOrdered(oks::add);
			return this;
		}
		IntResultBatch finish() { return new IntResultBatch(errors.toUnmodifiableCounts(), oks.build().toArray()); }
	}
}
