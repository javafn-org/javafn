package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.javafn.utils.Data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collector;

/**
 * A product-type collection of multiple {@link Result}s, capturing both successes and deduplicated
 * {@link Failure}s (with occurrence counts). Typically produced from a {@link java.util.stream.Stream}
 * of {@link Result}s via {@link Result#batch()}.
 *
 * <p>Identical failures are collapsed at collection time so large homogeneous failure batches
 * remain bounded in memory while tracking exact occurrence counts via {@link #errorCounts()},
 * {@link #errorCount()}, and {@link #joinedError()}.</p>
 *
 * @param <OK> the ok element type
 * @param errorCounts unmodifiable map of distinct {@link Failure}s to their positive occurrence counts
 * @param oks the {@link Result} ok values
 */
public record ResultBatch<OK>(@NonNull Map<Failure, Integer> errorCounts, @NonNull List<OK> oks) {

	/**
	 * Construct a {@code ResultBatch} defensively copying the supplied failure counts and ok list
	 * (treating {@code null} as empty).
	 *
	 * @param errorCounts the failure counts, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public ResultBatch(@Nullable final Map<Failure, Integer> errorCounts, @Nullable final List<OK> oks) {
		this.errorCounts = copyValidatedCounts(errorCounts);
		this.oks = oks == null ? List.of() : List.copyOf(oks);
	}

	/**
	 * Convenience constructor accepting a list of failures, collapsing duplicates into occurrence counts.
	 *
	 * @param errors the failure values, or {@code null} for empty
	 * @param oks the ok values, or {@code null} for empty
	 */
	public ResultBatch(@Nullable final List<Failure> errors, @Nullable final List<OK> oks) {
		this(countFailures(errors), oks);
	}

	/**
	 * Construct an empty {@code ResultBatch}, useful for APIs that require a {@code ResultBatch}
	 * when there is nothing to report.
	 *
	 * @param <O> the ok element type
	 * @return an empty {@code ResultBatch}
	 */
	public static <O> @NonNull ResultBatch<O> empty() { return new ResultBatch<>(Map.of(), List.of()); }

	/**
	 * Construct a {@code ResultBatch} from the supplied results.
	 *
	 * @param results the results to partition into failures and oks
	 * @param <O> the ok element type
	 * @return a {@code ResultBatch} containing the failures and oks from {@code results}
	 */
	@SafeVarargs
	public static <O> @NonNull ResultBatch<O> of(@NonNull final Result<O>... results) {
		return Arrays.stream(results).collect(collector());
	}

	/**
	 * Return a {@link Collector} over a stream of {@link Result}s producing a {@code ResultBatch}.
	 * Duplicate failures are collapsed during accumulation to keep memory bounded.
	 *
	 * @param <O> the ok element type
	 * @return a {@link Collector} accumulating {@link Result}s into a {@code ResultBatch}
	 * @see Result#batch()
	 */
	public static <O> @NonNull Collector<Result<O>, ?, ResultBatch<O>> collector() {
		return Collector.<Result<O>, Acc<O>, ResultBatch<O>>of(Acc::new, Acc::add, Acc::merge, Acc::finish);
	}

	/**
	 * Return the distinct {@link Failure} values in this batch as an unmodifiable list.
	 * To inspect occurrence counts or build a single failure preserving counts, see
	 * {@link #errorCounts()}, {@link #errorCount()}, and {@link #joinedError()}.
	 *
	 * @return unmodifiable list of distinct failures
	 */
	public @NonNull List<Failure> errors() {
		return List.copyOf(errorCounts.keySet());
	}

	/**
	 * Return the total number of failure occurrences in this batch (the sum of all counts in
	 * {@link #errorCounts()}, saturating at {@link Integer#MAX_VALUE}).
	 *
	 * @return total failure occurrence count
	 */
	public int errorCount() {
		return totalErrorCount(errorCounts);
	}

	/**
	 * Return the joined {@link Failure} for this batch (preserving occurrence counts), or
	 * {@link Optional#empty()} if this batch has no errors.
	 *
	 * @return {@link Optional#empty()} when error-free, a single {@link Failure} if exactly one
	 *         failure occurred once, or a {@link Failure.FailureSet} for 2+ failure occurrences
	 */
	public @NonNull Optional<Failure> joinedError() {
		return toOptionalFailure(errorCounts);
	}

	/** Check whether this batch contains any failures. */
	public boolean hasErrors() { return !errorCounts.isEmpty(); }
	/** Check whether this batch contains any ok values. */
	public boolean hasOks() { return !oks.isEmpty(); }
	/** Check whether this batch contains only failures and no ok values. */
	public boolean isOnlyErrors() { return !errorCounts.isEmpty() && oks.isEmpty(); }
	/** Check whether this batch contains only ok values and no failures. */
	public boolean isOnlyOks() { return errorCounts.isEmpty() && !oks.isEmpty(); }
	/** Check whether this batch contains both failures and ok values. */
	public boolean hasBoth() { return !errorCounts.isEmpty() && !oks.isEmpty(); }

	/**
	 * Return the total number of failure occurrences and ok values in this batch.
	 *
	 * @return {@code errorCount() + oks.size()}
	 */
	public int size() { return addSaturating(errorCount(), oks.size()); }

	/**
	 * Apply the supplied mapping functions to the failures and ok elements and produce a new
	 * {@code ResultBatch} (re-collapsing failures if {@code errFn} maps distinct failures to equal ones).
	 *
	 * @param errFn the mapping function applied to each distinct failure
	 * @param okFn the mapping function applied to each ok value
	 * @param <O> the new ok element type
	 * @return a new {@code ResultBatch} with mapped failures and oks
	 */
	public <O> @NonNull ResultBatch<O> map(@NonNull final Function<Failure, Failure> errFn, @NonNull final Function<OK, O> okFn) {
		return new ResultBatch<>(
				mapErrorCounts(errorCounts, errFn),
				oks.stream().map(okFn).toList());
	}

	/**
	 * Apply the supplied mapping function to the failure elements and produce a new {@code ResultBatch}
	 * (re-collapsing failures if {@code fn} maps distinct failures to equal ones).
	 *
	 * @param fn the mapping function applied to each distinct failure
	 * @return a new {@code ResultBatch} with mapped failures and unchanged oks
	 */
	public @NonNull ResultBatch<OK> mapErrs(@NonNull final Function<Failure, Failure> fn) {
		return new ResultBatch<>(mapErrorCounts(errorCounts, fn), oks);
	}

	/**
	 * Apply the supplied mapping function to the ok elements and produce a new {@code ResultBatch}.
	 *
	 * @param fn the mapping function applied to each ok value
	 * @param <Z> the new ok element type
	 * @return a new {@code ResultBatch} with unchanged failures and mapped oks
	 */
	public <Z> @NonNull ResultBatch<Z> mapOks(@NonNull final Function<OK, Z> fn) {
		return new ResultBatch<>(errorCounts, oks.stream().map(fn).toList());
	}

	/**
	 * Turn this {@code ResultBatch} into a {@link Result}. If any failures occurred, return a
	 * {@link Result.Err} containing {@link #joinedError()} (preserving occurrence counts), dropping the oks.
	 * Otherwise, return a {@link Result.Ok} containing the list of oks.
	 *
	 * @return {@code Result.ok(oks)} if there are no failures, or {@code Result.err(joinedError)}
	 */
	public @NonNull Result<List<OK>> fold() {
		return joinedError()
				.<Result<List<OK>>>map(Result::err)
				.orElseGet(() -> Result.ok(oks));
	}

	/**
	 * Combine the distinct failures and oks into a single value, for example, a response object returned to a caller.
	 *
	 * @param fn the reducing function receiving {@code (errors(), oks)}
	 * @param <Z> the reduced return type
	 * @return the value produced by {@code fn}
	 */
	public <Z> @NonNull Z reduce(@NonNull final BiFunction<List<Failure>, List<OK>, Z> fn) {
		return fn.apply(errors(), oks);
	}

	/**
	 * Operate on the distinct failures and ok list without producing a new value.
	 *
	 * @param fn the consumer receiving {@code (errors(), oks)}
	 */
	public void consume(@NonNull final BiConsumer<List<Failure>, List<OK>> fn) {
		fn.accept(errors(), oks);
	}

	/**
	 * Return a new {@code ResultBatch} with all failures (summing duplicate counts) and oks of
	 * {@code this} followed by {@code that}.
	 *
	 * @param that the batch to append, or {@code null} to return {@code this} unchanged
	 * @return a combined {@code ResultBatch}
	 */
	public @NonNull ResultBatch<OK> append(@Nullable final ResultBatch<OK> that) {
		if (that == null) return this;
		return new ResultBatch<>(
				mergeErrorCounts(errorCounts, that.errorCounts),
				Data.append(oks, that.oks));
	}

	/* ── Package-private batch helpers shared across all *ResultBatch types ─────── */

	static @NonNull Map<Failure, Integer> copyValidatedCounts(@Nullable final Map<Failure, Integer> counts) {
		if (counts == null || counts.isEmpty()) {
			return Map.of();
		}
		final Map<Failure, Integer> copy = new LinkedHashMap<>(counts.size());
		for (final Map.Entry<Failure, Integer> entry : counts.entrySet()) {
			final Failure key = Objects.requireNonNull(entry.getKey(), "failure key must not be null");
			final Integer val = Objects.requireNonNull(entry.getValue(), "failure count must not be null");
			if (val <= 0) {
				throw new IllegalArgumentException("Failure count must be positive (got " + val + ")");
			}
			copy.put(key, val);
		}
		return Collections.unmodifiableMap(copy);
	}

	static @NonNull Map<Failure, Integer> countFailures(@Nullable final List<Failure> errors) {
		if (errors == null || errors.isEmpty()) {
			return Map.of();
		}
		final Failure.FailureAccumulator acc = new Failure.FailureAccumulator();
		for (final Failure f : errors) {
			acc.add(f);
		}
		return acc.toUnmodifiableCounts();
	}

	static @NonNull Map<Failure, Integer> mapErrorCounts(
			@NonNull final Map<Failure, Integer> counts,
			@NonNull final Function<Failure, Failure> fn) {
		Objects.requireNonNull(fn, "fn must not be null");
		if (counts.isEmpty()) {
			return Map.of();
		}
		final Failure.FailureAccumulator acc = new Failure.FailureAccumulator();
		for (final Map.Entry<Failure, Integer> entry : counts.entrySet()) {
			acc.addWithCount(Objects.requireNonNull(fn.apply(entry.getKey()), "mapped failure must not be null"), entry.getValue());
		}
		return acc.toUnmodifiableCounts();
	}

	static @NonNull Map<Failure, Integer> mergeErrorCounts(
			@NonNull final Map<Failure, Integer> left,
			@NonNull final Map<Failure, Integer> right) {
		if (left.isEmpty()) return right;
		if (right.isEmpty()) return left;
		final Failure.FailureAccumulator acc = new Failure.FailureAccumulator();
		acc.addAll(left);
		acc.addAll(right);
		return acc.toUnmodifiableCounts();
	}

	static int totalErrorCount(@NonNull final Map<Failure, Integer> counts) {
		long total = 0L;
		for (final int count : counts.values()) {
			total += count;
		}
		return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
	}

	static int addSaturating(final int a, final int b) {
		final long sum = (long) a + (long) b;
		return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
	}

	static @NonNull Optional<Failure> toOptionalFailure(@NonNull final Map<Failure, Integer> counts) {
		if (counts.isEmpty()) {
			return Optional.empty();
		}
		if (counts.size() == 1) {
			final Map.Entry<Failure, Integer> only = counts.entrySet().iterator().next();
			if (only.getValue() == 1) {
				return Optional.of(only.getKey());
			}
		}
		return Optional.of(new Failure.FailureSet(counts));
	}

	private record Acc<O>(Failure.FailureAccumulator errors, ArrayList<O> oks) {
		Acc() { this(new Failure.FailureAccumulator(), new ArrayList<>()); }
		void add(final Result<O> result) { result.consume(errors::add, oks::add); }
		Acc<O> merge(final Acc<O> other) {
			errors.merge(other.errors);
			oks.addAll(other.oks);
			return this;
		}
		ResultBatch<O> finish() { return new ResultBatch<>(errors.toUnmodifiableCounts(), oks); }
	}
}
