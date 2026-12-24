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
import java.util.stream.Collector;

import static org.javafn.result.AnyError.joined;

/**
 * A product type collection of multiple results, capturing both successful and failures, sorted.
 * This type can be produced from a {@link java.util.stream.Stream} of {@link Result}s.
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
 * @param <OK> the ok element type
 * @param errors the {@link Result} error values
 * @param oks the {@link Result} ok values
 */
public record ResultBatch<OK>(@NonNull List<AnyError> errors, @NonNull List<OK> oks) {

    /**
     * Construct a {@code ResultBatch} defensively copying the supplied lists (treating {@code null} as empty).
     *
     * @param errors the error values, or {@code null} for empty
     * @param oks the ok values, or {@code null} for empty
     */
    public ResultBatch(@Nullable List<AnyError> errors, @Nullable List<OK> oks) {
        this.errors = errors == null ? List.of() : List.copyOf(errors);
        this.oks = oks == null ? List.of() : List.copyOf(oks);
    }

    /**
     * Construct an empty {@code ResultBatch}, useful for APIs that require a {@code ResultBatch}
     * when there is nothing to report.
     *
     * @param <O> the ok element type
     * @return an empty {@code ResultBatch}
     */
    public static <O> @NonNull ResultBatch<O> empty() { return new ResultBatch<>(List.of(), List.of()); }

    /**
     * Construct a {@code ResultBatch} from the supplied results. This is useful for APIs that require
     * a {@code ResultBatch}, e.g. as a return type, when you have individual items rather than a stream.
     *
     * @param results the results to partition into errors and oks
     * @param <O> the ok element type
     * @return a {@code ResultBatch} containing the errors and oks from {@code results}
     */
    @SafeVarargs
    public static <O> @NonNull ResultBatch<O> of(@NonNull final Result<O>... results) {
        return Arrays.stream(results).collect(collector());
    }

    /**
     * Return a {@link Collector} over a stream of {@link Result}s producing a {@code ResultBatch}.
     *
     * @param <O> the ok element type
     * @return a {@link Collector} accumulating {@link Result}s into a {@code ResultBatch}
     * @see Result#batch()
     */
    public static <O> @NonNull Collector<Result<O>, ?, ResultBatch<O>> collector() {
        return Collector.<Result<O>, Acc<O>, ResultBatch<O>>of(Acc::new, Acc::add, Acc::merge, Acc::finish);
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
    public boolean hasOks() { return !oks.isEmpty(); }
    /**
     * Check whether this batch contains only errors and no ok values.
     *
     * @return {@code true} if {@link #errors} is non-empty and {@link #oks} is empty
     */
    public boolean isOnlyErrors() { return !errors.isEmpty() && oks.isEmpty(); }
    /**
     * Check whether this batch contains only ok values and no errors.
     *
     * @return {@code true} if {@link #errors} is empty and {@link #oks} is non-empty
     */
    public boolean isOnlyOks() { return errors.isEmpty() && !oks.isEmpty(); }
    /**
     * Check whether this batch contains both errors and ok values.
     *
     * @return {@code true} if both {@link #errors} and {@link #oks} are non-empty
     */
    public boolean hasBoth() { return !errors.isEmpty() && ! oks.isEmpty(); }

    /**
     * Return the total number of errors and ok values in this batch.
     *
     * @return {@code errors.size() + oks.size()}
     */
    public int size() { return errors.size() + oks.size(); }

    /**
     * Apply the supplied mapping functions to their respective list elements and produce a new
     * {@code ResultBatch} containing the results.
     *
     * @param errFn the mapping function applied to each error
     * @param okFn the mapping function applied to each ok value
     * @param <O> the new ok element type
     * @return a new {@code ResultBatch} with mapped errors and oks
     */
    public <O> @NonNull ResultBatch<O> map(@NonNull final Function<AnyError, AnyError> errFn, @NonNull final Function<OK, O> okFn) {
        return new ResultBatch<>(
                errors.stream().map(errFn).toList(),
                oks.stream().map(okFn).toList());
    }

    /**
     * Apply the supplied mapping function to the error elements and produce a new {@code ResultBatch}.
     *
     * @param fn the mapping function applied to each error
     * @return a new {@code ResultBatch} with mapped errors and unchanged oks
     */
    public @NonNull ResultBatch<OK> mapErrs(@NonNull final Function<AnyError, AnyError> fn) {
        return new ResultBatch<>(errors.stream().map(fn).toList(), oks);
    }

    /**
     * Apply the supplied mapping function to the ok elements and produce a new {@code ResultBatch}.
     *
     * @param fn the mapping function applied to each ok value
     * @param <Z> the new ok element type
     * @return a new {@code ResultBatch} with unchanged errors and mapped oks
     */
    public <Z> @NonNull ResultBatch<Z> mapOks(@NonNull final Function<OK, Z> fn) {
        return new ResultBatch<>(errors, oks.stream().map(fn).toList());
    }

    /**
     * Turn this {@code ResultBatch} into a {@link Result}. If {@link #errors} is non-empty, return a
     * {@link Result.Err} containing the joined errors, dropping the oks.
     * Otherwise, return a {@link Result.Ok} containing the list of oks.
     *
     * @return {@code Result.ok(oks)} if there are no errors, or {@code Result.err(joined(errors))}
     */
    public @NonNull Result<List<OK>> fold() {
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
    public <Z> @NonNull Z reduce(@NonNull final BiFunction<List<AnyError>, List<OK>, Z> fn) {
        return fn.apply(errors, oks);
    }

    /**
     * Operate on the error and ok lists without producing a new value.
     *
     * @param fn the consumer receiving {@code (errors, oks)}
     */
    public void consume(@NonNull final BiConsumer<List<AnyError>, List<OK>> fn) {
        fn.accept(errors, oks);
    }

    /**
     * Return a new {@code ResultBatch} with all elements of {@code this} followed by all elements of {@code that}.
     *
     * @param that the batch to append, or {@code null} to return {@code this} unchanged
     * @return a combined {@code ResultBatch}
     */
    public @NonNull ResultBatch<OK> append(@Nullable final ResultBatch<OK> that) {
        if (that == null) return this;
        return new ResultBatch<>(
                Data.append(errors, that.errors),
                Data.append(oks, that.oks));
    }

    private record Acc<O>(ArrayList<AnyError> errors, ArrayList<O> oks) {
        Acc() { this(new ArrayList<>(), new ArrayList<>()); }
        void add(final Result<O> result) { result.consume(errors::add, oks::add); }
        Acc<O> merge(final Acc<O> other) {
            errors.addAll(other.errors);
            oks.addAll(other.oks);
            return this;
        }
        ResultBatch<O> finish() { return new ResultBatch<>(errors, oks); }
    }
}
