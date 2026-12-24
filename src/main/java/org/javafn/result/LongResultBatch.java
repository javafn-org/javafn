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
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;
import java.util.stream.Collector;
import java.util.stream.LongStream;

import static org.javafn.result.AnyError.joined;

/**
 * A product-type collection of multiple {@link LongResult}s, capturing both errors and unboxed
 * {@code long} successes. Typically produced from a {@link java.util.stream.Stream} of
 * {@link LongResult}s via {@link LongResult#batch()}.
 *
 * @param errors the {@link LongResult} error values
 * @param oks the {@link LongResult} ok values
 */
public record LongResultBatch(@NonNull List<AnyError> errors, @NonNull long[] oks) {
    /**
     * Construct a {@code LongResultBatch} defensively copying the supplied errors and ok array (treating {@code null} as empty).
     *
     * @param errors the error values, or {@code null} for empty
     * @param oks the ok values, or {@code null} for empty
     */
    public LongResultBatch(@Nullable List<AnyError> errors, @Nullable long[] oks) {
        this.errors = errors == null ? List.of() : List.copyOf(errors);
        this.oks = oks == null ? new long[0] : Arrays.copyOf(oks, oks.length);
    }

    /**
     * Construct an empty {@code LongResultBatch}, useful for APIs that require a batch when there is nothing to report.
     *
     * @return an empty {@code LongResultBatch}
     */
    public static @NonNull LongResultBatch empty() { return new LongResultBatch(List.of(), new long[0]); }

    /**
     * Construct a {@code LongResultBatch} from the supplied results.
     *
     * @param results the results to partition into errors and oks
     * @return a {@code LongResultBatch} containing the errors and oks from {@code results}
     */
    public static @NonNull LongResultBatch of(@NonNull final LongResult... results) {
        return Arrays.stream(results).collect(collector());
    }

    /**
     * Return a {@link Collector} over a stream of {@link LongResult}s producing a {@code LongResultBatch}.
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
    public long size() { return errors.size() + oks.length; }

    /**
     * Apply the supplied mapping functions to the error and ok elements and produce a new {@code LongResultBatch}.
     *
     * @param errFn the mapping function applied to each error
     * @param okFn the mapping operator applied to each ok value
     * @return a new {@code LongResultBatch} containing the mapped errors and oks
     */
    public @NonNull LongResultBatch map(@NonNull final Function<AnyError, AnyError> errFn, @NonNull final LongUnaryOperator okFn) {
        return new LongResultBatch(
                errors.stream().map(errFn).toList(),
                Arrays.stream(oks).map(okFn).toArray());
    }

    /**
     * Apply the supplied mapping function to the error elements and produce a new {@code LongResultBatch}.
     *
     * @param fn the mapping function applied to each error
     * @return a new {@code LongResultBatch} with mapped errors and unchanged oks
     */
    public @NonNull LongResultBatch mapErrs(@NonNull final Function<AnyError, AnyError> fn) {
        return new LongResultBatch(errors.stream().map(fn).toList(), oks);
    }

    /**
     * Apply the supplied mapping operator to the ok elements and produce a new {@code LongResultBatch}.
     *
     * @param fn the mapping operator applied to each ok value
     * @return a new {@code LongResultBatch} with unchanged errors and mapped oks
     */
    public @NonNull LongResultBatch mapOks(@NonNull final LongUnaryOperator fn) {
        return new LongResultBatch(errors, Arrays.stream(oks).map(fn).toArray());
    }

    /**
     * Map each primitive ok element to an object and return a {@link ResultBatch} preserving the errors.
     *
     * @param fn the mapping function applied to each ok value
     * @param <O> the mapped ok element type
     * @return a {@link ResultBatch} with unchanged errors and mapped ok values
     */
    public <O> @NonNull ResultBatch<O> mapOksToObjs(@NonNull final LongFunction<O> fn) {
        return new ResultBatch<>(errors, Arrays.stream(oks).mapToObj(fn).toList());
    }

    /**
     * Turn this {@code LongResultBatch} into a {@link Result}. If {@link #errors} is non-empty, return a
     * {@link Result.Err} containing the joined errors, dropping the oks.
     * Otherwise, return a {@link Result.Ok} containing the array of oks.
     *
     * @return {@code Result.ok(oks)} if there are no errors, or {@code Result.err(joined(errors))}
     */
    public @NonNull Result<long[]> fold() {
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
    public <Z> @NonNull Z reduce(@NonNull final BiFunction<List<AnyError>, long[], Z> fn) {
        return fn.apply(errors, oks);
    }

    /**
     * Operate on the error list and ok array without producing a new value.
     *
     * @param fn the consumer receiving {@code (errors, oks)}
     */
    public void consume(@NonNull final BiConsumer<List<AnyError>, long[]> fn) {
        fn.accept(errors, oks);
    }

    /**
     * Return a new {@code LongResultBatch} with all elements of {@code this} followed by all elements of {@code that}.
     *
     * @param that the batch to append, or {@code null} to return {@code this} unchanged
     * @return a combined {@code LongResultBatch}
     */
    public @NonNull LongResultBatch append(@Nullable final LongResultBatch that) {
        if (that == null) return this;
        return new LongResultBatch(
                Data.append(errors, that.errors),
                Data.append(oks, that.oks));
    }

    record Acc(ArrayList<AnyError> errors, LongStream.Builder oks) {
        Acc() { this(new ArrayList<>(), LongStream.builder()); }
        void add(final LongResult result) { result.consume(errors::add, oks::add); }
        LongResultBatch.Acc merge(final LongResultBatch.Acc other) {
            errors.addAll(other.errors);
            other.oks.build().forEachOrdered(oks::add);
            return this;
        }
        LongResultBatch finish() { return new LongResultBatch(errors, oks.build().toArray()); }
    }
}
