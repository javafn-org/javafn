package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.javafn.utils.Data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collector;
import java.util.stream.IntStream;

import static org.javafn.result.AnyError.joined;

/**
 * A product-type collection of multiple {@link IntResult}s, capturing both errors and unboxed
 * {@code int} successes. Typically produced from a {@link java.util.stream.Stream} of
 * {@link IntResult}s via {@link IntResult#batch()}.
 *
 * @param errors the {@link IntResult} error values
 * @param oks the {@link IntResult} ok values
 */
public record IntResultBatch(@NonNull List<AnyError> errors, @NonNull int[] oks) {
    /**
     * Construct a {@code IntResultBatch} defensively copying the supplied errors and ok array (treating {@code null} as empty).
     *
     * @param errors the error values, or {@code null} for empty
     * @param oks the ok values, or {@code null} for empty
     */
    public IntResultBatch(@Nullable List<AnyError> errors, @Nullable int[] oks) {
        this.errors = errors == null ? List.of() : List.copyOf(errors);
        this.oks = oks == null ? new int[0] : Arrays.copyOf(oks, oks.length);
    }

    /**
     * Construct an empty {@code IntResultBatch}, useful for APIs that require a batch when there is nothing to report.
     *
     * @return an empty {@code IntResultBatch}
     */
    public static @NonNull IntResultBatch empty() { return new IntResultBatch(List.of(), new int[0]); }

    /**
     * Construct a {@code IntResultBatch} from the supplied results.
     *
     * @param results the results to partition into errors and oks
     * @return a {@code IntResultBatch} containing the errors and oks from {@code results}
     */
    public static @NonNull IntResultBatch of(@NonNull final IntResult... results) {
        return Arrays.stream(results).collect(collector());
    }

    /**
     * Return a {@link Collector} over a stream of {@link IntResult}s producing a {@code IntResultBatch}.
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

    /**
     * Check whether this batch contains any errors.
     *
     * @return {@code true} if {@link #errors} has one or more elements
     */
    public boolean hasErrors() { return !errors.isEmpty(); }
    /**
     * Check whether this batch contains any ok values.
     *
     * @return {@code true} if {@link #oks} has one or more elements
     */
    public boolean hasOks() { return oks.length > 0; }
    /**
     * Check whether this batch contains only errors and no ok values.
     *
     * @return {@code true} if {@link #errors} is non-empty and {@link #oks} is empty
     */
    public boolean isOnlyErrors() { return !errors.isEmpty() && oks.length == 0; }
    /**
     * Check whether this batch contains only ok values and no errors.
     *
     * @return {@code true} if {@link #errors} is empty and {@link #oks} is non-empty
     */
    public boolean isOnlyOks() { return errors.isEmpty() && oks.length > 0; }
    /**
     * Check whether this batch contains both errors and ok values.
     *
     * @return {@code true} if both {@link #errors} and {@link #oks} are non-empty
     */
    public boolean hasBoth() { return !errors.isEmpty() && oks.length > 0; }

    /**
     * Return the total number of errors and ok values in this batch.
     *
     * @return {@code errors.size() + oks.length}
     */
    public int size() { return errors.size() + oks.length; }

    /**
     * Apply the supplied mapping functions to the error and ok elements and produce a new {@code IntResultBatch}.
     *
     * @param errFn the mapping function applied to each error
     * @param okFn the mapping operator applied to each ok value
     * @return a new {@code IntResultBatch} containing the mapped errors and oks
     */
    public @NonNull IntResultBatch map(@NonNull final Function<AnyError, AnyError> errFn, @NonNull final IntUnaryOperator okFn) {
        return new IntResultBatch(
                errors.stream().map(errFn).toList(),
                Arrays.stream(oks).map(okFn).toArray());
    }

    /**
     * Apply the supplied mapping function to the error elements and produce a new {@code IntResultBatch}.
     *
     * @param fn the mapping function applied to each error
     * @return a new {@code IntResultBatch} with mapped errors and unchanged oks
     */
    public @NonNull IntResultBatch mapErrs(@NonNull final Function<AnyError, AnyError> fn) {
        return new IntResultBatch(errors.stream().map(fn).toList(), oks);
    }

    /**
     * Apply the supplied mapping operator to the ok elements and produce a new {@code IntResultBatch}.
     *
     * @param fn the mapping operator applied to each ok value
     * @return a new {@code IntResultBatch} with unchanged errors and mapped oks
     */
    public @NonNull IntResultBatch mapOks(@NonNull final IntUnaryOperator fn) {
        return new IntResultBatch(errors, Arrays.stream(oks).map(fn).toArray());
    }

    /**
     * Map each primitive ok element to an object and return a {@link ResultBatch} preserving the errors.
     *
     * @param fn the mapping function applied to each ok value
     * @param <O> the mapped ok element type
     * @return a {@link ResultBatch} with unchanged errors and mapped ok values
     */
    public <O> @NonNull ResultBatch<O> mapOksToObjs(@NonNull final IntFunction<O> fn) {
        return new ResultBatch<>(errors, Arrays.stream(oks).mapToObj(fn).toList());
    }

    /**
     * Turn this {@code IntResultBatch} into a {@link Result}. If {@link #errors} is non-empty, return a
     * {@link Result.Err} containing the joined errors, dropping the oks.
     * Otherwise, return a {@link Result.Ok} containing the array of oks.
     *
     * @return {@code Result.ok(oks)} if there are no errors, or {@code Result.err(joined(errors))}
     */
    public @NonNull Result<int[]> fold() {
        return errors.isEmpty()
                ? Result.ok(oks)
                : Result.err(joined(errors));
    }

    /**
     * Combine the errors and oks into a single value, for example, a response object returned to a caller.
     *
     * @param fn the reducing function receiving {@code (errors, oks)}
     * @param <Z> the reduced return type
     * @return the value produced by {@code fn}
     */
    public <Z> @NonNull Z reduce(@NonNull final BiFunction<List<AnyError>, int[], Z> fn) {
        return fn.apply(errors, oks);
    }

    /**
     * Operate on the error list and ok array without producing a new value.
     *
     * @param fn the consumer receiving {@code (errors, oks)}
     */
    public void consume(@NonNull final BiConsumer<List<AnyError>, int[]> fn) {
        fn.accept(errors, oks);
    }

    /**
     * Return a new {@code IntResultBatch} with all elements of {@code this} followed by all elements of {@code that}.
     *
     * @param that the batch to append, or {@code null} to return {@code this} unchanged
     * @return a combined {@code IntResultBatch}
     */
    public @NonNull IntResultBatch append(@Nullable final IntResultBatch that) {
        if (that == null) return this;
        return new IntResultBatch(
                Data.append(errors, that.errors),
                Data.append(oks, that.oks));
    }

    record Acc(ArrayList<AnyError> errors, IntStream.Builder oks) {
        Acc() { this(new ArrayList<>(), IntStream.builder()); }
        void add(final IntResult result) { result.consume(errors::add, oks::add); }
        IntResultBatch.Acc merge(final IntResultBatch.Acc other) {
            errors.addAll(other.errors);
            other.oks.build().forEachOrdered(oks::add);
            return this;
        }
        IntResultBatch finish() { return new IntResultBatch(errors, oks.build().toArray()); }
    }
}
