package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.javafn.utils.Expect;

import javax.annotation.Nonnull;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Helpers for bridging exception-throwing Java code into {@link Result}, {@link IntResult},
 * {@link LongResult}, {@link DoubleResult}, and {@link VoidResult} values.
 */
public class Try {

    /**
     * An interface similar to {@link Supplier} that declares that it throws an {@link Exception}.
     * We can't specify the type of exception that can be thrown, so we default to {@link Exception}.
     * We don't generalize further to {@link Throwable} since {@link Error}s indicate major failures
     * that should not normally be caught.
     *
     * @param <O> the type of data returned when an exception is not thrown
     */
    @FunctionalInterface public interface ThrowingSupplier<O> {
        /**
         * Produce a value or throw an exception.
         *
         * @return the supplied value
         * @throws Exception if producing the value fails
         */
        @Nullable O get() throws Exception;
    }

    /**
     * Primitive {@code int} specialization of {@link ThrowingSupplier}.
     */
    @FunctionalInterface public interface IntThrowingSupplier {
        /**
         * Produce an {@code int} value or throw an exception.
         *
         * @return the supplied {@code int}
         * @throws Exception if producing the value fails
         */
        int get() throws Exception;
    }

    /**
     * Primitive {@code long} specialization of {@link ThrowingSupplier}.
     */
    @FunctionalInterface public interface LongThrowingSupplier {
        /**
         * Produce a {@code long} value or throw an exception.
         *
         * @return the supplied {@code long}
         * @throws Exception if producing the value fails
         */
        long get() throws Exception;
    }

    /**
     * Primitive {@code double} specialization of {@link ThrowingSupplier}.
     */
    @FunctionalInterface public interface DoubleThrowingSupplier {
        /**
         * Produce a {@code double} value or throw an exception.
         *
         * @return the supplied {@code double}
         * @throws Exception if producing the value fails
         */
        double get() throws Exception;
    }

    /**
     * Function accepting an object and returning an {@code int} that may throw an {@link Exception}.
     *
     * @param <V> the input type
     */
    @FunctionalInterface public interface ToIntThrowingFunction<V> {
        /**
         * Map {@code v} to an {@code int} or throw an exception.
         *
         * @param v the input value
         * @return the mapped {@code int}
         * @throws Exception if mapping fails
         */
        int applyAsInt(@NonNull V v) throws Exception;
    }

    /**
     * Function accepting an object and returning a {@code long} that may throw an {@link Exception}.
     *
     * @param <V> the input type
     */
    @FunctionalInterface public interface ToLongThrowingFunction<V> {
        /**
         * Map {@code v} to a {@code long} or throw an exception.
         *
         * @param v the input value
         * @return the mapped {@code long}
         * @throws Exception if mapping fails
         */
        long applyAsLong(@NonNull V v) throws Exception;
    }

    /**
     * Function accepting an object and returning a {@code double} that may throw an {@link Exception}.
     *
     * @param <V> the input type
     */
    @FunctionalInterface public interface ToDoubleThrowingFunction<V> {
        /**
         * Map {@code v} to a {@code double} or throw an exception.
         *
         * @param v the input value
         * @return the mapped {@code double}
         * @throws Exception if mapping fails
         */
        double applyAsDouble(@NonNull V v) throws Exception;
    }

    /**
     * Function accepting an {@code int} and returning an object that may throw an {@link Exception}.
     *
     * @param <V> the return type
     */
    @FunctionalInterface public interface FromIntThrowingFunction<V> {
        /**
         * Map an {@code int} to a {@code V} or throw an exception.
         *
         * @param i the input {@code int}
         * @return the mapped value
         * @throws Exception if mapping fails
         */
        @Nullable V apply(int i) throws Exception;
    }

    /**
     * Function accepting a {@code long} and returning an object that may throw an {@link Exception}.
     *
     * @param <V> the return type
     */
    @FunctionalInterface public interface FromLongThrowingFunction<V> {
        /**
         * Map a {@code long} to a {@code V} or throw an exception.
         *
         * @param l the input {@code long}
         * @return the mapped value
         * @throws Exception if mapping fails
         */
        @Nullable V apply(long l) throws Exception;
    }

    /**
     * Function accepting a {@code double} and returning an object that may throw an {@link Exception}.
     *
     * @param <V> the return type
     */
    @FunctionalInterface public interface FromDoubleThrowingFunction<V> {
        /**
         * Map a {@code double} to a {@code V} or throw an exception.
         *
         * @param d the input {@code double}
         * @return the mapped value
         * @throws Exception if mapping fails
         */
        @Nullable V apply(double d) throws Exception;
    }

    /**
     * An interface similar to {@link Runnable} that declares that it throws an {@link Exception}.
     * We can't specify the type of exception that can be thrown, so we default to {@link Exception}.
     * We don't generalize further to {@link Throwable} since {@link Error}s indicate major failures
     * that should not normally be caught.
     */
    @FunctionalInterface public interface ThrowingRunnable {
        /**
         * Execute an action or throw an exception.
         *
         * @throws Exception if execution fails
         */
        void run() throws Exception;
    }

    /**
     * An interface similar to {@link Consumer} that declares that it throws an {@link Exception}.
     * We can't specify the type of exception that can be thrown, so we default to {@link Exception}.
     * We don't generalize further to {@link Throwable} since {@link Error}s indicate major failures
     * that should not normally be caught.
     *
     * @param <O> the type of data accepted by the consumer
     */
    @FunctionalInterface public interface ThrowingConsumer<O> {
        /**
         * Accept {@code o} or throw an exception.
         *
         * @param o the input value
         * @throws Exception if handling {@code o} fails
         */
        void accept(O o) throws Exception;
    }

    /**
     * An interface similar to {@link Function} that declares that it throws an {@link Exception}.
     * We can't specify the type of exception that can be thrown, so we default to {@link Exception}.
     * We don't generalize further to {@link Throwable} since {@link Error}s indicate major failures
     * that should not normally be caught.
     *
     * @param <T> the type of data mapped by the function
     * @param <U> the type of data returned by the function
     */
    @FunctionalInterface public interface ThrowingFunction<T, U> {
        /**
         * Map {@code t} to a {@code U} or throw an exception.
         *
         * @param t the input value
         * @return the mapped value
         * @throws Exception if mapping fails
         */
        U map(T t) throws Exception;
    }

    /**
     * Try to call the supplied supplier.  If an exception is thrown, return an Err, otherwise,
     * return the value that was obtained as an Ok.
     * <pre>{@code
     * final String num = "3.14159z";
     * final Result<Integer> res = Try.toGet(() -> Integer.parseInt(num, 10));
     * res.optErr().ifPresent(ex -> System.out.println(ex.except().getClass())); // prints NumberFormatException.class
     * }</pre>
     * Of course, the real value is using this within streams where you can't throw exceptions.
     * <pre>{@code
     * final String[] nums = ...;
     * final long errCount = Arrays.stream(nums)
     *     .map(num -> Try.toGet(() -> Integer.parseInt(num, 10)))
     *     .filter(Result::isErr)
     *     .count();
     * System.out.println("There are " + errCount + " bad numbers in the supplied array.");
     * }</pre>
     * @see #toMap(ThrowingFunction)
     * @param fn the supplier that produces an {@code O} and can throw an exception
     * @param <O> the success value type
     * @return {@link Result.Ok} with the supplied value, or {@link Result.Err} wrapping any thrown {@link Exception}
     */
    public static <O> @Nonnull Result<O> toGet(@Nonnull final ThrowingSupplier<O> fn) {
        final O o;
        try {
            o = fn.get();
        } catch (final Exception e) {
            return AnyError.fail(e);
        }
        return Result.ok(o);
    }

    /**
     * Try to call the supplied {@link IntThrowingSupplier}. If an exception is thrown, return an
     * {@link IntResult.Err}; otherwise return the supplied {@code int} as an {@link IntResult.Ok}.
     *
     * @param fn the supplier that produces an {@code int} and can throw an exception
     * @return {@link IntResult.Ok} with the supplied value, or {@link IntResult.Err} wrapping any thrown {@link Exception}
     */
    public static @Nonnull IntResult toGetInt(@Nonnull final IntThrowingSupplier fn) {
        final int i;
        try {
            i = fn.get();
        } catch (final Exception e) {
            return IntResult.err(e);
        }
        return IntResult.ok(i);
    }

    /**
     * Try to call the supplied {@link LongThrowingSupplier}. If an exception is thrown, return a
     * {@link LongResult.Err}; otherwise return the supplied {@code long} as a {@link LongResult.Ok}.
     *
     * @param fn the supplier that produces a {@code long} and can throw an exception
     * @return {@link LongResult.Ok} with the supplied value, or {@link LongResult.Err} wrapping any thrown {@link Exception}
     */
    public static @Nonnull LongResult toGetLong(@Nonnull final LongThrowingSupplier fn) {
        final long l;
        try {
            l = fn.get();
        } catch (final Exception e) {
            return LongResult.err(e);
        }
        return LongResult.ok(l);
    }

    /**
     * Try to call the supplied {@link DoubleThrowingSupplier}. If an exception is thrown, return a
     * {@link DoubleResult.Err}; otherwise return the supplied {@code double} as a {@link DoubleResult.Ok}.
     *
     * @param fn the supplier that produces a {@code double} and can throw an exception
     * @return {@link DoubleResult.Ok} with the supplied value, or {@link DoubleResult.Err} wrapping any thrown {@link Exception}
     */
    public static @Nonnull DoubleResult toGetDouble(@Nonnull final DoubleThrowingSupplier fn) {
        final double d;
        try {
            d = fn.get();
        } catch (final Exception e) {
            return DoubleResult.err(e);
        }
        return DoubleResult.ok(d);
    }

    /**
     * Try to call the supplied runnable. If an exception is thrown, return a {@link VoidResult.Err}; otherwise,
     * return {@link VoidResult#ok()}.
     * <pre>{@code
     * final OutputStream out = ...;
     * final VoidResult res = Try.to(() -> out.flush());
     * }</pre>
     * As with {@link #toGet(ThrowingSupplier)}, the real value is when this is used in streams.
     * <pre>{@code
     * final FileOutputStream[] openFiles = ...;
     * final long errCount = Arrays.stream(openFiles)
     *     .map(file -> Try.to(() -> file.close()))
     *     .filter(VoidResult::isErr)
     *     .count();
     * System.out.println(errCount + " files failed to close.");
     * }</pre>
     * @param fn the runnable that can throw an exception
     * @return {@link VoidResult#ok()}, or {@link VoidResult.Err} wrapping any thrown {@link Exception}
     */
    public static @Nonnull VoidResult to(@Nonnull final ThrowingRunnable fn) {
        try {
            fn.run();
        } catch (final Exception e) {
            return VoidResult.err(e);
        }
        return VoidResult.ok();
    }

    /**
     * Return a function that can be used as an argument to {@link Stream#map(Function)} which accepts the
     * map argument and passes it to a lambda that can throw an exception.
     * If an exception is thrown, return a {@link VoidResult.Err}; otherwise, {@link VoidResult#ok()} is returned.
     * <pre>{@code
     * final FileOutputStream[] openFiles = ...;
     * final long errCount = Arrays.stream(openFiles)
     *     .map(Try.toUse(file -> file.close()))
     *     .filter(VoidResult::isErr)
     *     .count();
     * System.out.println(errCount + " files failed to close.");
     * }</pre>
     * Compare this to {@link #to(ThrowingRunnable)},
     * which executes and returns a {@link VoidResult}; this method RETURNS A FUNCTION.
     * Its intended use is in a stream. Instead of passing a lambda that calls {@code Try.*},
     * this method generates the lambda.
     * Notice the similarity between
     * <pre>{@code
     *     .map(Try.toUse(foo -> foo.bar()))
     *     .map(foo -> Try.to(() -> foo.bar()))
     * }</pre>
     * This method is essentially syntactic sugar for {@link #to(ThrowingRunnable)}.
     *
     * @param fn the consumer that can throw an exception
     * @param <T> the input element type
     * @return a function mapping each {@code T} to a {@link VoidResult}
     */
    public static <T> @Nonnull Function<T, VoidResult> toUse(@Nonnull final ThrowingConsumer<T> fn) {
        return t -> {
            try {
                fn.accept(t);
            } catch (final Exception e) {
                return VoidResult.err(e);
            }
            return VoidResult.ok();
        };
    }

    /**
     * Return a function that can be used as an argument to {@link Stream#map(Function)} which accepts the
     * map argument and passes it to a lambda that can throw an exception.
     * If an exception is thrown, return a {@link Result.Err}.
     * Otherwise, the function's return value is wrapped in a {@link Result.Ok} and returned.
     * <pre>{@code
     * final String[] nums = ...;
     * final long errCount = Arrays.stream(nums)
     *     .map(Try.toMap(num -> Integer.parseInt(num, 10)))
     *     .filter(Result::isErr)
     *     .count();
     * System.out.println("There are " + errCount + " bad numbers in the supplied array.");
     * }</pre>
     * Compare this to {@link #toGet(ThrowingSupplier)}
     * which executes and returns a {@link Result}; this method RETURNS A FUNCTION.
     * Its intended use is in a stream. Instead of passing a lambda that calls {@code Try.*},
     * this method generates the lambda.
     * Notice the similarity between
     * <pre>{@code
     *     .map(Try.toMap(num -> Integer.parseInt(num, 10)))
     *     .map(num -> Try.toGet(() -> Integer.parseInt(num, 10)))
     * }</pre>
     * This method is essentially syntactic sugar for {@link #toGet(ThrowingSupplier)}.
     *
     * @param fn the mapping function that can throw an exception
     * @param <T> the input element type
     * @param <U> the mapped success value type
     * @return a function mapping each {@code T} to a {@code Result<U>}
     */
    public static <T, U> @Nonnull Function<T, Result<U>> toMap(@Nonnull final ThrowingFunction<T, U> fn) {
        return t -> {
            final U u;
            try {
                u = fn.map(t);
            } catch (final Exception e) {
                return AnyError.fail(e);
            }
            return Result.ok(u);
        };
    }

    /**
     * Return a function that applies {@code fn} to each input and wraps the result in an {@link IntResult},
     * catching any thrown {@link Exception} as an {@link IntResult.Err}.
     *
     * @param fn the throwing mapping function producing an {@code int}
     * @param <T> the input type
     * @return a function mapping {@code T} to {@link IntResult}
     */
    public static <T> @Nonnull Function<T, IntResult> toMapToInt(@Nonnull final ToIntThrowingFunction<T> fn) {
        return t -> {
            final int u;
            try {
                u = fn.applyAsInt(t);
            } catch (final Exception e) {
                return IntResult.err(e);
            }
            return IntResult.ok(u);
        };
    }

    /**
     * Return a function that applies {@code fn} to each input and wraps the result in a {@link LongResult},
     * catching any thrown {@link Exception} as a {@link LongResult.Err}.
     *
     * @param fn the throwing mapping function producing a {@code long}
     * @param <T> the input type
     * @return a function mapping {@code T} to {@link LongResult}
     */
    public static <T> @Nonnull Function<T, LongResult> toMapToLong(@Nonnull final ToLongThrowingFunction<T> fn) {
        return t -> {
            final long u;
            try {
                u = fn.applyAsLong(t);
            } catch (final Exception e) {
                return LongResult.err(e);
            }
            return LongResult.ok(u);
        };
    }

    /**
     * Return a function that applies {@code fn} to each input and wraps the result in a {@link DoubleResult},
     * catching any thrown {@link Exception} as a {@link DoubleResult.Err}.
     *
     * @param fn the throwing mapping function producing a {@code double}
     * @param <T> the input type
     * @return a function mapping {@code T} to {@link DoubleResult}
     */
    public static <T> @Nonnull Function<T, DoubleResult> toMapToDouble(@Nonnull final ToDoubleThrowingFunction<T> fn) {
        return t -> {
            final double u;
            try {
                u = fn.applyAsDouble(t);
            } catch (final Exception e) {
                return DoubleResult.err(e);
            }
            return DoubleResult.ok(u);
        };
    }

    /**
     * Return an {@link IntFunction} that applies {@code fn} to each {@code int} and wraps the result in a {@link Result},
     * catching any thrown {@link Exception} as a {@link Result.Err}.
     *
     * @param fn the throwing mapping function accepting an {@code int}
     * @param <T> the mapped success value type
     * @return an {@link IntFunction} producing {@code Result<T>}
     */
    public static <T> @Nonnull IntFunction<Result<T>> toMapFromInt(@Nonnull final FromIntThrowingFunction<T> fn) {
        return t -> {
            final T u;
            try {
                u = fn.apply(t);
            } catch (final Exception e) {
                return Result.err(e);
            }
            return Result.ok(u);
        };
    }

    /**
     * Return a {@link LongFunction} that applies {@code fn} to each {@code long} and wraps the result in a {@link Result},
     * catching any thrown {@link Exception} as a {@link Result.Err}.
     *
     * @param fn the throwing mapping function accepting a {@code long}
     * @param <T> the mapped success value type
     * @return a {@link LongFunction} producing {@code Result<T>}
     */
    public static <T> @Nonnull LongFunction<Result<T>> toMapFromLong(@Nonnull final FromLongThrowingFunction<T> fn) {
        return t -> {
            final T u;
            try {
                u = fn.apply(t);
            } catch (final Exception e) {
                return Result.err(e);
            }
            return Result.ok(u);
        };
    }

    /**
     * Return a {@link DoubleFunction} that applies {@code fn} to each {@code double} and wraps the result in a {@link Result},
     * catching any thrown {@link Exception} as a {@link Result.Err}.
     *
     * @param fn the throwing mapping function accepting a {@code double}
     * @param <T> the mapped success value type
     * @return a {@link DoubleFunction} producing {@code Result<T>}
     */
    public static <T> @Nonnull DoubleFunction<Result<T>> toMapFromDouble(@Nonnull final FromDoubleThrowingFunction<T> fn) {
        return t -> {
            final T u;
            try {
                u = fn.apply(t);
            } catch (final Exception e) {
                return Result.err(e);
            }
            return Result.ok(u);
        };
    }

    private Try() {Expect.staticConstructorNotCalled(Try.class);}
}
