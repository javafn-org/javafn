package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import org.javafn.utils.Expect;

import java.util.ArrayList;
import java.util.List;

public final class ResultFold {

    private AnyError firstError = null;
    private List<AnyError> errors = null;
    private boolean sealed = false;

    private ResultFold() {}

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

    public void add(@NonNull final VoidResult result) {
        checkOpen();
        if (result instanceof VoidResult.Err err) {
            recordError(err.value());
        } else if (!(result instanceof VoidResult.Ok)) {
            throw Expect.exhaustiveMatchOnSealedType(VoidResult.class);
        }
    }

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

        public <T> @NonNull T get(@NonNull final Slot<T> slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }

        public int get(@NonNull final IntSlot slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }

        public long get(@NonNull final LongSlot slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }

        public double get(@NonNull final DoubleSlot slot) {
            verifyOwner(slot.owner);
            return slot.value;
        }
    }

    public static final class Slot<T> {
        private final ResultFold owner;
        private final T value;

        private Slot(@NonNull final ResultFold _owner, final T _value) {
            owner = _owner;
            value = _value;
        }
    }

    public static final class IntSlot {
        private final ResultFold owner;
        private final int value;

        private IntSlot(@NonNull final ResultFold _owner, final int _value) {
            owner = _owner;
            value = _value;
        }
    }

    public static final class LongSlot {
        private final ResultFold owner;
        private final long value;

        private LongSlot(@NonNull final ResultFold _owner, final long _value) {
            owner = _owner;
            value = _value;
        }
    }

    public static final class DoubleSlot {
        private final ResultFold owner;
        private final double value;

        private DoubleSlot(@NonNull final ResultFold _owner, final double _value) {
            owner = _owner;
            value = _value;
        }
    }
}
