package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.intellij.lang.annotations.PrintFormat;
import org.javafn.utils.Data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collector;
import java.util.stream.Stream;

import static org.javafn.result.Result.err;

/**
 * A sealed, tree-structured error type used by {@link Result} and its primitive/void counterparts
 * to represent and compose errors from multiple sources (messages, exceptions, enums, and
 * domain-specific {@link CustomError} leaves).
 *
 * <p>Branch structure ({@link ErrorWithContext} and {@link ErrorList}) is owned exclusively by
 * {@code AnyError} so tree rendering, traversal, and exception materialization behave uniformly.
 * Custom domain errors may extend {@link CustomError} as leaves.</p>
 */
public sealed interface AnyError
		permits AnyError.ErrorWithContext,
				AnyError.ErrorList,
				AnyError.LeafError {

	/* ── Formatting / Rendering ─────────────────────────────────────────────────── */

	/**
	 * Return a concise, human-readable formatted message for this error tree.
	 * Stack traces are never embedded here; use {@link #exception()} to inspect or log
	 * any underlying {@link Exception}(s).
	 */
	@NonNull String message();

    /**
     * Render this error tree using custom {@link FormatOptions}.
     */
    default @NonNull String format(@NonNull final FormatOptions options) {
        Objects.requireNonNull(options, "options must not be null");
        return formatError(this, options);
    }

	/* ── Composition (Tree Building) ────────────────────────────────────────────── */

	/**
	 * Return a new {@link ErrorWithContext} wrapping this error with added context.
	 * When wrapping a leaf, renders inline as {@code "<context>: <message>"}.
	 * When wrapping an {@link ErrorList}, renders as a header line followed by indented bulleted children.
	 */
	default @NonNull ErrorWithContext withContext(@NonNull @PrintFormat final String message, final Object... args) {
		return new ErrorWithContext(formatMessage(message, args), this);
	}

	/**
	 * Combine this error and {@code that} into an {@link ErrorList}, flattening adjacent peer
	 * {@link ErrorList} instances.
	 *
	 * @deprecated Binary flattening join erases boundary structure. Prefer {@link #joined(AnyError...)},
	 *             {@link #joined(Collection)}, {@link #joining()}, {@link ResultBatch}, or {@link ResultFold}.
	 */
	@Deprecated(forRemoval = true)
	default @NonNull AnyError join(@Nullable final AnyError that) {
		if (that == null) return this;
		if (that instanceof ErrorList el) {
			return new ErrorList(Data.append(List.<AnyError>of(this), el.errors()));
		}
		return new ErrorList(List.of(this, that));
	}

	/* ── Tree Traversal & Typed Inspection ──────────────────────────────────────── */

	/**
	 * Pre-order stream of all nodes in this error tree (including this node).
	 */
	@NonNull Stream<AnyError> walk();

	/**
	 * Pre-order stream of all {@link LeafError} nodes in this error tree.
	 */
	default @NonNull Stream<LeafError> leaves() {
		return walk().filter(LeafError.class::isInstance).map(LeafError.class::cast);
	}

	/**
	 * Find all nodes in this error tree matching the given {@code AnyError} subtype.
	 */
	default <T extends AnyError> @NonNull Stream<T> findAll(@NonNull final Class<T> type) {
		Objects.requireNonNull(type, "type must not be null");
		return walk().filter(type::isInstance).map(type::cast);
	}

	/**
	 * Find the first node in this error tree matching the given {@code AnyError} subtype.
	 */
	default <T extends AnyError> @NonNull Optional<T> findFirst(@NonNull final Class<T> type) {
		return findAll(type).findFirst();
	}

	/**
	 * Return a stream of all real {@link Exception}s carried by leaves in this error tree.
	 */
	default @NonNull Stream<Exception> exceptions() {
		return leaves().flatMap(leaf -> leaf.ownException().stream());
	}

	/**
	 * Find the first real {@link Exception} of the given type carried anywhere in this error tree.
	 */
	default <E extends Exception> @NonNull Optional<E> findException(@NonNull final Class<E> type) {
		Objects.requireNonNull(type, "type must not be null");
		return exceptions().filter(type::isInstance).map(type::cast).findFirst();
	}

	/**
	 * Find all enum error values of the given enum type carried anywhere in this error tree.
	 */
	default <E extends Enum<E>> @NonNull Stream<E> findEnums(@NonNull final Class<E> enumType) {
		Objects.requireNonNull(enumType, "enumType must not be null");
		return leaves()
				.filter(EnumError.class::isInstance)
				.map(e -> ((EnumError<?>) e).error())
				.filter(enumType::isInstance)
				.map(enumType::cast);
	}

	/**
	 * Find the first enum error value of the given enum type carried anywhere in this error tree.
	 */
	default <E extends Enum<E>> @NonNull Optional<E> findEnum(@NonNull final Class<E> enumType) {
		return findEnums(enumType).findFirst();
	}

	/* ── Exception Inspection & Materialization ─────────────────────────────────── */

	/**
	 * Return a {@link Throwable}/{@link Exception} representing the real {@link Exception}(s)
	 * carried by this error tree, or {@link Optional#empty()} if no real exception exists.
	 * Never fabricates a synthetic exception when none occurred.
	 *
	 * <p>Intended for logging and observation, e.g.:
	 * {@code logger.error(err.message(), err.exception().orElse(null));}</p>
	 *
	 * <ul>
	 *     <li>0 exceptions: returns {@link Optional#empty()}.</li>
	 *     <li>1 exception without context: returns that exception unwrapped.</li>
	 *     <li>1 exception with context: returns a stackless {@link AnyErrorException} carrying the
	 *         context chain as message and the real exception as {@code cause}.</li>
	 *     <li>2+ exceptions: returns a stackless {@link AnyErrorException} with {@code cause = null}
	 *         and every exception (wrapped in its relative context if present) attached via
	 *         {@link Throwable#addSuppressed(Throwable)}.</li>
	 * </ul>
	 */
	default @NonNull Optional<Exception> exception() {
		return AnyErrorException.materializeForObservation(this);
	}

	/**
	 * Convert this error tree into an {@link Exception} suitable for throwing at non-{@link Result}
	 * boundaries.
	 *
	 * <ul>
	 *     <li>0 exceptions: returns a stack-traced {@link AnyErrorException} capturing the throw/conversion site.</li>
	 *     <li>Bare {@link ExceptionError}: returns the wrapped exception directly.</li>
	 *     <li>Context chain over a single exception: returns a stackless {@link AnyErrorException}
	 *         with the context chain as message and the real exception as {@code cause}.</li>
	 *     <li>{@link ErrorList} (with or without outer context) containing 1+ exceptions: returns a
	 *         stackless {@link AnyErrorException} with {@link #message()}, {@code cause = null}, and each
	 *         real exception (wrapped in its relative context if present) attached as {@code Suppressed}.</li>
	 * </ul>
	 */
	default @NonNull Exception toException() {
		return AnyErrorException.materializeForThrow(this);
	}


	/**
	 * Same as {@link #toException()}, guaranteeing a {@link RuntimeException}.
	 * If {@link #toException()} returns a checked exception, it is wrapped in a stackless
	 * {@link AnyErrorException} with the checked exception as {@code cause}.
	 */
	default @NonNull RuntimeException toRuntimeException() {
		final Exception ex = toException();
		if (ex instanceof RuntimeException re) {
			return re;
		}
		return AnyErrorException.stackless(message(), this, ex);
    }

	/**
	 * @deprecated Use {@link #exception()} to inspect for real exception(s) without fabricating one,
	 *             or {@link #toException()} to explicitly convert this error into a throwable.
	 */
	@Deprecated(forRemoval = true)
	default @NonNull Exception except() {
		return toException();
    }

    /**
     * @deprecated Use {@link #exception()} to inspect for real exception(s) without fabricating one,
     *             or {@link #toRuntimeException()} to explicitly convert this error into an unchecked exception.
     */
    @Deprecated(forRemoval = true)
    default @NonNull RuntimeException exceptUnchecked() {
        return toRuntimeException();
    }

	/* ── Result Interop ─────────────────────────────────────────────────────────── */

	/** Turn this AnyError into an Err Result. */
	default <T> @NonNull Result.Err<T> fail() { return Result.err(this); }
	default @NonNull IntResult.Err failInt() { return IntResult.err(this); }
	default @NonNull LongResult.Err failLong() { return LongResult.err(this); }
	default @NonNull DoubleResult.Err failDouble() { return DoubleResult.err(this); }
	default @NonNull VoidResult.Err failVoid() { return VoidResult.err(this); }

	/* ── Static Factories & Collectors ──────────────────────────────────────────── */

	/**
	 * @deprecated Use {@link ResultFold} to fold heterogeneous results while preserving typed values,
	 * or {@link VoidResult#batch()} + {@link VoidResultBatch#fold()} for a stream of {@link VoidResult}s.
	 */
	@Deprecated(forRemoval = true)
	static @NonNull VoidResult fold(@NonNull final AnyResult<?, ?>... results) {
		return fold(Arrays.asList(results));
	}

	/**
	 * @deprecated Use {@link ResultFold} to fold heterogeneous results while preserving typed values,
	 * or {@link VoidResult#batch()} + {@link VoidResultBatch#fold()} for a stream of {@link VoidResult}s.
	 */
	@Deprecated(forRemoval = true)
	static @NonNull VoidResult fold(@NonNull final Collection<AnyResult<?, ?>> results) {
		return results.stream()
				.<AnyError>mapMulti((r, toKeep) -> {
					if (r instanceof AnyErrVariant e) toKeep.accept(e.value());
				})
				.collect(joining())
				.<VoidResult>map(VoidResult::err)
				.orElseGet(VoidResult::ok);
	}

	/**
	 * Create a failed {@link Result} wrapping a formatted {@link StringError}.
	 *
	 * @param errorMessage a {@link String#formatted(Object...)} format string
	 * @param args optional format arguments
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <O> @NonNull Result<O> fail(@NonNull @PrintFormat final String errorMessage, final Object... args) {
		return err(from(errorMessage, args));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link ErrorList} of string error messages.
	 *
	 * @param errorMessages the list of error messages
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <O> @NonNull Result<O> fail(@NonNull final List<String> errorMessages) {
		return err(from(errorMessages));
	}

    /**
     * Create a failed {@link Result} wrapping an {@link ExceptionError}.
     *
     * @param e the exception to wrap
     * @param <O> the success value type of the returned {@link Result}
     * @return a failed {@link Result}
     */
	static <O> @NonNull Result<O> fail(@NonNull final Exception e) {
		return err(from(e));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link ExceptionError} with a formatted context message.
	 *
	 * @param e the exception to wrap
	 * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
	 * @param args optional format arguments
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <O> @NonNull Result<O> fail(
			@NonNull final Exception e,
			@NonNull @PrintFormat final String contextFormat,
			final Object... args) {
		return err(from(e, contextFormat, args));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link EnumError}.
	 *
	 * @param e the enum constant representing the error
	 * @param <E> the enum type
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <E extends Enum<E>, O> @NonNull Result<O> fail(@NonNull final E e) {
		return err(from(e));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link EnumError} with a formatted context message.
	 *
	 * @param e the enum constant representing the error
	 * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
	 * @param args optional format arguments
	 * @param <E> the enum type
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <E extends Enum<E>, O> @NonNull Result<O> fail(
			@NonNull final E e,
			@NonNull @PrintFormat final String contextFormat,
			final Object... args) {
		return err(from(e, contextFormat, args));
	}

	/**
	 * Create a {@link StringError} from a message (and optional format arguments).
	 *
	 * @param errorMessage a {@link String#formatted(Object...)} format string
	 * @param args optional format arguments
	 * @return a new {@link StringError}
	 */
	static @NonNull StringError from(@NonNull @PrintFormat final String errorMessage, final Object... args) {
		return new StringError(errorMessage, args);
	}

	/**
	 * Create an {@link ErrorList} from a list of string error messages.
	 *
	 * @param errorMessages the list of error messages
	 * @return a new {@link ErrorList}
	 */
	static @NonNull AnyError from(@NonNull final List<String> errorMessages) {
		return joined(errorMessages.stream().map(AnyError::from).toList());
	}

	/**
	 * Create an {@link ExceptionError} from an exception.
	 *
	 * @param e the exception to wrap
	 * @return a new {@link ExceptionError}
	 */
	static @NonNull ExceptionError from(@NonNull final Exception e) {
		return new ExceptionError(e);
	}

	/**
	 * Create an {@link ErrorWithContext} wrapping an {@link ExceptionError} with a formatted context message.
	 *
	 * @param e the exception to wrap
	 * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
	 * @param args optional format arguments
	 * @return a new {@link ErrorWithContext} wrapping {@code e}
	 */
	static @NonNull ErrorWithContext from(
			@NonNull final Exception e,
			@NonNull @PrintFormat final String contextFormat,
			final Object... args) {
		return new ExceptionError(e).withContext(contextFormat, args);
	}

	/**
	 * Create an {@link EnumError} from an enum constant.
	 *
	 * @param e the enum constant representing the error
	 * @param <E> the enum type
	 * @return a new {@link EnumError}
	 */
	static <E extends Enum<E>> @NonNull EnumError<E> from(@NonNull final E e) {
		return new EnumError<>(e);
	}

	/**
	 * Create an {@link ErrorWithContext} wrapping an {@link EnumError} with a formatted context message.
	 *
	 * @param e the enum constant representing the error
	 * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
	 * @param args optional format arguments
	 * @param <E> the enum type
	 * @return a new {@link ErrorWithContext} wrapping {@code e}
	 */
	static <E extends Enum<E>> @NonNull ErrorWithContext from(
			@NonNull final E e,
			@NonNull @PrintFormat final String contextFormat,
			final Object... args) {
		return new EnumError<>(e).withContext(contextFormat, args);
	}

	/**
	 * Structurally group one or more errors without flattening nested {@link ErrorList}s.
	 * A single error is returned unwrapped; two or more errors are wrapped in an {@link ErrorList}.
	 *
	 * @throws IllegalArgumentException if {@code errors} is empty
	 */
	static @NonNull AnyError joined(@NonNull final AnyError... errors) {
		Objects.requireNonNull(errors, "errors must not be null");
		return joined(Arrays.asList(errors));
	}

	/**
	 * Structurally group one or more errors without flattening nested {@link ErrorList}s.
	 * A single error is returned unwrapped; two or more errors are wrapped in an {@link ErrorList}.
	 *
	 * @throws IllegalArgumentException if {@code errors} is empty
	 */
	static @NonNull AnyError joined(@NonNull final Collection<? extends AnyError> errors) {
		Objects.requireNonNull(errors, "errors must not be null");
		final List<AnyError> copy = List.copyOf(errors);
		if (copy.isEmpty()) {
			throw new IllegalArgumentException("Cannot join an empty collection of errors");
		}
		if (copy.size() == 1) {
			return copy.get(0);
		}
		return new ErrorList(copy);
	}

	/**
	 * A {@link Collector} that structurally groups a stream of {@link AnyError}s without flattening
	 * nested {@link ErrorList}s. Returns {@link Optional#empty()} for an empty stream, the single
	 * error unwrapped for 1 element, or an {@link ErrorList} for 2 or more elements.
	 */
	static @NonNull Collector<AnyError, ?, Optional<AnyError>> joining() {
		return Collector.of(
				ArrayList<AnyError>::new,
				ArrayList::add,
				(left, right) -> {
					left.addAll(right);
					return left;
				},
				list -> list.isEmpty() ? Optional.empty() : Optional.of(joined(list))
		);
	}

	/* ── Branch Variants (closed — AnyError owns all non-leaf structure) ────────── */

    /**
     * An {@link AnyError} wrapping another {@link AnyError} with a contextual prefix message.
     *
     * @param context the contextual description prepended to {@code err.message()}
     * @param err the underlying error
     */
	record ErrorWithContext(@NonNull String context, @NonNull AnyError err) implements AnyError {
		public ErrorWithContext {
			Objects.requireNonNull(context, "context must not be null");
			Objects.requireNonNull(err, "err must not be null");
		}

		@Override public @NonNull String message() { return format(FormatOptions.DEFAULT); }
		@Override public @NonNull String toString() { return message(); }
		@Override public @NonNull Stream<AnyError> walk() { return Stream.concat(Stream.of(this), err.walk()); }
	}

    /**
     * An {@link AnyError} aggregating multiple {@link AnyError} instances.
     *
     * @param errors the list of aggregated errors
     */
	record ErrorList(@NonNull List<AnyError> errors) implements AnyError {
		public ErrorList {
			Objects.requireNonNull(errors, "errors must not be null");
			errors = List.copyOf(errors);
			if (errors.size() < 2) {
				throw new IllegalArgumentException(
						"ErrorList must contain at least 2 errors (got " + errors.size()
								+ "); use AnyError.joined(...) instead");
			}
		}

		@Override public @NonNull String message() { return format(FormatOptions.DEFAULT); }
		@Override public @NonNull String toString() { return message(); }
		@Override public @NonNull Stream<AnyError> walk() {
			return Stream.concat(Stream.of(this), errors.stream().flatMap(AnyError::walk));
		}

		@Deprecated(forRemoval = true)
		@Override
		public @NonNull ErrorList join(@Nullable final AnyError that) {
			if (that == null) return this;
			if (that instanceof ErrorList thatList) {
				return new ErrorList(Data.append(errors, thatList.errors));
			}
			return new ErrorList(Data.append(errors, that));
		}
	}

	/* ── Leaf Variants (extensible only via CustomError) ────────────────────────── */

	sealed interface LeafError extends AnyError
			permits StringError, ExceptionError, EnumError, CustomError {

		@Override
		default @NonNull Stream<AnyError> walk() {
			return Stream.of(this);
		}

		/**
		 * The real {@link Exception} directly wrapped by this leaf, if any.
		 */
		default @NonNull Optional<Exception> ownException() {
			return Optional.empty();
		}
	}

    /**
     * An {@link AnyError} carrying a plain string message.
     *
     * @param message the error message
     */
	record StringError(@NonNull String message) implements LeafError {
		public StringError {
			Objects.requireNonNull(message, "message must not be null");
		}

		public StringError(@NonNull @PrintFormat final String errorMessage, final Object... args) {
			this(formatMessage(errorMessage, args));
		}

		@Override public @NonNull String toString() { return message; }
	}

    /**
     * An {@link AnyError} wrapping a caught {@link Exception}.
     *
     * @param error the wrapped exception
     */
	record ExceptionError(@NonNull Exception error) implements LeafError {
		public ExceptionError {
			Objects.requireNonNull(error, "error must not be null");
		}

		@Override public @NonNull Optional<Exception> ownException() { return Optional.of(error); }

		@Override
		public @NonNull String message() {
			final String simpleName = error.getClass().getSimpleName();
			final String name = simpleName.isEmpty() ? error.getClass().getName() : simpleName;
			final String msg = error.getMessage();
			return (msg == null || msg.isBlank()) ? name : name + ": " + msg;
		}

		@Override public @NonNull String toString() { return message(); }
	}

    /**
     * An {@link AnyError} wrapping an {@link Enum} error code.
     *
     * @param error the enum constant representing the error
     */
	record EnumError<E extends Enum<E>>(@NonNull E error) implements LeafError {
		public EnumError {
			Objects.requireNonNull(error, "error must not be null");
		}

		/** Return the declaring enum class for backwards compatibility. */
		public @NonNull Class<E> type() { return error.getDeclaringClass(); }

		@Override public @NonNull String message() { return error.name(); }
		@Override public @NonNull String toString() { return message(); }
	}

	/**
	 * Extension point for domain-specific leaf errors (e.g., carrying HTTP status codes or domain metadata).
	 * Custom errors are always leaves; branch structure and tree formatting remain owned by {@link AnyError}.
	 */
	non-sealed interface CustomError extends LeafError {
	}

	/* ── Formatting Options ─────────────────────────────────────────────────────── */

	record FormatOptions(@NonNull String indent, @NonNull String bullet) {
		public static final FormatOptions DEFAULT = new FormatOptions("  ", "- ");

		public FormatOptions {
			Objects.requireNonNull(indent, "indent must not be null");
			Objects.requireNonNull(bullet, "bullet must not be null");
		}
	}

	/* ── Private Helpers ────────────────────────────────────────────────────────── */

	private static @NonNull String formatMessage(@NonNull final String msg, final Object... args) {
		Objects.requireNonNull(msg, "message must not be null");
		return args == null || args.length == 0 ? msg : msg.formatted(args);
	}

	private static @NonNull String formatError(@NonNull final AnyError error, @NonNull final FormatOptions options) {
		final StringBuilder sb = new StringBuilder();
		if (error instanceof ErrorList list) {
			appendListItems(sb, list, 0, false, options);
		} else {
			appendNode(sb, error, 0, false, options);
		}
		return sb.toString();
	}

	private static void appendListItems(
			@NonNull final StringBuilder sb,
			@NonNull final ErrorList list,
			final int itemDepth,
			final boolean itemBulleted,
			@NonNull final FormatOptions options) {
		final List<AnyError> items = list.errors();
		for (int i = 0; i < items.size(); i++) {
			if (i > 0) sb.append('\n');
			final AnyError child = items.get(i);
			if (child instanceof ErrorList nested) {
				// Unlabeled nested ErrorList renders at the current nesting level
				appendListItems(sb, nested, itemDepth, itemBulleted, options);
			} else {
				appendNode(sb, child, itemDepth, itemBulleted, options);
			}
		}
	}

	private static void appendNode(
			@NonNull final StringBuilder sb,
			@NonNull final AnyError node,
			final int depth,
			final boolean bulleted,
			@NonNull final FormatOptions options) {
		final String baseIndent = options.indent().repeat(depth);
		final String linePrefix = bulleted ? baseIndent + options.bullet() : baseIndent;

		if (node instanceof LeafError leaf) {
			final String contIndent = bulleted
					? baseIndent + " ".repeat(options.bullet().length())
					: baseIndent;
			sb.append(linePrefix);
			appendLeafLines(sb, leaf, contIndent);
		} else if (node instanceof ErrorWithContext ctx) {
			final List<String> contexts = new ArrayList<>();
			AnyError target = ctx;
			while (target instanceof ErrorWithContext next) {
				contexts.add(next.context());
				target = next.err();
			}
			final String contextPrefix = String.join(": ", contexts);
			sb.append(linePrefix).append(contextPrefix).append(':');

			if (target instanceof LeafError leaf) {
				sb.append(' ');
				final String contIndent = bulleted
						? baseIndent + " ".repeat(options.bullet().length())
						: baseIndent + options.indent();
				appendLeafLines(sb, leaf, contIndent);
			} else if (target instanceof ErrorList list) {
				sb.append('\n');
				appendListItems(sb, list, depth + 1, true, options);
			} else {
				throw new AssertionError("Unexpected unwrapped AnyError target: " + target.getClass());
			}
		} else if (node instanceof ErrorList list) {
			appendListItems(sb, list, depth, bulleted, options);
		}
	}

	private static void appendLeafLines(
			@NonNull final StringBuilder sb,
			@NonNull final LeafError leaf,
			@NonNull final String contIndent) {
		final List<String> lines = splitLines(leaf.message());
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) sb.append('\n').append(contIndent);
			sb.append(lines.get(i));
		}
	}

	private static @NonNull List<String> splitLines(@NonNull final String text) {
		if (text.isEmpty()) return List.of("");
		int end = text.length();
		while (end > 0 && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r')) {
			end--;
		}
		return Arrays.asList(text.substring(0, end).split("\\R", -1));
	}
}
