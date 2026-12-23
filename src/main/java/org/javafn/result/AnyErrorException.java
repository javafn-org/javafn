package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Unchecked exception wrapper used when materializing an {@link AnyError} into a {@link Throwable}
 * (via {@link AnyError#exception()}, {@link AnyError#toException()}, or {@link AnyError#toRuntimeException()}).
 *
 * <p>When wrapping one or more real underlying {@link Exception}s, instances are constructed with
 * {@code writableStackTrace = false} so stack traces point exclusively to the real failure origins
 * rather than the reporting or conversion call site. When materializing an {@link AnyError} that
 * contains no underlying exception, a normal stack trace is captured at the throw/conversion site.</p>
 */
public final class AnyErrorException extends RuntimeException {

	private final AnyError error;

	/**
	 * Construct a stack-traced {@code AnyErrorException} for an {@link AnyError} that carries
	 * no underlying {@link Exception}. The stack trace captures the conversion/throw site.
	 */
	public AnyErrorException(@NonNull final AnyError _error) {
		super(Objects.requireNonNull(_error, "error must not be null").message());
		error = _error;
	}

	private AnyErrorException(
			@NonNull final String message,
			@NonNull final AnyError _error,
			@Nullable final Throwable cause,
			final boolean writableStackTrace) {
		super(
				Objects.requireNonNull(message, "message must not be null"),
				cause,
				true,
				writableStackTrace);
		error = Objects.requireNonNull(_error, "error must not be null");
	}

	static @NonNull AnyErrorException stackless(@NonNull final String message, @NonNull final AnyError error) {
		return new AnyErrorException(message, error, null, false);
	}

	static @NonNull AnyErrorException stackless(
			@NonNull final String message,
			@NonNull final AnyError error,
			@NonNull final Throwable cause) {
		return new AnyErrorException(message, error, Objects.requireNonNull(cause, "cause must not be null"), false);
	}

	/**
	 * Return the {@link AnyError} associated with this exception.
	 */
	public @NonNull AnyError error() {
		return error;
	}

	/* ── Package-private materialization helpers ────────────────────────────────── */

	private record ContextualException(
			@NonNull List<String> context,
			@NonNull AnyError node,
			@NonNull Exception exception) {
		@NonNull Exception toWrappedException() {
			if (context.isEmpty()) {
				return exception;
			}
			return stackless(String.join(": ", context), node, exception);
		}
	}

	private static void collectContextualExceptions(
			@NonNull final AnyError node,
			@NonNull final List<String> currentContext,
			@Nullable final AnyError contextRoot,
			@NonNull final List<ContextualException> out) {
		if (node instanceof AnyError.LeafError leaf) {
			leaf.ownException().ifPresent(ex ->
					out.add(new ContextualException(
							List.copyOf(currentContext),
							contextRoot != null ? contextRoot : leaf,
							ex)));
		} else if (node instanceof AnyError.ErrorWithContext ctx) {
			final List<String> nextContext = new ArrayList<>(currentContext.size() + 1);
			nextContext.addAll(currentContext);
			nextContext.add(ctx.context());
			collectContextualExceptions(ctx.err(), nextContext, contextRoot != null ? contextRoot : ctx, out);
		} else if (node instanceof AnyError.ErrorList list) {
			for (final AnyError child : list.errors()) {
				collectContextualExceptions(child, currentContext, contextRoot, out);
			}
		}
	}

	static @NonNull Optional<Exception> materializeForObservation(@NonNull final AnyError root) {
		final List<String> outerContext = new ArrayList<>();
		AnyError target = root;
		while (target instanceof AnyError.ErrorWithContext ctx) {
			outerContext.add(ctx.context());
			target = ctx.err();
		}

		final List<ContextualException> relative = new ArrayList<>();
		collectContextualExceptions(target, List.of(), null, relative);

		if (relative.isEmpty()) {
			return Optional.empty();
		}

		if (relative.size() == 1) {
			final ContextualException sole = relative.get(0);
			final List<String> fullContext = new ArrayList<>(outerContext.size() + sole.context().size());
			fullContext.addAll(outerContext);
			fullContext.addAll(sole.context());
			if (fullContext.isEmpty()) {
				return Optional.of(sole.exception());
			}
			final AnyError errNode = outerContext.isEmpty() ? sole.node() : root;
			return Optional.of(stackless(String.join(": ", fullContext), errNode, sole.exception()));
		}

		final String header = outerContext.isEmpty()
				? relative.size() + " exceptions occurred"
				: String.join(": ", outerContext) + " (" + relative.size() + " exceptions)";
		final AnyErrorException aggregate = stackless(header, root);
		for (final ContextualException ce : relative) {
			aggregate.addSuppressed(ce.toWrappedException());
		}
		return Optional.of(aggregate);
	}

	static @NonNull Exception materializeForThrow(@NonNull final AnyError root) {
		final List<String> outerContext = new ArrayList<>();
		AnyError target = root;
		while (target instanceof AnyError.ErrorWithContext ctx) {
			outerContext.add(ctx.context());
			target = ctx.err();
		}

		if (target instanceof AnyError.LeafError leaf) {
			final Optional<Exception> own = leaf.ownException();
			if (own.isEmpty()) {
				return new AnyErrorException(root);
			}
			if (outerContext.isEmpty()) {
				return own.get();
			}
			return stackless(String.join(": ", outerContext), root, own.get());
		}

		final List<ContextualException> relative = new ArrayList<>();
		collectContextualExceptions(target, List.of(), null, relative);

		if (relative.isEmpty()) {
			return new AnyErrorException(root);
		}

		final AnyErrorException aggregate = stackless(root.message(), root);
		for (final ContextualException ce : relative) {
			aggregate.addSuppressed(ce.toWrappedException());
		}
		return aggregate;
	}
}
