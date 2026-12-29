package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Unchecked exception wrapper used when materializing a {@link Failure} into a {@link Throwable}
 * (via {@link Failure#exception()}, {@link Failure#exceptionOrNull()}, {@link Failure#toException()},
 * or {@link Failure#toRuntimeException()}).
 *
 * <p>When wrapping one or more real underlying {@link Exception}s, instances are constructed with
 * {@code writableStackTrace = false} so stack traces point exclusively to the real failure origins
 * rather than the reporting or conversion call site. When materializing a {@link Failure} that
 * contains no underlying exception, a normal stack trace is captured at the throw/conversion site.</p>
 */
public final class FailureException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final Failure failure;

	/**
	 * Construct a stack-traced {@code FailureException} for a {@link Failure} that carries
	 * no underlying {@link Exception}. The stack trace captures the conversion/throw site.
	 */
	public FailureException(@NonNull final Failure _failure) {
		super(Objects.requireNonNull(_failure, "failure must not be null").message());
		failure = _failure;
	}

	private FailureException(
			@NonNull final String message,
			@NonNull final Failure _failure,
			@Nullable final Throwable cause,
			final boolean writableStackTrace) {
		super(
				Objects.requireNonNull(message, "message must not be null"),
				cause,
				true,
				writableStackTrace);
		failure = Objects.requireNonNull(_failure, "failure must not be null");
	}

	static @NonNull FailureException stackless(@NonNull final String message, @NonNull final Failure failure) {
		return new FailureException(message, failure, null, false);
	}

	static @NonNull FailureException stackless(
			@NonNull final String message,
			@NonNull final Failure failure,
			@NonNull final Throwable cause) {
		return new FailureException(message, failure, Objects.requireNonNull(cause, "cause must not be null"), false);
	}

	/**
	 * Return the {@link Failure} associated with this exception.
	 */
	public @NonNull Failure failure() {
		return failure;
	}

	/* ── Package-private materialization helpers ────────────────────────────────── */

	private record ContextualException(
			@NonNull List<String> context,
			@NonNull Failure node,
			@NonNull Exception exception) {
		@NonNull Exception toWrappedException() {
			if (context.isEmpty()) {
				return exception;
			}
			return stackless(String.join(": ", context), node, exception);
		}
	}

	private static void collectContextualExceptions(
			@NonNull final Failure node,
			@NonNull final List<String> currentContext,
			@Nullable final Failure contextRoot,
			@NonNull final List<ContextualException> out) {
		if (node instanceof Failure.LeafFailure leaf) {
			leaf.ownException().ifPresent(ex ->
					out.add(new ContextualException(
							List.copyOf(currentContext),
							contextRoot != null ? contextRoot : leaf,
							ex)));
		} else if (node instanceof Failure.ContextualFailure ctx) {
			final List<String> nextContext = new ArrayList<>(currentContext.size() + 1);
			nextContext.addAll(currentContext);
			nextContext.add(ctx.context());
			collectContextualExceptions(ctx.failure(), nextContext, contextRoot != null ? contextRoot : ctx, out);
		} else if (node instanceof Failure.FailureSet set) {
			for (final Failure child : set.counts().keySet()) {
				collectContextualExceptions(child, currentContext, contextRoot, out);
			}
		}
	}

	/**
	 * Materialize real underlying {@link Exception}(s) for observation/logging:
	 * <ul>
	 *     <li>0 real exceptions: {@code null}.</li>
	 *     <li>1 real exception: that exact {@link Exception}, unwrapped (context is already
	 *         in {@link Failure#message()}).</li>
	 *     <li>2+ distinct real exceptions: a stackless {@link FailureException} whose
	 *         {@code cause} is the first real exception and whose remaining distinct real
	 *         exceptions are attached via {@link Throwable#addSuppressed(Throwable)}.</li>
	 * </ul>
	 */
	static @Nullable Exception materializeForObservation(@NonNull final Failure root) {
		final List<String> outerContext = new ArrayList<>();
		Failure target = root;
		while (target instanceof Failure.ContextualFailure ctx) {
			outerContext.add(ctx.context());
			target = ctx.failure();
		}

		final List<ContextualException> relative = new ArrayList<>();
		collectContextualExceptions(target, List.of(), null, relative);

		if (relative.isEmpty()) {
			return null;
		}

		if (relative.size() == 1) {
			return relative.get(0).exception();
		}

		final String header = outerContext.isEmpty()
				? relative.size() + " exceptions occurred"
				: String.join(": ", outerContext) + " (" + relative.size() + " exceptions)";
		final FailureException aggregate = stackless(header, root, relative.get(0).toWrappedException());
		for (int i = 1; i < relative.size(); i++) {
			aggregate.addSuppressed(relative.get(i).toWrappedException());
		}
		return aggregate;
	}

	static @NonNull Exception materializeForThrow(@NonNull final Failure root) {
		final List<String> outerContext = new ArrayList<>();
		Failure target = root;
		while (target instanceof Failure.ContextualFailure ctx) {
			outerContext.add(ctx.context());
			target = ctx.failure();
		}

		if (target instanceof Failure.LeafFailure leaf) {
			final Optional<Exception> own = leaf.ownException();
			if (own.isEmpty()) {
				return new FailureException(root);
			}
			if (outerContext.isEmpty()) {
				return own.get();
			}
			return stackless(String.join(": ", outerContext), root, own.get());
		}

		final List<ContextualException> relative = new ArrayList<>();
		collectContextualExceptions(target, List.of(), null, relative);

		if (relative.isEmpty()) {
			return new FailureException(root);
		}

		final FailureException aggregate = stackless(root.message(), root, relative.get(0).toWrappedException());
		for (int i = 1; i < relative.size(); i++) {
			aggregate.addSuppressed(relative.get(i).toWrappedException());
		}
		return aggregate;
	}
}
