package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.intellij.lang.annotations.PrintFormat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collector;
import java.util.stream.Stream;

import static org.javafn.result.Result.err;

/**
 * A sealed, tree-structured failure type used by {@link Result} and its primitive/void counterparts
 * to represent and compose failures from multiple sources (messages, exceptions, enums, and
 * domain-specific {@link CustomFailure} leaves).
 *
 * <p>A {@link Result} represents either a success ({@code Ok}) or a {@code Failure}. Branch
 * structure ({@link ContextualFailure} and {@link FailureSet}) is owned exclusively by
 * {@code Failure} so tree rendering, traversal, deduplication, and exception materialization
 * behave uniformly. Custom domain failures may extend {@link CustomFailure} as leaves.</p>
 */
public sealed interface Failure
		permits Failure.ContextualFailure,
				Failure.FailureSet,
				Failure.LeafFailure {

	/* ── Formatting / Rendering ─────────────────────────────────────────────────── */

	/**
	 * Return a concise, human-readable formatted message for this failure tree.
	 * Stack traces are never embedded here; use {@link #exception()} or {@link #exceptionOrNull()}
	 * to inspect or log any underlying {@link Exception}(s).
	 */
	@NonNull String message();

	/**
	 * Render this failure tree using custom {@link FormatOptions}.
	 */
	default @NonNull String format(@NonNull final FormatOptions options) {
		Objects.requireNonNull(options, "options must not be null");
		return formatFailure(this, options);
	}

	/* ── Composition (Tree Building) ────────────────────────────────────────────── */

	/**
	 * Return a new {@link ContextualFailure} wrapping this failure with added context.
	 * When wrapping a leaf or a single-unique {@link FailureSet}, renders inline as
	 * {@code "<context>: <message>"}. When wrapping a multi-unique {@link FailureSet},
	 * renders as a header line followed by indented bulleted children.
	 */
	default @NonNull ContextualFailure withContext(@NonNull @PrintFormat final String message, final Object... args) {
		return new ContextualFailure(formatMessage(message, args), this);
	}

	/* ── Tree Traversal & Typed Inspection ──────────────────────────────────────── */

	/**
	 * Pre-order stream of all distinct nodes in this failure tree (including this node).
	 */
	@NonNull Stream<Failure> walk();

	/**
	 * Pre-order stream of all distinct {@link LeafFailure} nodes in this failure tree.
	 */
	default @NonNull Stream<LeafFailure> leaves() {
		return walk().filter(LeafFailure.class::isInstance).map(LeafFailure.class::cast);
	}

	/**
	 * Find all nodes in this failure tree matching the given {@code Failure} subtype.
	 */
	default <T extends Failure> @NonNull Stream<T> findAll(@NonNull final Class<T> type) {
		Objects.requireNonNull(type, "type must not be null");
		return walk().filter(type::isInstance).map(type::cast);
	}

	/**
	 * Find the first node in this failure tree matching the given {@code Failure} subtype.
	 */
	default <T extends Failure> @NonNull Optional<T> findFirst(@NonNull final Class<T> type) {
		return findAll(type).findFirst();
	}

	/**
	 * Return a stream of all distinct real {@link Exception}s carried by leaves in this failure tree.
	 */
	default @NonNull Stream<Exception> exceptions() {
		return leaves().flatMap(leaf -> leaf.ownException().stream());
	}

	/**
	 * Find the first real {@link Exception} of the given type carried anywhere in this failure tree.
	 */
	default <E extends Exception> @NonNull Optional<E> findException(@NonNull final Class<E> type) {
		Objects.requireNonNull(type, "type must not be null");
		return exceptions().filter(type::isInstance).map(type::cast).findFirst();
	}

	/**
	 * Find all enum failure values of the given enum type carried anywhere in this failure tree.
	 */
	default <E extends Enum<E>> @NonNull Stream<E> findEnums(@NonNull final Class<E> enumType) {
		Objects.requireNonNull(enumType, "enumType must not be null");
		return leaves()
				.filter(EnumFailure.class::isInstance)
				.map(e -> ((EnumFailure<?>) e).error())
				.filter(enumType::isInstance)
				.map(enumType::cast);
	}

	/**
	 * Find the first enum failure value of the given enum type carried anywhere in this failure tree.
	 */
	default <E extends Enum<E>> @NonNull Optional<E> findEnum(@NonNull final Class<E> enumType) {
		return findEnums(enumType).findFirst();
	}

	/* ── Exception Inspection & Materialization ─────────────────────────────────── */

	/**
	 * Return an {@link Exception} representing the real {@link Exception}(s) carried by this
	 * failure tree, or {@link Optional#empty()} if no real exception exists. Never fabricates
	 * a synthetic exception when none occurred.
	 *
	 * <p>Intended for observation and CLI reporting, e.g.:
	 * {@code failure.exception().ifPresent(Throwable::printStackTrace);}.
	 * For SLF4J logging, prefer {@link #exceptionOrNull()}:
	 * {@code logger.error(failure.message(), failure.exceptionOrNull());}</p>
	 *
	 * <ul>
	 *     <li>0 real exceptions: returns {@link Optional#empty()}.</li>
	 *     <li>1 real exception: returns that exact {@link Exception} unwrapped.</li>
	 *     <li>2+ distinct real exceptions: returns a stackless {@link FailureException} whose
	 *         {@code cause} is the first real exception and whose remaining distinct real
	 *         exceptions are attached via {@link Throwable#addSuppressed(Throwable)}.</li>
	 * </ul>
	 */
	default @NonNull Optional<Exception> exception() {
		return Optional.ofNullable(exceptionOrNull());
	}

	/**
	 * Nullable counterpart to {@link #exception()} designed for direct use with SLF4J loggers:
	 * {@code logger.error(failure.message(), failure.exceptionOrNull());}.
	 *
	 * <ul>
	 *     <li>0 real exceptions: returns {@code null}.</li>
	 *     <li>1 real exception: returns that exact {@link Exception} unwrapped.</li>
	 *     <li>2+ distinct real exceptions: returns a stackless {@link FailureException} whose
	 *         {@code cause} is the first real exception and whose remaining distinct real
	 *         exceptions are attached via {@link Throwable#addSuppressed(Throwable)}.</li>
	 * </ul>
	 */
	default @Nullable Exception exceptionOrNull() {
		return FailureException.materializeForObservation(this);
	}

	/**
	 * Convert this failure tree into an {@link Exception} suitable for throwing at non-{@link Result}
	 * boundaries.
	 *
	 * <ul>
	 *     <li>0 real exceptions: returns a stack-traced {@link FailureException} capturing the
	 *         throw/conversion site.</li>
	 *     <li>Bare {@link ExceptionFailure}: returns the wrapped exception directly.</li>
	 *     <li>Context chain over a single exception: returns a stackless {@link FailureException}
	 *         with the context chain as message and the real exception as {@code cause}.</li>
	 *     <li>{@link FailureSet} (with or without outer context) containing 1+ real exceptions:
	 *         returns a stackless {@link FailureException} with {@link #message()}, the first real
	 *         exception as {@code cause}, and any remaining distinct real exceptions attached via
	 *         {@link Throwable#addSuppressed(Throwable)}.</li>
	 * </ul>
	 */
	default @NonNull Exception toException() {
		return FailureException.materializeForThrow(this);
	}

	/**
	 * Same as {@link #toException()}, guaranteeing a {@link RuntimeException}.
	 * If {@link #toException()} returns a checked exception, it is wrapped in a stackless
	 * {@link FailureException} with the checked exception as {@code cause}.
	 */
	default @NonNull RuntimeException toRuntimeException() {
		final Exception ex = toException();
		if (ex instanceof RuntimeException re) {
			return re;
		}
		return FailureException.stackless(message(), this, ex);
	}

	/* ── Result Interop ─────────────────────────────────────────────────────────── */

	/** Turn this {@link Failure} into a {@link Result.Err}. */
	default <T> @NonNull Result.Err<T> fail() { return Result.err(this); }
	/** Turn this {@link Failure} into an {@link IntResult.Err}. */
	default @NonNull IntResult.Err failInt() { return IntResult.err(this); }
	/** Turn this {@link Failure} into a {@link LongResult.Err}. */
	default @NonNull LongResult.Err failLong() { return LongResult.err(this); }
	/** Turn this {@link Failure} into a {@link DoubleResult.Err}. */
	default @NonNull DoubleResult.Err failDouble() { return DoubleResult.err(this); }
	/** Turn this {@link Failure} into a {@link VoidResult.Err}. */
	default @NonNull VoidResult.Err failVoid() { return VoidResult.err(this); }

	/* ── Static Factories & Collectors ──────────────────────────────────────────── */

	/**
	 * Create a failed {@link Result} wrapping a formatted {@link StringFailure}.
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
	 * Create a failed {@link Result} wrapping joined string failure messages.
	 *
	 * @param errorMessages the list of failure messages
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <O> @NonNull Result<O> fail(@NonNull final List<String> errorMessages) {
		return err(from(errorMessages));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link ExceptionFailure}.
	 *
	 * @param e the exception to wrap
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <O> @NonNull Result<O> fail(@NonNull final Exception e) {
		return err(from(e));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link ExceptionFailure} with a formatted context message.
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
	 * Create a failed {@link Result} wrapping an {@link EnumFailure}.
	 *
	 * @param e the enum constant representing the failure
	 * @param <E> the enum type
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <E extends Enum<E>, O> @NonNull Result<O> fail(@NonNull final E e) {
		return err(from(e));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link EnumFailure} with a formatted context message.
	 *
	 * @param e the enum constant representing the failure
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
	 * Create a {@link StringFailure} from a message (and optional format arguments).
	 *
	 * @param errorMessage a {@link String#formatted(Object...)} format string
	 * @param args optional format arguments
	 * @return a new {@link StringFailure}
	 */
	static @NonNull StringFailure from(@NonNull @PrintFormat final String errorMessage, final Object... args) {
		return new StringFailure(errorMessage, args);
	}

	/**
	 * Create a {@link Failure} (a single {@link StringFailure} or a deduplicated {@link FailureSet})
	 * from a non-empty list of string failure messages.
	 *
	 * @param errorMessages the list of failure messages
	 * @return a {@link Failure} representing the messages
	 */
	static @NonNull Failure from(@NonNull final List<String> errorMessages) {
		Objects.requireNonNull(errorMessages, "errorMessages must not be null");
		return joined(errorMessages.stream().map(Failure::from).toList());
	}

	/**
	 * Create an {@link ExceptionFailure} from an exception.
	 *
	 * @param e the exception to wrap
	 * @return a new {@link ExceptionFailure}
	 */
	static @NonNull ExceptionFailure from(@NonNull final Exception e) {
		return new ExceptionFailure(e);
	}

	/**
	 * Create a {@link ContextualFailure} wrapping an {@link ExceptionFailure} with a formatted context message.
	 *
	 * @param e the exception to wrap
	 * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
	 * @param args optional format arguments
	 * @return a new {@link ContextualFailure} wrapping {@code e}
	 */
	static @NonNull ContextualFailure from(
			@NonNull final Exception e,
			@NonNull @PrintFormat final String contextFormat,
			final Object... args) {
		return new ExceptionFailure(e).withContext(contextFormat, args);
	}

	/**
	 * Create an {@link EnumFailure} from an enum constant.
	 *
	 * @param e the enum constant representing the failure
	 * @param <E> the enum type
	 * @return a new {@link EnumFailure}
	 */
	static <E extends Enum<E>> @NonNull EnumFailure<E> from(@NonNull final E e) {
		return new EnumFailure<>(e);
	}

	/**
	 * Create a {@link ContextualFailure} wrapping an {@link EnumFailure} with a formatted context message.
	 *
	 * @param e the enum constant representing the failure
	 * @param contextFormat a {@link String#formatted(Object...)} format string (or plain message if {@code args} is empty)
	 * @param args optional format arguments
	 * @param <E> the enum type
	 * @return a new {@link ContextualFailure} wrapping {@code e}
	 */
	static <E extends Enum<E>> @NonNull ContextualFailure from(
			@NonNull final E e,
			@NonNull @PrintFormat final String contextFormat,
			final Object... args) {
		return new EnumFailure<>(e).withContext(contextFormat, args);
	}

	/**
	 * Group one or more failures, collapsing duplicate occurrences into a {@link FailureSet}
	 * while preserving nested contextual boundaries. A single failure is returned unwrapped;
	 * two or more failures (even if identical) are wrapped in a {@link FailureSet} tracking
	 * occurrence counts.
	 *
	 * @throws IllegalArgumentException if {@code failures} is empty
	 */
	static @NonNull Failure joined(@NonNull final Failure... failures) {
		Objects.requireNonNull(failures, "failures must not be null");
		return joined(Arrays.asList(failures));
	}

	/**
	 * Group one or more failures, collapsing duplicate occurrences into a {@link FailureSet}
	 * while preserving nested contextual boundaries. A single failure is returned unwrapped;
	 * two or more failures (even if identical) are wrapped in a {@link FailureSet} tracking
	 * occurrence counts.
	 *
	 * @throws IllegalArgumentException if {@code failures} is empty
	 */
	static @NonNull Failure joined(@NonNull final Collection<? extends Failure> failures) {
		Objects.requireNonNull(failures, "failures must not be null");
		if (failures.isEmpty()) {
			throw new IllegalArgumentException("Cannot join an empty collection of failures");
		}
		if (failures.size() == 1) {
			return Objects.requireNonNull(failures.iterator().next(), "failure element must not be null");
		}
		final FailureAccumulator acc = new FailureAccumulator();
		for (final Failure f : failures) {
			acc.add(f);
		}
		return acc.toFailure();
	}

	/**
	 * A {@link Collector} that groups a stream of {@link Failure}s, collapsing duplicates at
	 * accumulation time into a {@link FailureSet} (keeping memory bounded on large homogeneous
	 * failure streams). Returns {@link Optional#empty()} for an empty stream, the single failure
	 * unwrapped for 1 element, or a {@link FailureSet} for 2 or more elements.
	 */
	static @NonNull Collector<Failure, ?, Optional<Failure>> joining() {
		return Collector.of(
				FailureAccumulator::new,
				FailureAccumulator::add,
				FailureAccumulator::merge,
				FailureAccumulator::toOptionalFailure
		);
	}

	/**
	 * Fold heterogeneous {@link AnyResult} values into a single {@link VoidResult}, collecting all
	 * failures (collapsing duplicates with occurrence counts) if any failed.
	 *
	 * @param results the results to fold
	 * @return {@link VoidResult#ok()} if every result succeeded, or {@link VoidResult.Err} containing
	 *         the single failure or {@link FailureSet}
	 */
	static @NonNull VoidResult fold(@NonNull final AnyResult<?, ?>... results) {
		Objects.requireNonNull(results, "results must not be null");
		return fold(Arrays.asList(results));
	}

	/**
	 * Fold heterogeneous {@link AnyResult} values into a single {@link VoidResult}, collecting all
	 * failures (collapsing duplicates with occurrence counts) if any failed.
	 *
	 * @param results the results to fold
	 * @return {@link VoidResult#ok()} if every result succeeded, or {@link VoidResult.Err} containing
	 *         the single failure or {@link FailureSet}
	 */
	static @NonNull VoidResult fold(@NonNull final Collection<? extends AnyResult<?, ?>> results) {
		Objects.requireNonNull(results, "results must not be null");
		final FailureAccumulator acc = new FailureAccumulator();
		for (final AnyResult<?, ?> res : results) {
			Objects.requireNonNull(res, "result element must not be null");
			res.optErr().ifPresent(acc::add);
		}
		return acc.toOptionalFailure()
				.<VoidResult>map(VoidResult::err)
				.orElseGet(VoidResult::ok);
	}

	/* ── Branch Variants (closed — Failure owns all non-leaf structure) ─────────── */

	/**
	 * A {@link Failure} wrapping another {@link Failure} with a contextual prefix message.
	 *
	 * @param context the contextual description prepended to {@code failure.message()}
	 * @param failure the underlying failure
	 */
	record ContextualFailure(@NonNull String context, @NonNull Failure failure) implements Failure {
		public ContextualFailure {
			Objects.requireNonNull(context, "context must not be null");
			Objects.requireNonNull(failure, "failure must not be null");
		}

		@Override public @NonNull String message() { return format(FormatOptions.DEFAULT); }
		@Override public @NonNull String toString() { return message(); }
		@Override public @NonNull Stream<Failure> walk() { return Stream.concat(Stream.of(this), failure.walk()); }
	}

	/**
	 * A {@link Failure} aggregating multiple {@link Failure} occurrences, deduplicated by value
	 * equality with exact occurrence counts.
	 *
	 * <p>The invariant is {@code totalCount() >= 2} (for example, 1 distinct failure occurring
	 * 1,000 times, or 2+ distinct failures). Distinct entries are stored in deterministic
	 * first-seen order without promising insertion order as a long-term API contract.</p>
	 *
	 * @param counts unmodifiable map of distinct failures to positive occurrence counts
	 */
	record FailureSet(@NonNull Map<Failure, Integer> counts) implements Failure {
		public FailureSet {
			Objects.requireNonNull(counts, "counts must not be null");
			final Map<Failure, Integer> copy = new LinkedHashMap<>(counts.size());
			long total = 0L;
			for (final Map.Entry<Failure, Integer> entry : counts.entrySet()) {
				final Failure key = Objects.requireNonNull(entry.getKey(), "failure key must not be null");
				final Integer val = Objects.requireNonNull(entry.getValue(), "failure count must not be null");
				if (val <= 0) {
					throw new IllegalArgumentException("Failure count must be positive (got " + val + ")");
				}
				copy.put(key, val);
				total += val;
			}
			if (total < 2) {
				throw new IllegalArgumentException(
						"FailureSet must represent at least 2 failure occurrences (got " + total
								+ "); use Failure.joined(...) instead");
			}
			counts = Collections.unmodifiableMap(copy);
		}

		/**
		 * Construct a {@code FailureSet} from a list of failures, collapsing duplicates into
		 * occurrence counts.
		 */
		public FailureSet(@NonNull final Collection<? extends Failure> failures) {
			this(countFailures(failures));
		}

		/**
		 * Return the distinct failures in this set as an unmodifiable list.
		 */
		public @NonNull List<Failure> failures() {
			return List.copyOf(counts.keySet());
		}

		/**
		 * Return the number of distinct failures in this set.
		 */
		public int uniqueCount() {
			return counts.size();
		}

		/**
		 * Return the total number of failure occurrences represented by this set
		 * (the sum of all counts in {@link #counts()}, saturating at {@link Integer#MAX_VALUE}).
		 */
		public int totalCount() {
			long total = 0L;
			for (final int count : counts.values()) {
				total += count;
			}
			return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
		}

		@Override public @NonNull String message() { return format(FormatOptions.DEFAULT); }
		@Override public @NonNull String toString() { return message(); }
		@Override public @NonNull Stream<Failure> walk() {
			return Stream.concat(Stream.of(this), counts.keySet().stream().flatMap(Failure::walk));
		}

		private static @NonNull Map<Failure, Integer> countFailures(@NonNull final Collection<? extends Failure> failures) {
			Objects.requireNonNull(failures, "failures must not be null");
			final Map<Failure, Integer> map = new LinkedHashMap<>();
			for (final Failure f : failures) {
				Objects.requireNonNull(f, "failure element must not be null");
				map.merge(f, 1, Failure::addCounts);
			}
			return map;
		}
	}

	/* ── Leaf Variants (extensible only via CustomFailure) ──────────────────────── */

	sealed interface LeafFailure extends Failure
			permits StringFailure, ExceptionFailure, EnumFailure, CustomFailure {

		@Override
		default @NonNull Stream<Failure> walk() {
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
	 * A {@link Failure} carrying a plain string message.
	 *
	 * @param message the failure message
	 */
	record StringFailure(@NonNull String message) implements LeafFailure {
		public StringFailure {
			Objects.requireNonNull(message, "message must not be null");
		}

		public StringFailure(@NonNull @PrintFormat final String errorMessage, final Object... args) {
			this(formatMessage(errorMessage, args));
		}

		@Override public @NonNull String toString() { return message; }
	}

	/**
	 * A {@link Failure} wrapping a caught {@link Exception}.
	 *
	 * <p>Equality and hashing are value-based on {@code (exception.getClass(), exception.getMessage(),
	 * causeClass, causeMessage)} (inspecting the immediate cause and ignoring {@code Suppressed}) so
	 * identical exceptions thrown repeatedly in a batch collapse cleanly into a single representative
	 * exception plus an occurrence count. Callers needing per-item separation should attach distinct
	 * context via {@link #withContext(String, Object...)}.</p>
	 *
	 * @param error the wrapped exception
	 */
	record ExceptionFailure(@NonNull Exception error) implements LeafFailure {
		public ExceptionFailure {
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

		@Override
		public boolean equals(final Object o) {
			if (this == o) return true;
			if (!(o instanceof ExceptionFailure other)) return false;
			return throwableKeyEquals(error, other.error)
					&& causeKeyEquals(error.getCause(), other.error.getCause());
		}

		@Override
		public int hashCode() {
			final Throwable cause = error.getCause();
			return Objects.hash(
					error.getClass(),
					error.getMessage(),
					cause == null ? null : cause.getClass(),
					cause == null ? null : cause.getMessage());
		}

		private static boolean throwableKeyEquals(@NonNull final Throwable a, @NonNull final Throwable b) {
			return a.getClass().equals(b.getClass()) && Objects.equals(a.getMessage(), b.getMessage());
		}

		private static boolean causeKeyEquals(@Nullable final Throwable a, @Nullable final Throwable b) {
			if (a == b) return true;
			if (a == null || b == null) return false;
			return throwableKeyEquals(a, b);
		}
	}

	/**
	 * A {@link Failure} wrapping an {@link Enum} error code.
	 *
	 * @param error the enum constant representing the failure
	 * @param <E> the enum type
	 */
	record EnumFailure<E extends Enum<E>>(@NonNull E error) implements LeafFailure {
		public EnumFailure {
			Objects.requireNonNull(error, "error must not be null");
		}

		/** Return the declaring enum class. */
		public @NonNull Class<E> type() { return error.getDeclaringClass(); }

		@Override public @NonNull String message() { return error.name(); }
		@Override public @NonNull String toString() { return message(); }
	}

	/**
	 * Extension point for domain-specific leaf failures (e.g., carrying HTTP status codes or domain metadata).
	 * Custom failures are always leaves; branch structure and tree formatting remain owned by {@link Failure}.
	 */
	non-sealed interface CustomFailure extends LeafFailure {
	}

	/* ── Formatting Options ─────────────────────────────────────────────────────── */

	record FormatOptions(@NonNull String indent, @NonNull String bullet) {
		public static final FormatOptions DEFAULT = new FormatOptions("  ", "- ");

		public FormatOptions {
			Objects.requireNonNull(indent, "indent must not be null");
			Objects.requireNonNull(bullet, "bullet must not be null");
		}
	}

	/* ── Package-Private Deduplicating Accumulator ──────────────────────────────── */

	/**
	 * Lightweight, lazy-allocating mutable accumulator used internally by {@link #joined},
	 * {@link #joining()}, {@link ResultFold}, and all {@code *ResultBatch} collectors to collapse
	 * duplicate failures during collection with bounded memory.
	 */
	final class FailureAccumulator {
		private @Nullable Failure first = null;
		private int firstCount = 0;
		private @Nullable LinkedHashMap<Failure, Integer> counts = null;

		FailureAccumulator() {}

		void add(@NonNull final Failure failure) {
			Objects.requireNonNull(failure, "failure must not be null");
			addWithCount(failure, 1);
		}

		void addWithCount(@NonNull final Failure failure, final int count) {
			Objects.requireNonNull(failure, "failure must not be null");
			if (count <= 0) {
				throw new IllegalArgumentException("count must be positive (got " + count + ")");
			}
			if (counts != null) {
				counts.merge(failure, count, Failure::addCounts);
				return;
			}
			if (first == null) {
				first = failure;
				firstCount = count;
				return;
			}
			if (first.equals(failure)) {
				firstCount = addCounts(firstCount, count);
				return;
			}
			counts = new LinkedHashMap<>();
			counts.put(first, firstCount);
			counts.merge(failure, count, Failure::addCounts);
			first = null;
			firstCount = 0;
		}

		void addAll(@NonNull final Map<Failure, Integer> entries) {
			for (final Map.Entry<Failure, Integer> entry : entries.entrySet()) {
				addWithCount(entry.getKey(), entry.getValue());
			}
		}

		@NonNull FailureAccumulator merge(@NonNull final FailureAccumulator other) {
			if (other.counts != null) {
				addAll(other.counts);
			} else if (other.first != null) {
				addWithCount(other.first, other.firstCount);
			}
			return this;
		}

		boolean isEmpty() {
			return first == null && counts == null;
		}

		@NonNull Map<Failure, Integer> toUnmodifiableCounts() {
			if (counts != null) {
				return Collections.unmodifiableMap(new LinkedHashMap<>(counts));
			}
			if (first != null) {
				return Collections.singletonMap(first, firstCount);
			}
			return Map.of();
		}

		@NonNull Optional<Failure> toOptionalFailure() {
			return isEmpty() ? Optional.empty() : Optional.of(toFailure());
		}

		@NonNull Failure toFailure() {
			if (counts != null) {
				return new FailureSet(counts);
			}
			if (first != null) {
				if (firstCount == 1) {
					return first;
				}
				return new FailureSet(Collections.singletonMap(first, firstCount));
			}
			throw new IllegalStateException("Cannot build a Failure from an empty accumulator");
		}
	}

	/* ── Private Helpers ────────────────────────────────────────────────────────── */

	private static int addCounts(final int a, final int b) {
		final long sum = (long) a + (long) b;
		return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
	}

	private static @NonNull String formatMessage(@NonNull final String msg, final Object... args) {
		Objects.requireNonNull(msg, "message must not be null");
		return args == null || args.length == 0 ? msg : msg.formatted(args);
	}

	private static @NonNull String formatFailure(@NonNull final Failure failure, @NonNull final FormatOptions options) {
		final StringBuilder sb = new StringBuilder();
		if (failure instanceof FailureSet set) {
			appendSetItems(sb, set, 0, false, 1, options);
		} else {
			appendNode(sb, failure, 0, false, 1, options);
		}
		return sb.toString();
	}

	private static void appendCountSuffix(@NonNull final StringBuilder sb, final int count) {
		if (count > 1) {
			sb.append(" (x").append(count).append(')');
		}
	}

	private static int multiplyCounts(final int a, final int b) {
		final long prod = (long) a * (long) b;
		return prod > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) prod;
	}

	/**
	 * Determine whether a {@link FailureSet} flattens visually to a single inline entry
	 * (i.e., has exactly 1 unique item, and if that item is itself an unlabeled {@link FailureSet},
	 * it also flattens to a single inline item).
	 */
	private static boolean rendersInline(@NonNull final FailureSet set) {
		if (set.counts().size() != 1) {
			return false;
		}
		final Failure only = set.counts().keySet().iterator().next();
		if (only instanceof FailureSet nested) {
			return rendersInline(nested);
		}
		return true;
	}

	private static void appendSetItems(
			@NonNull final StringBuilder sb,
			@NonNull final FailureSet set,
			final int itemDepth,
			final boolean itemBulleted,
			final int multiplier,
			@NonNull final FormatOptions options) {
		boolean first = true;
		for (final Map.Entry<Failure, Integer> entry : set.counts().entrySet()) {
			if (!first) sb.append('\n');
			first = false;
			final Failure child = entry.getKey();
			final int effectiveCount = multiplyCounts(entry.getValue(), multiplier);
			if (child instanceof FailureSet nested) {
				// Unlabeled nested FailureSet renders at the current nesting level
				appendSetItems(sb, nested, itemDepth, itemBulleted, effectiveCount, options);
			} else {
				appendNode(sb, child, itemDepth, itemBulleted, effectiveCount, options);
			}
		}
	}

	private static void appendNode(
			@NonNull final StringBuilder sb,
			@NonNull final Failure node,
			final int depth,
			final boolean bulleted,
			final int count,
			@NonNull final FormatOptions options) {
		final String baseIndent = options.indent().repeat(depth);
		final String linePrefix = bulleted ? baseIndent + options.bullet() : baseIndent;

		if (node instanceof LeafFailure leaf) {
			final String contIndent = bulleted
					? baseIndent + " ".repeat(options.bullet().length())
					: baseIndent;
			sb.append(linePrefix);
			appendLeafLines(sb, leaf, contIndent, count);
		} else if (node instanceof ContextualFailure ctx) {
			final List<String> contexts = new ArrayList<>();
			Failure target = ctx;
			while (target instanceof ContextualFailure next) {
				contexts.add(next.context());
				target = next.failure();
			}
			final String contextPrefix = String.join(": ", contexts);
			sb.append(linePrefix).append(contextPrefix).append(':');

			if (target instanceof LeafFailure leaf) {
				sb.append(' ');
				final String contIndent = bulleted
						? baseIndent + " ".repeat(options.bullet().length())
						: baseIndent + options.indent();
				appendLeafLines(sb, leaf, contIndent, count);
			} else if (target instanceof FailureSet set) {
				if (rendersInline(set)) {
					// Single-unique FailureSet renders inline without a lone bullet
					sb.append(' ');
					appendInlineSet(sb, set, depth, bulleted, count, options);
				} else {
					appendCountSuffix(sb, count);
					sb.append('\n');
					appendSetItems(sb, set, depth + 1, true, 1, options);
				}
			} else {
				throw new AssertionError("Unexpected unwrapped Failure target: " + target.getClass());
			}
		} else if (node instanceof FailureSet set) {
			appendSetItems(sb, set, depth, bulleted, count, options);
		}
	}

	private static void appendInlineSet(
			@NonNull final StringBuilder sb,
			@NonNull final FailureSet set,
			final int depth,
			final boolean bulleted,
			final int multiplier,
			@NonNull final FormatOptions options) {
		final Map.Entry<Failure, Integer> only = set.counts().entrySet().iterator().next();
		final Failure child = only.getKey();
		final int effectiveCount = multiplyCounts(only.getValue(), multiplier);
		if (child instanceof FailureSet nested) {
			appendInlineSet(sb, nested, depth, bulleted, effectiveCount, options);
		} else if (child instanceof LeafFailure leaf) {
			final String baseIndent = options.indent().repeat(depth);
			final String contIndent = bulleted
					? baseIndent + " ".repeat(options.bullet().length())
					: baseIndent + options.indent();
			appendLeafLines(sb, leaf, contIndent, effectiveCount);
		} else if (child instanceof ContextualFailure nestedCtx) {
			// Render nested context inline after the outer context prefix
			final List<String> contexts = new ArrayList<>();
			Failure target = nestedCtx;
			while (target instanceof ContextualFailure next) {
				contexts.add(next.context());
				target = next.failure();
			}
			sb.append(String.join(": ", contexts)).append(':');
			if (target instanceof LeafFailure leaf) {
				sb.append(' ');
				final String baseIndent = options.indent().repeat(depth);
				final String contIndent = bulleted
						? baseIndent + " ".repeat(options.bullet().length())
						: baseIndent + options.indent();
				appendLeafLines(sb, leaf, contIndent, effectiveCount);
			} else if (target instanceof FailureSet nestedSet) {
				if (rendersInline(nestedSet)) {
					sb.append(' ');
					appendInlineSet(sb, nestedSet, depth, bulleted, effectiveCount, options);
				} else {
					appendCountSuffix(sb, effectiveCount);
					sb.append('\n');
					appendSetItems(sb, nestedSet, depth + 1, true, 1, options);
				}
			}
		}
	}

	private static void appendLeafLines(
			@NonNull final StringBuilder sb,
			@NonNull final LeafFailure leaf,
			@NonNull final String contIndent,
			final int count) {
		final List<String> lines = splitLines(leaf.message());
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) sb.append('\n').append(contIndent);
			sb.append(lines.get(i));
		}
		appendCountSuffix(sb, count);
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
