package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import org.javafn.utils.Expect;

import java.util.ArrayList;
import java.util.List;

/**
 * Accumulates multiple heterogeneous {@link AnyResult} values, collecting all errors if any fail,
 * and hands back a type-safe {@link AllOk} token if every registered result succeeded.
 * <pre>{@code
 * final ResultFold fold = ResultFold.create();
 * final Slot<String> name = fold.add(parseName(input));
 * final IntSlot port = fold.add(parsePort(input));
 * fold.add(validateConfig(input));
 * return fold.finish().map(ok -> new Config(ok.get(name), ok.get(port)));
 * }</pre>
 * Primitive {@link IntResult}, {@link LongResult}, and {@link DoubleResult} values are stored in
 * unboxed {@link IntSlot}, {@link LongSlot}, and {@link DoubleSlot} handles.
 */
public final class ResultFold {

    private AnyError firstError = null;
    private List<AnyError> errors = null;
    private boolean sealed = false;

    private ResultFold() {}

    /**
     * Create a new open {@code ResultFold} accumulator.
     *
     * @return a new {@code ResultFold}
     */
    public static @NonNull ResultFold create() {
        return new ResultFold();
    }

    private void checkOpen() {
        if (sealed) {
            throw new IllegalStateException("ResultFold has already been finalized and cannot accept more results");
        }
    }

    private void recordError(@NonNull final AnyError err) {
        if (firstError == null) {
            firstError = err;
        } else {
            if (errors == null) {
                errors = new ArrayList<>();
                errors.add(firstError);
            }
            errors.add(err);
        }
    }

    /**
     * Register a {@link Result} with this fold and return a typed {@link Slot} handle for reading its
     * value once {@link #finish()} succeeds.
     *
     * @param result the result to register
     * @param <T> the success value type
     * @return a {@link Slot} belonging to this fold
     * @throws IllegalStateException if {@link #finish()} has already been called
     */
    public <T> @NonNull Slot<T> add(@NonNull final Result<? extends T> result) {
        checkOpen();
        if (result instanceof Result.Ok<? extends T> ok) {
            return new Slot<>(this, ok.value());
        } else if (result instanceof Result.Err<?> err) {
            recordError(err.value());
            return new Slot<>(this, null);
        } else {
            throw Expect.exhaustiveMatchOnSealedType(Result.class);
        }
    }

    /**
     * Register an {@link IntResult} with this fold and return an unboxed {@link IntSlot} handle.
     *
     * @param result the result to register
     * @return an {@link IntSlot} belonging to this fold
     * @throws IllegalStateException if {@link #finish()} has already been called
     */
    public @NonNull IntSlot add(@NonNull final IntResult result) {
        checkOpen();
        if (result instanceof IntResult.Ok ok) {
            return new IntSlot(this, ok.value());
        } else if (result instanceof IntResult.Err err) {
            recordError(err.value());
            return new IntSlot(this, 0);
        } else {
            throw Expect.exhaustiveMatchOnSealedType(IntResult.class);
        }
    }

    /**
     * Register a {@link LongResult} with this fold and return an unboxed {@link LongSlot} handle.
     *
     * @param result the result to register
     * @return a {@link LongSlot} belonging to this fold
     * @throws IllegalStateException if {@link #finish()} has already been called
     */
    public @NonNull LongSlot add(@NonNull final LongResult result) {
        checkOpen();
        if (result instanceof LongResult.Ok ok) {
            return new LongSlot(this, ok.value());
        } else if (result instanceof LongResult.Err err) {
            recordError(err.value());
            return new LongSlot(this, 0L);
        } else {
            throw Expect.exhaustiveMatchOnSealedType(LongResult.class);
        }
    }

    /**
     * Register a {@link DoubleResult} with this fold and return an unboxed {@link DoubleSlot} handle.
     *
     * @param result the result to register
     * @return a {@link DoubleSlot} belonging to this fold
     * @throws IllegalStateException if {@link #finish()} has already been called
     */
    public @NonNull DoubleSlot add(@NonNull final DoubleResult result) {
        checkOpen();
        if (result instanceof DoubleResult.Ok ok) {
            return new DoubleSlot(this, ok.value());
        } else if (result instanceof DoubleResult.Err err) {
            recordError(err.value());
            return new DoubleSlot(this, 0.0);
        } else {
            throw Expect.exhaustiveMatchOnSealedType(DoubleResult.class);
        }
    }

    /**
     * Register a {@link VoidResult} with this fold, recording its error if it failed.
     *
     * @param result the result to register
     * @throws IllegalStateException if {@link #finish()} has already been called
     */
    public void add(@NonNull final VoidResult result) {
        checkOpen();
        if (result instanceof VoidResult.Err err) {
            recordError(err.value());
        } else if (!(result instanceof VoidResult.Ok)) {
            throw Expect.exhaustiveMatchOnSealedType(VoidResult.class);
        }
    }

    /**
     * Seal this fold so no further results can be added, and return either {@link Result.Ok}
     * containing an {@link AllOk} proof token if every registered result succeeded, or
     * {@link Result.Err} containing the single error (or {@link AnyError#joined(java.util.Collection)} of all errors).
     *
     * @return {@code Result.ok(AllOk)} if all added results were ok, otherwise {@code Result.err(...)}
     */
    public @NonNull Result<AllOk> finish() {
        sealed = true;
        if (firstError == null) {
            return Result.ok(new AllOk(this));
        }
        if (errors == null) {
            return Result.err(firstError);
        }
        return Result.err(AnyError.joined(List.copyOf(errors)));
    }

    /**
     * Proof token returned by {@link ResultFold#finish()} when every registered result succeeded.
     * Only through this token can values stored in {@link Slot}, {@link IntSlot}, {@link LongSlot},
     * and {@link DoubleSlot} handles be read.
     */
    public static final class AllOk {
        private final ResultFold owner;

        private AllOk(@NonNull final ResultFold _owner) {
            owner = _owner;
        }

        private void verifyOwner(@NonNull final ResultFold slotOwner) {
            if (slotOwner != owner) {
                throw new IllegalArgumentException("Slot does not belong to this ResultFold");
            }
        }

        /**
         * Retrieve the non-null value stored in the given {@link Slot}.
         *
         * @param slot a slot obtained from this fold's {@link ResultFold#add(Result)}
         * @param <T> the value type
         * @return the unwrapped {@code Ok} value
         * @throws IllegalArgumentException if {@code slot} belongs to a different {@link ResultFold}
         */
        public <T> @NonNull T get(@NonNull final Slot<T> slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }

        /**
         * Retrieve the unboxed {@code int} stored in the given {@link IntSlot}.
         *
         * @param slot a slot obtained from this fold's {@link ResultFold#add(IntResult)}
         * @return the unwrapped {@code Ok} value
         * @throws IllegalArgumentException if {@code slot} belongs to a different {@link ResultFold}
         */
        public int get(@NonNull final IntSlot slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }

        /**
         * Retrieve the unboxed {@code long} stored in the given {@link LongSlot}.
         *
         * @param slot a slot obtained from this fold's {@link ResultFold#add(LongResult)}
         * @return the unwrapped {@code Ok} value
         * @throws IllegalArgumentException if {@code slot} belongs to a different {@link ResultFold}
         */
        public long get(@NonNull final LongSlot slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }

        /**
         * Retrieve the unboxed {@code double} stored in the given {@link DoubleSlot}.
         *
         * @param slot a slot obtained from this fold's {@link ResultFold#add(DoubleResult)}
         * @return the unwrapped {@code Ok} value
         * @throws IllegalArgumentException if {@code slot} belongs to a different {@link ResultFold}
         */
        public double get(@NonNull final DoubleSlot slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }
    }

    /**
     * Opaque handle for an object value registered with a {@link ResultFold}, readable via {@link AllOk#get(Slot)}.
     *
     * @param <T> the value type
     */
    public static final class Slot<T> {
        private final ResultFold owner;
        private final T value;

        private Slot(@NonNull final ResultFold _owner, final T _value) {
            owner = _owner;
            value = _value;
        }
    }

    /**
     * Opaque handle for an unboxed {@code int} value registered with a {@link ResultFold}, readable via {@link AllOk#get(IntSlot)}.
     */
    public static final class IntSlot {
        private final ResultFold owner;
        private final int value;

        private IntSlot(@NonNull final ResultFold _owner, final int _value) {
            owner = _owner;
            value = _value;
        }
    }

    /**
     * Opaque handle for an unboxed {@code long} value registered with a {@link ResultFold}, readable via {@link AllOk#get(LongSlot)}.
     */
    public static final class LongSlot {
        private final ResultFold owner;
        private final long value;

        private LongSlot(@NonNull final ResultFold _owner, final long _value) {
            owner = _owner;
            value = _value;
        }
    }

    /**
     * Opaque handle for an unboxed {@code double} value registered with a {@link ResultFold}, readable via {@link AllOk#get(DoubleSlot)}.
     */
    public static final class DoubleSlot {
        private final ResultFold owner;
        private final double value;

        private DoubleSlot(@NonNull final ResultFold _owner, final double _value) {
            owner = _owner;
            value = _value;
        }
    }
}
