package org.javafn.result;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import org.intellij.lang.annotations.PrintFormat;
import org.javafn.utils.Data;
import org.jetbrains.annotations.NotNull;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.javafn.result.Result.err;

/**
 * A wrapper that can be used with the Result class to represent errors from multiple sources,
 * for example strings or exceptions, as well as aggregate them without worrying too much about
 * their wrapped types.  Each implementation produces a single string {@link #message()},
 * which may be built from a wrapped collection of messages.  These are joined using a newline.
 */
public interface AnyError {

	/**
	 * Get the message associated with this error.
	 *
	 * @return the error message
	 */
	@NonNull String message();

	/**
	 * If this error wraps an {@link ExceptionError}, get the exception. If it wraps anything else, construct a new
	 * {@link RuntimeException} from the message and return it. The stack trace of the new exception will be the
	 * call site of this function, which may not be terribly useful. This function is meant to be used
	 * in conjunction with {@link Try}, where the error is guaranteed to be an {@link ExceptionError}, but there is no
	 * way to capture this in the type system.
	 *
	 * @return the underlying exception, or a new {@link RuntimeException} carrying {@link #message()}
	 */
	default @NonNull Exception except() {
		return new RuntimeException(message());
	}

	/**
	 * If this error wraps an {@link ExceptionError}, attempt to get the exception.
	 * If the exception is a checked exception, wrap it in a {@link RuntimeException} as the cause;
	 * otherwise return the exception unmodified.
	 * If it is any other class of {@code AnyError}, create a {@link RuntimeException} from {@link #message()}.
	 *
	 * @return an unchecked {@link RuntimeException} representing this error
	 */
	default @NonNull RuntimeException exceptUnchecked() {
		return new RuntimeException(message());
	}

	/**
	 * Return a new {@code AnyError} with added context. The message will be
	 * {@code "<contextMessage>: <this.message()>"}.
	 *
	 * @param message a {@link String#formatted(Object...)} format string describing the context
	 * @param args format arguments referenced by {@code message}
	 * @return a new {@link ErrorWithContext} wrapping this error
	 */
	default @NonNull AnyError withContext(final @PrintFormat String message, final Object... args) {
		return new ErrorWithContext(message.formatted(args), this);
	}

	/**
	 * Construct a new {@link ErrorList} by joining {@code that} with {@code this}.
	 * If {@code that} is {@code null}, returns {@code this}.
	 *
	 * @param that another error to append, or {@code null}
	 * @return an {@code AnyError} containing both errors, or {@code this} if {@code that} is {@code null}
	 */
	default @NonNull AnyError join(@Nullable final AnyError that) {
		if (that == null) return this;
		if (that instanceof ErrorList el) {
			return new ErrorList(Data.append(List.<AnyError>of(this), el.errors()));
		}
		return new ErrorList(List.of(this, that));
	}

	/**
	 * Wrap this {@code AnyError} in a {@link Result.Err}.
	 *
	 * @param <T> the success value type of the returned {@link Result.Err}
	 * @return a {@link Result.Err} wrapping this error
	 */
	default <T> @NonNull Result.Err<T> fail() {
		return Result.err(this);
	}

	/**
	 * Wrap this {@code AnyError} in an {@link IntResult.Err}.
	 *
	 * @return an {@link IntResult.Err} wrapping this error
	 */
	default @NonNull IntResult.Err failInt() {
		return IntResult.err(this);
	}

	/**
	 * Wrap this {@code AnyError} in a {@link LongResult.Err}.
	 *
	 * @return a {@link LongResult.Err} wrapping this error
	 */
	default @NonNull LongResult.Err failLong() {
		return LongResult.err(this);
	}

	/**
	 * Wrap this {@code AnyError} in a {@link DoubleResult.Err}.
	 *
	 * @return a {@link DoubleResult.Err} wrapping this error
	 */
	default @NonNull DoubleResult.Err failDouble() {
		return DoubleResult.err(this);
	}

	/**
	 * Wrap this {@code AnyError} in a {@link VoidResult.Err}.
	 *
	 * @return a {@link VoidResult.Err} wrapping this error
	 */
	default @NonNull VoidResult.Err failVoid() {
		return VoidResult.err(this);
	}

	/* *******************************************************************************/

	/**
	 * Join any errors from the given results into a single {@link VoidResult}.
	 *
	 * @param results the results to inspect for errors
	 * @return {@link VoidResult#ok()} if none failed, or a {@link VoidResult.Err} containing the joined errors
	 * @deprecated Use {@link ResultFold} to fold heterogeneous results while preserving typed values,
	 *     or {@link VoidResult#batch()} + {@link VoidResultBatch#fold()} for a stream of {@link VoidResult}s.
	 */
	@Deprecated(forRemoval = true)
	static @NonNull VoidResult fold(@NonNull final AnyResult<?, ?>... results) {
		return fold(Arrays.asList(results));
	}

	/**
	 * Join any errors from the given results into a single {@link VoidResult}.
	 *
	 * @param results the collection of results to inspect for errors
	 * @return {@link VoidResult#ok()} if none failed, or a {@link VoidResult.Err} containing the joined errors
	 * @deprecated Use {@link ResultFold} to fold heterogeneous results while preserving typed values,
	 *     or {@link VoidResult#batch()} + {@link VoidResultBatch#fold()} for a stream of {@link VoidResult}s.
	 */
	@Deprecated(forRemoval = true)
	static @NonNull VoidResult fold(@NonNull final Collection<AnyResult<?, ?>> results) {
		return results.stream()
				.<AnyError>mapMulti((r, toKeep) -> {
					if (r instanceof AnyErrVariant e) toKeep.accept(e.value());
				})
				.reduce(AnyError::join)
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
		return err(new StringError(errorMessage, args));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link ErrorList} of string error messages.
	 *
	 * @param errorMessages the list of error messages
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <O> @NonNull Result<O> fail(@NonNull final List<String> errorMessages) {
		return err(new ErrorList(errorMessages.stream().map(AnyError::from).toList()));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link ExceptionError}.
	 *
	 * @param e the exception to wrap
	 * @param <E> the exception type
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 */
	static <E extends Exception, O> @NonNull Result<O> fail(@NonNull final E e) {
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return err(new ExceptionError<>(e, type, Optional.empty()));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link ExceptionError} with a message prefix.
	 *
	 * @param e the exception to wrap
	 * @param msgPrefix optional prefix prepended to the message
	 * @param <E> the exception type
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 * @deprecated Use {@link #fail(Exception)} combined with {@link AnyResult#withContext(String, Object...)}.
	 */
	@Deprecated(forRemoval = true)
	static <E extends Exception, O> @NonNull Result<O> fail(@NonNull final E e, @Nullable final String msgPrefix) {
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return err(new ExceptionError<>(e, type, Optional.ofNullable(msgPrefix)));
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
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return err(new EnumError<>(e, type, Optional.empty()));
	}

	/**
	 * Create a failed {@link Result} wrapping an {@link EnumError} with detail text.
	 *
	 * @param e the enum constant representing the error
	 * @param msgDetails optional additional detail text
	 * @param <E> the enum type
	 * @param <O> the success value type of the returned {@link Result}
	 * @return a failed {@link Result}
	 * @deprecated Use {@link #fail(Enum)} combined with {@link AnyResult#withContext(String, Object...)}.
	 */
	@Deprecated(forRemoval = true)
	static <E extends Enum<E>, O> @NonNull Result<O> fail(@NonNull final E e, @Nullable final String msgDetails) {
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return err(new EnumError<>(e, type, Optional.ofNullable(msgDetails)));
	}
	/* *******************************************************************************/

	/**
	 * Create a {@link StringError} from a message (and optional format arguments).
	 *
	 * @param errorMessage a {@link String#formatted(Object...)} format string
	 * @param args optional format arguments
	 * @return a new {@link StringError}
	 */
	static @NonNull AnyError from(@NonNull @PrintFormat final String errorMessage, final Object... args) {
		return new StringError(errorMessage, args);
	}

	/**
	 * Create an {@link ErrorList} from a list of string error messages.
	 *
	 * @param errorMessages the list of error messages
	 * @return a new {@link ErrorList}
	 */
	static @NonNull AnyError from(@NonNull final List<String> errorMessages) {
		return new ErrorList(errorMessages.stream().map(AnyError::from).toList());
	}

	/**
	 * Create an {@link ExceptionError} from an exception.
	 *
	 * @param e the exception to wrap
	 * @param <E> the exception type
	 * @return a new {@link ExceptionError}
	 */
	static <E extends Exception> @NonNull AnyError from(@NonNull final E e) {
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return new ExceptionError<>(e, type, Optional.empty());
	}

	/**
	 * Create an {@link ExceptionError} from an exception and an optional message prefix.
	 *
	 * @param e the exception to wrap
	 * @param msgPrefix optional prefix prepended to the message
	 * @param <E> the exception type
	 * @return a new {@link ExceptionError}
	 * @deprecated Use {@link #from(Exception)} combined with {@link #withContext(String, Object...)}.
	 */
	@Deprecated(forRemoval = true)
	static <E extends Exception> @NonNull AnyError from(@NonNull final E e, @Nullable final String msgPrefix) {
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return new ExceptionError<>(e, type, Optional.ofNullable(msgPrefix));
	}

	/**
	 * Create an {@link EnumError} from an enum constant.
	 *
	 * @param e the enum constant representing the error
	 * @param <E> the enum type
	 * @return a new {@link EnumError}
	 */
	static <E extends Enum<E>> @NonNull AnyError from(@NonNull final E e) {
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return new EnumError<>(e, type, Optional.empty());
	}

	/**
	 * Create an {@link EnumError} from an enum constant and optional detail text.
	 *
	 * @param e the enum constant representing the error
	 * @param msgDetails optional additional detail text
	 * @param <E> the enum type
	 * @return a new {@link EnumError}
	 * @deprecated Use {@link #from(Enum)} combined with {@link #withContext(String, Object...)}.
	 */
	@Deprecated(forRemoval = true)
	static <E extends Enum<E>> @NonNull AnyError from(@NonNull final E e, @Nullable final String msgDetails) {
		@SuppressWarnings("unchecked")
		final Class<E> type = (Class<E>) e.getClass();
		return new EnumError<>(e, type, Optional.ofNullable(msgDetails));
	}

	/**
	 * Create an {@link ErrorList} combining the supplied errors.
	 *
	 * @param errors the errors to combine
	 * @return a new {@link ErrorList}
	 */
	static @NonNull AnyError joined(@NonNull final AnyError... errors) {
		return new ErrorList(List.of(errors));
	}

	/**
	 * Create an {@link ErrorList} combining the supplied list of errors.
	 *
	 * @param errors the list of errors to combine
	 * @return a new {@link ErrorList}
	 */
	static @NonNull AnyError joined(@NonNull final List<AnyError> errors) {
		return new ErrorList(errors);
	}

	/* *******************************************************************************/

	/**
	 * An {@link AnyError} wrapping another {@link AnyError} with a contextual prefix message.
	 *
	 * @param context the contextual description prepended to {@code err.message()}
	 * @param err the underlying error
	 */
	record ErrorWithContext(@NonNull String context, @NonNull AnyError err) implements AnyError {
		@Override public @NotNull String message() {
			return context + ": " + err.message();
		}
		@Override public @NonNull Exception except() {
			if (err instanceof ExceptionError<?> x) {
				return new RuntimeException(context, x.error);
			}
			return new RuntimeException(message());
		}
		@Override public @NonNull RuntimeException exceptUnchecked() {
			if (err instanceof ExceptionError<?> x) {
				return new RuntimeException(context, x.error);
			}
			return new RuntimeException(message());
		}
	}

	/**
	 * An {@link AnyError} aggregating multiple {@link AnyError} instances.
	 *
	 * @param errors the list of aggregated errors
	 */
	record ErrorList(@NonNull List<AnyError> errors) implements AnyError {
		/** Create an empty {@code ErrorList}. */
		public ErrorList() {
			this(List.of());
		}
		@Override public @NonNull String message() {
			return errors.stream()
					.map(AnyError::message)
					.collect(Collectors.joining("\n"));
		}
		@Override
		public @NonNull ErrorList join(@Nullable final AnyError that) {
			if (that == null) return this;
			if (that instanceof ErrorList thatList) {
				return new ErrorList(Data.append(errors, thatList.errors));
			} else {
				return new ErrorList(Data.append(errors, that));
			}
		}
	}

	/**
	 * An {@link AnyError} carrying a plain string message.
	 *
	 * @param message the error message
	 */
	record StringError(@NonNull String message) implements AnyError {
		/**
		 * Create a {@code StringError} by formatting {@code errorMessage} with {@code args} when {@code args} is non-empty.
		 *
		 * @param errorMessage a {@link String#formatted(Object...)} format string
		 * @param args optional format arguments
		 */
		public StringError(@NonNull @PrintFormat final String errorMessage, final Object... args) {
			this(args == null || args.length == 0 ? errorMessage : errorMessage.formatted(args));
		}
		@Override public @NonNull String toString() { return message; }
	}

	/**
	 * An {@link AnyError} wrapping a caught {@link Exception}.
	 *
	 * @param error the wrapped exception
	 * @param type the runtime class of {@code error}
	 * @param msgPrefix deprecated optional prefix prepended to {@link #message()}
	 * @param <E> the exception type
	 */
	record ExceptionError<E extends Exception>(
			@NonNull E error,
			@NonNull Class<E> type,
			@Deprecated(forRemoval = true)
			@NonNull Optional<String> msgPrefix
	) implements AnyError {
		/**
		 * Create an {@code ExceptionError} wrapping {@code x} with no message prefix.
		 *
		 * @param x the exception to wrap
		 */
		@SuppressWarnings("unchecked")
		public ExceptionError(@NonNull final Exception x) {
			this((E) x, (Class<E>) x.getClass(), Optional.empty());
		}
		@Override public @NonNull Exception except() { return error; }
		@Override public @NonNull RuntimeException exceptUnchecked() {
			if (error instanceof RuntimeException)
				return (RuntimeException) error;
			return msgPrefix.map(prefix -> new RuntimeException(prefix, error)).orElseGet(() -> new RuntimeException(error));
		}
		@Override public @NonNull String message() {
			final StringWriter sw = new StringWriter();
			final PrintWriter pw = new PrintWriter(sw);
			msgPrefix.ifPresent(pw::println);
			error.printStackTrace(pw);
			pw.flush();
			return sw.toString();
		}
		@Override public @NonNull String toString() { return message(); }
	}

	/**
	 * An {@link AnyError} wrapping an {@link Enum} error code.
	 *
	 * @param error the enum constant representing the error
	 * @param type the enum class
	 * @param msgDetails deprecated optional detail text appended to {@link #message()}
	 * @param <E> the enum type
	 */
	record EnumError<E extends Enum<E>>(
			@NonNull E error,
			@NonNull Class<E> type,
			@Deprecated(forRemoval = true)
			@NonNull Optional<String> msgDetails
	) implements AnyError {
		@Override public @NonNull String message() { return error.name() + msgDetails().map(s -> ": " + s).orElse(""); }
		@Override public @NonNull String toString() { return message(); }
	}
}
