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
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;
import java.util.stream.Collector;
import java.util.stream.LongStream;

import static org.javafn.result.ResultBatch.addSaturating;
import static org.javafn.result.ResultBatch.copyValidatedCounts;
import static org.javafn.result.ResultBatch.countFailures;
import static org.javafn.result.ResultBatch.mapErrorCounts;
import static org.javafn.result.ResultBatch.mergeErrorCounts;
import static org.javafn.result.ResultBatch.toOptionalFailure;
import static org.javafn.result.ResultBatch.totalErrorCount;

/**
 * A product-type collection of multiple {@link LongResult}s, capturing both deduplicated
 * {@link Failure}s (with occurrence counts) and unboxed {@code long} successes. Typically produced
 * from a {@link java.util.stream.Stream} of {@link LongResult}s via {@link LongResult#batch()}.
 *
 * @param errorCounts unmodifiable map of distinct {@link Failure}s to their positive occurrence counts
 * @param oks the {@link LongResult} ok values
 */
public record LongResultBatch(@NonNull Map<Failure, Integer> errorCounts, @NonNull long[] oks) {

	/**
	 * Construct a {@code LongResultBatch} defensively copying the supplied failure counts and ok array
	 * (treating {@code null} as empty).
	 *
	 * @param errorCounts the failure counts, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public LongResultBatch(@Nullable final Map<Failure, Integer> errorCounts, @Nullable final long[] oks) {
		this.errorCounts = copyValidatedCounts(errorCounts);
		this.oks = oks == null ? new long[0] : Arrays.copyOf(oks, oks.length);
	}

	/**
	 * Convenience constructor accepting a list of failures, collapsing duplicates into occurrence counts.
	 *
	 * @param errors the failure values, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public LongResultBatch(@Nullable final List<Failure> errors, @Nullable final long[] oks) {
		this(countFailures(errors), oks);
	}

	/**
	 * Construct an empty {@code LongResultBatch}, useful for APIs that require a batch when there is nothing to report.
	 *
	 * @return an empty {@code LongResultBatch}
	 */
	public static @NonNull LongResultBatch empty() { return new LongResultBatch(Map.of(), new long[0]); }

	/**
	 * Construct a {@code LongResultBatch} from the supplied results.
	 *
	 * @param results the results to partition into failures and oks
	 * @return a {@code LongResultBatch} containing the failures and oks from {@code results}
	 */
	public static @NonNull LongResultBatch of(@NonNull final LongResult... results) {
		return Arrays.stream(results).collect(collector());
	}

	/**
	 * Return a {@link Collector} over a stream of {@link LongResult}s producing a {@code LongResultBatch}.
	 * Duplicate failures are collapsed during accumulation to keep memory bounded.
	 *
	 * @return a {@link Collector} accumulating {@link LongResult}s into a {@code LongResultBatch}
	 * @see LongResult#batch()
	 */
	public static @NonNull Collector<LongResult, ?, LongResultBatch> collector() {
		return Collector.of(
				LongResultBatch.Acc::new,
				Acc::add,
				LongResultBatch.Acc::merge,
				LongResultBatch.Acc::finish);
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
	 * Apply the supplied mapping functions to the distinct failures and ok elements and produce a new {@code LongResultBatch}.
	 */
	public @NonNull LongResultBatch map(@NonNull final Function<Failure, Failure> errFn, @NonNull final LongUnaryOperator okFn) {
		return new LongResultBatch(
				mapErrorCounts(errorCounts, errFn),
				Arrays.stream(oks).map(okFn).toArray());
	}

	/**
	 * Apply the supplied mapping function to the distinct failure elements and produce a new {@code LongResultBatch}.
	 */
	public @NonNull LongResultBatch mapErrs(@NonNull final Function<Failure, Failure> fn) {
		return new LongResultBatch(mapErrorCounts(errorCounts, fn), oks);
	}

	/**
	 * Apply the supplied mapping operator to the ok elements and produce a new {@code LongResultBatch}.
	 */
	public @NonNull LongResultBatch mapOks(@NonNull final LongUnaryOperator fn) {
		return new LongResultBatch(errorCounts, Arrays.stream(oks).map(fn).toArray());
	}

	/**
	 * Map each primitive ok element to an object and return a {@link ResultBatch} preserving the failure counts.
	 */
	public <O> @NonNull ResultBatch<O> mapOksToObjs(@NonNull final LongFunction<O> fn) {
		return new ResultBatch<>(errorCounts, Arrays.stream(oks).mapToObj(fn).toList());
	}

	/**
	 * Turn this {@code LongResultBatch} into a {@link Result}. If any failures occurred, return a
	 * {@link Result.Err} containing {@link #joinedError()} (preserving occurrence counts), dropping the oks.
	 * Otherwise, return a {@link Result.Ok} containing the array of oks.
	 */
	public @NonNull Result<long[]> fold() {
		return joinedError()
				.<Result<long[]>>map(Result::err)
				.orElseGet(() -> Result.ok(oks));
	}

	/**
	 * Combine the distinct failures and oks into a single value.
	 */
	public <Z> @NonNull Z reduce(@NonNull final BiFunction<List<Failure>, long[], Z> fn) {
		return fn.apply(errors(), oks);
	}

	/**
	 * Operate on the distinct failures and ok array without producing a new value.
	 */
	public void consume(@NonNull final BiConsumer<List<Failure>, long[]> fn) {
		fn.accept(errors(), oks);
	}

	/**
	 * Return a new {@code LongResultBatch} combining the failure counts and concatenating the oks of {@code this} and {@code that}.
	 */
	public @NonNull LongResultBatch append(@Nullable final LongResultBatch that) {
		if (that == null) return this;
		return new LongResultBatch(
				mergeErrorCounts(errorCounts, that.errorCounts),
				Data.append(oks, that.oks));
	}

	record Acc(Failure.FailureAccumulator errors, LongStream.Builder oks) {
		Acc() { this(new Failure.FailureAccumulator(), LongStream.builder()); }
		void add(final LongResult result) { result.consume(errors::add, oks::add); }
		LongResultBatch.Acc merge(final LongResultBatch.Acc other) {
			errors.merge(other.errors);
			other.oks.build().forEachOrdered(oks::add);
			return this;
		}
		LongResultBatch finish() { return new LongResultBatch(errors.toUnmodifiableCounts(), oks.build().toArray()); }
	}
}
