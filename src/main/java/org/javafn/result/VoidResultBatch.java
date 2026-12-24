package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.javafn.utils.Data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;
import java.util.stream.Collector;

import static org.javafn.result.AnyError.joined;

/**
 * A product type collection of multiple results, capturing both successful and failures, sorted.
 * This type can be produced from a {@link java.util.stream.Stream} of {@link VoidResult}s.
 * There are two primary use cases.  First, when you want to attempt multiple operations
 * and succeed if all succeed or fail reporting all the failures (rather than reporting
 * the first failure, having client code fix that error, then resubmit only to find the next error).
 * This use case can be thought of as a transaction.  If {@link #errors} is empty, commit the operations,
 * otherwise, rollback the successes and report the errors.  Second, you want to support partial
 * operations.  You want to attempt multiple operations which may succeed or fail, but these don't
 * affect the other operations.  You can aggregate the operations that fail and still report
 * on the successful ones.
 * <p>
 * Contrasting with the Result type, this is a product type, not a sum type.  Both values are present,
 * although they may be empty.
 * @param errors the error values
 * @param okCount the number of {@link VoidResult} ok values
 */
public record VoidResultBatch(@NonNull List<AnyError> errors, int okCount) {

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
     * Construct a {@code VoidResultBatch} defensively copying the supplied error list (treating {@code null} as empty).
     *
     * @param errors the error values, or {@code null} for empty
     * @param okCount the number of successful {@link VoidResult}s
     */
    public VoidResultBatch(@Nullable List<AnyError> errors, int okCount) {
        this.errors = errors == null ? List.of() : List.copyOf(errors);
        this.okCount = okCount;
    }

    /**
     * Construct an empty {@code VoidResultBatch}, useful for APIs that require a batch when there is nothing to report.
     *
     * @return an empty {@code VoidResultBatch}
     */
    public static @NonNull VoidResultBatch empty() { return new VoidResultBatch(List.of(), 0); }

    /**
     * Construct a {@code VoidResultBatch} from the supplied results.
     *
     * @param results the results to partition into errors and ok count
     * @return a {@code VoidResultBatch} containing the errors and ok count from {@code results}
     */
    public static @NonNull VoidResultBatch of(@NonNull final VoidResult... results) {
        return Arrays.stream(results).collect(collector());
    }

    /**
     * Return a {@link Collector} over a stream of {@link VoidResult}s producing a {@code VoidResultBatch}.
     *
     * @return a {@link Collector} accumulating {@link VoidResult}s into a {@code VoidResultBatch}
     * @see VoidResult#batch()
     */
    public static @NonNull Collector<VoidResult, ?, VoidResultBatch> collector() {
        return Collector.of(Acc::new, Acc::add, Acc::merge, Acc::finish);
    }

    /**
     * Check whether this batch contains any errors.
     *
     * @return {@code true} if {@link #errors} has one or more elements
     */
    public boolean hasErrors() { return !errors.isEmpty(); }
    /**
     * Check whether this batch recorded any ok results.
     *
     * @return {@code true} if {@link #okCount} is greater than zero
     */
    public boolean hasOks() { return okCount > 0; }
    /**
     * Check whether this batch contains only errors and no ok results.
     *
     * @return {@code true} if {@link #errors} is non-empty and {@link #okCount} is zero
     */
    public boolean isOnlyErrors() { return !errors.isEmpty() && okCount == 0; }
    /**
     * Check whether this batch contains only ok results and no errors.
     *
     * @return {@code true} if {@link #errors} is empty and {@link #okCount} is greater than zero
     */
    public boolean isOnlyOks() { return errors.isEmpty() && okCount > 0; }
    /**
     * Check whether this batch contains both errors and ok results.
     *
     * @return {@code true} if {@link #errors} is non-empty and {@link #okCount} is greater than zero
     */
    public boolean hasBoth() { return !errors.isEmpty() && okCount > 0; }

    /**
     * Return the total number of errors and ok results in this batch.
     *
     * @return {@code errors.size() + okCount}
     */
    public int size() { return errors.size() + okCount; }

    /**
     * Apply {@code errFn} to each error and {@code okFn} to {@link #okCount} to produce a new {@link ResultBatch}.
     *
     * @param errFn the mapping function applied to each error
     * @param okFn the function converting {@link #okCount} into a list of ok values
     * @param <O> the ok element type of the returned {@link ResultBatch}
     * @return a new {@link ResultBatch} containing the mapped errors and generated ok list
     */
    public <O> @NonNull ResultBatch<O> map(@NonNull final Function<AnyError, AnyError> errFn, @NonNull final IntFunction<List<O>> okFn) {
        return new ResultBatch<>(
                errors.stream().map(errFn).toList(),
                okFn.apply(okCount));
    }

    /**
     * Apply the supplied mapping function to the error elements and produce a new {@code VoidResultBatch}.
     *
     * @param fn the mapping function applied to each error
     * @return a new {@code VoidResultBatch} with mapped errors and unchanged {@link #okCount}
     */
    public @NonNull VoidResultBatch mapErrs(@NonNull final Function<AnyError, AnyError> fn) {
        return new VoidResultBatch(errors.stream().map(fn).toList(), okCount);
    }

    /**
     * Apply {@code fn} to {@link #okCount} to produce a {@link ResultBatch} preserving the errors.
     *
     * @param fn the function converting {@link #okCount} into a list of ok values
     * @param <Z> the ok element type of the returned {@link ResultBatch}
     * @return a new {@link ResultBatch} with unchanged errors and generated ok list
     */
    public <Z> @NonNull ResultBatch<Z> mapOks(@NonNull final IntFunction<List<Z>> fn) {
        return new ResultBatch<>(errors, fn.apply(okCount));
    }

    /**
     * Turn this {@code VoidResultBatch} into a {@link VoidResult}. If {@link #errors} is non-empty, return a
     * {@link VoidResult.Err} containing the joined errors, dropping the ok count.
     * Otherwise, return {@link VoidResult#ok()}.
     *
     * @return {@link VoidResult#ok()} if there are no errors, or {@code VoidResult.err(joined(errors))}
     */
    public @NonNull VoidResult fold() {
        return errors.isEmpty()
                ? VoidResult.ok()
                : VoidResult.err(joined(errors));
    }

    /**
     * Combine the errors and ok count into a single value, for example, a response object returned to a caller.
     *
     * @param fn the reducing function receiving {@code (errors, okCount)}
     * @param <Z> the reduced return type
     * @return the value produced by {@code fn}
     */
    public <Z> @NonNull Z reduce(@NonNull final ObjIntFunction<List<AnyError>, Z> fn) {
        return fn.apply(errors, okCount);
    }

    /**
     * Operate on the error list and ok count without producing a new value.
     *
     * @param fn the consumer receiving {@code (errors, okCount)}
     */
    public void consume(@NonNull final ObjIntConsumer<List<AnyError>> fn) {
        fn.accept(errors, okCount);
    }

    /**
     * Return a new {@code VoidResultBatch} with all errors of {@code this} and {@code that} concatenated and their ok counts summed.
     *
     * @param that the batch to append, or {@code null} to return {@code this} unchanged
     * @return a combined {@code VoidResultBatch}
     */
    public @NonNull VoidResultBatch append(@Nullable final VoidResultBatch that) {
        if (that == null) return this;
        return new VoidResultBatch(
                Data.append(errors, that.errors),
                okCount + that.okCount);
    }

    private record Acc(ArrayList<AnyError> errors, AtomicInteger okCount) {
        Acc() { this(new ArrayList<>(), new AtomicInteger(0)); }
        void add(final VoidResult result) { result.consume(errors::add, okCount::incrementAndGet); }
        Acc merge(final Acc other) {
            errors.addAll(other.errors);
            okCount.addAndGet(other.okCount.get());
            return this;
        }
        VoidResultBatch finish() { return new VoidResultBatch(errors, okCount.get()); }
    }
}
