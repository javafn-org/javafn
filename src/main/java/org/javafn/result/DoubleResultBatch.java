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
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.Collector;
import java.util.stream.DoubleStream;

import static org.javafn.result.ResultBatch.addSaturating;
import static org.javafn.result.ResultBatch.copyValidatedCounts;
import static org.javafn.result.ResultBatch.countFailures;
import static org.javafn.result.ResultBatch.mapErrorCounts;
import static org.javafn.result.ResultBatch.mergeErrorCounts;
import static org.javafn.result.ResultBatch.toOptionalFailure;
import static org.javafn.result.ResultBatch.totalErrorCount;

/**
 * A product-type collection of multiple {@link DoubleResult}s, capturing both deduplicated
 * {@link Failure}s (with occurrence counts) and unboxed {@code double} successes. Typically produced
 * from a {@link java.util.stream.Stream} of {@link DoubleResult}s via {@link DoubleResult#batch()}.
 *
 * @param errorCounts unmodifiable map of distinct {@link Failure}s to their positive occurrence counts
 * @param oks the {@link DoubleResult} ok values
 */
public record DoubleResultBatch(@NonNull Map<Failure, Integer> errorCounts, @NonNull double[] oks) {

	/**
	 * Construct a {@code DoubleResultBatch} defensively copying the supplied failure counts and ok array
	 * (treating {@code null} as empty).
	 *
	 * @param errorCounts the failure counts, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public DoubleResultBatch(@Nullable final Map<Failure, Integer> errorCounts, @Nullable final double[] oks) {
		this.errorCounts = copyValidatedCounts(errorCounts);
		this.oks = oks == null ? new double[0] : Arrays.copyOf(oks, oks.length);
	}

	/**
	 * Convenience constructor accepting a list of failures, collapsing duplicates into occurrence counts.
	 *
	 * @param errors the failure values, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public DoubleResultBatch(@Nullable final List<Failure> errors, @Nullable final double[] oks) {
		this(countFailures(errors), oks);
	}

	/**
	 * Construct an empty {@code DoubleResultBatch}, useful for APIs that require a batch when there is nothing to report.
	 *
	 * @return an empty {@code DoubleResultBatch}
	 */
	public static @NonNull DoubleResultBatch empty() { return new DoubleResultBatch(Map.of(), new double[0]); }

	/**
	 * Construct a {@code DoubleResultBatch} from the supplied results.
	 *
	 * @param results the results to partition into failures and oks
	 * @return a {@code DoubleResultBatch} containing the failures and oks from {@code results}
	 */
	public static @NonNull DoubleResultBatch of(@NonNull final DoubleResult... results) {
		return Arrays.stream(results).collect(collector());
	}

	/**
	 * Return a {@link Collector} over a stream of {@link DoubleResult}s producing a {@code DoubleResultBatch}.
	 * Duplicate failures are collapsed during accumulation to keep memory bounded.
	 *
	 * @return a {@link Collector} accumulating {@link DoubleResult}s into a {@code DoubleResultBatch}
	 * @see DoubleResult#batch()
	 */
	public static @NonNull Collector<DoubleResult, ?, DoubleResultBatch> collector() {
		return Collector.of(
				DoubleResultBatch.Acc::new,
				Acc::add,
				DoubleResultBatch.Acc::merge,
				DoubleResultBatch.Acc::finish);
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
	 * Apply the supplied mapping functions to the distinct failures and ok elements and produce a new {@code DoubleResultBatch}.
	 */
	public @NonNull DoubleResultBatch map(@NonNull final Function<Failure, Failure> errFn, @NonNull final DoubleUnaryOperator okFn) {
		return new DoubleResultBatch(
				mapErrorCounts(errorCounts, errFn),
				Arrays.stream(oks).map(okFn).toArray());
	}

	/**
	 * Apply the supplied mapping function to the distinct failure elements and produce a new {@code DoubleResultBatch}.
	 */
	public @NonNull DoubleResultBatch mapErrs(@NonNull final Function<Failure, Failure> fn) {
		return new DoubleResultBatch(mapErrorCounts(errorCounts, fn), oks);
	}

	/**
	 * Apply the supplied mapping operator to the ok elements and produce a new {@code DoubleResultBatch}.
	 */
	public @NonNull DoubleResultBatch mapOks(@NonNull final DoubleUnaryOperator fn) {
		return new DoubleResultBatch(errorCounts, Arrays.stream(oks).map(fn).toArray());
	}

	/**
	 * Map each primitive ok element to an object and return a {@link ResultBatch} preserving the failure counts.
	 */
	public <O> @NonNull ResultBatch<O> mapOksToObjs(@NonNull final DoubleFunction<O> fn) {
		return new ResultBatch<>(errorCounts, Arrays.stream(oks).mapToObj(fn).toList());
	}

	/**
	 * Turn this {@code DoubleResultBatch} into a {@link Result}. If any failures occurred, return a
	 * {@link Result.Err} containing {@link #joinedError()} (preserving occurrence counts), dropping the oks.
	 * Otherwise, return a {@link Result.Ok} containing the array of oks.
	 */
	public @NonNull Result<double[]> fold() {
		return joinedError()
				.<Result<double[]>>map(Result::err)
				.orElseGet(() -> Result.ok(oks));
	}

	/**
	 * Combine the distinct failures and oks into a single value.
	 */
	public <Z> @NonNull Z reduce(@NonNull final BiFunction<List<Failure>, double[], Z> fn) {
		return fn.apply(errors(), oks);
	}

	/**
	 * Operate on the distinct failures and ok array without producing a new value.
	 */
	public void consume(@NonNull final BiConsumer<List<Failure>, double[]> fn) {
		fn.accept(errors(), oks);
	}

	/**
	 * Return a new {@code DoubleResultBatch} combining the failure counts and concatenating the oks of {@code this} and {@code that}.
	 */
	public @NonNull DoubleResultBatch append(@Nullable final DoubleResultBatch that) {
		if (that == null) return this;
		return new DoubleResultBatch(
				mergeErrorCounts(errorCounts, that.errorCounts),
				Data.append(oks, that.oks));
	}

	record Acc(Failure.FailureAccumulator errors, DoubleStream.Builder oks) {
		Acc() { this(new Failure.FailureAccumulator(), DoubleStream.builder()); }
		void add(final DoubleResult result) { result.consume(errors::add, oks::add); }
		DoubleResultBatch.Acc merge(final DoubleResultBatch.Acc other) {
			errors.merge(other.errors);
			other.oks.build().forEachOrdered(oks::add);
			return this;
		}
		DoubleResultBatch finish() { return new DoubleResultBatch(errors.toUnmodifiableCounts(), oks.build().toArray()); }
	}
}
