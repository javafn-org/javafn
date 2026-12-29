package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link Failure#exception()}, {@link Failure#exceptionOrNull()},
 * {@link Failure#toException()}, {@link Failure#toRuntimeException()}, and {@link FailureException}.
 */
class FailureExceptionTest {

	enum Code implements Failure.CustomFailure {
		INVALID, DENIED;
		@Override public String message() { return name(); }
	}

	record PlainCustomFailure(String text) implements Failure.CustomFailure {
		@Override
		public String message() {
			return text;
		}
	}

	record ExceptionCustomFailure(String tag, Exception cause) implements Failure.CustomFailure {
		@Override
		public String message() {
			return tag + ": " + cause.getMessage();
		}

		@Override
		public Optional<Exception> ownException() {
			return Optional.of(cause);
		}
	}

	// -----------------------------------------------------------------------
	// 0 exceptions
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("0 exceptions: exception() is empty, exceptionOrNull() is null; toException()/toRuntimeException() create stack-traced FailureException")
	void testZeroExceptions() {
		final Failure[] trees = {
				Failure.from("plain failure"),
				Code.INVALID,
				new PlainCustomFailure("custom leaf"),
				Failure.from("leaf").withContext("outer"),
				Failure.joined(Failure.from("a"), Code.DENIED).withContext("batch")
		};

		for (final Failure tree : trees) {
			assertTrue(tree.exception().isEmpty(), () -> "Expected empty exception() for: " + tree);
			assertNull(tree.exceptionOrNull(), () -> "Expected null exceptionOrNull() for: " + tree);

			final Exception ex = tree.toException();
			final FailureException fex = assertInstanceOf(FailureException.class, ex);
			assertEquals(tree.message(), fex.getMessage());
			assertSame(tree, fex.failure());
			assertNull(fex.getCause());
			assertEquals(0, fex.getSuppressed().length);
			assertTrue(fex.getStackTrace().length > 0, "Expected populated stack trace for pure non-exception Failure");

			final RuntimeException rex = tree.toRuntimeException();
			final FailureException frex = assertInstanceOf(FailureException.class, rex);
			assertEquals(tree.message(), frex.getMessage());
			assertSame(tree, frex.failure());
			assertTrue(frex.getStackTrace().length > 0);
		}
	}

	// -----------------------------------------------------------------------
	// 1 exception — bare leaf (checked vs unchecked vs CustomFailure)
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("bare checked ExceptionFailure returns original for exception()/exceptionOrNull()/toException() and stackless wrapper for toRuntimeException()")
	void testBareCheckedException() {
		final var io = new IOException("disk full");
		final var err = Failure.from(io);

		assertSame(io, err.exception().orElseThrow());
		assertSame(io, err.exceptionOrNull());
		assertSame(io, err.toException());

		final RuntimeException rex = err.toRuntimeException();
		final FailureException wrapped = assertInstanceOf(FailureException.class, rex);
		assertEquals(err.message(), wrapped.getMessage());
		assertSame(io, wrapped.getCause());
		assertSame(err, wrapped.failure());
		assertEquals(0, wrapped.getStackTrace().length);
		assertEquals(0, wrapped.getSuppressed().length);
	}

	@Test
	@DisplayName("bare unchecked ExceptionFailure returns the exact same RuntimeException across all four methods")
	void testBareUncheckedException() {
		final var ise = new IllegalStateException("bad state");
		final var err = Failure.from(ise);

		assertSame(ise, err.exception().orElseThrow());
		assertSame(ise, err.exceptionOrNull());
		assertSame(ise, err.toException());
		assertSame(ise, err.toRuntimeException());
	}

	@Test
	@DisplayName("CustomFailure overriding ownException() participates in exception()/exceptionOrNull()/toException()/toRuntimeException()")
	void testCustomFailureWithOwnException() {
		final var sql = new SQLException("deadlock");
		final var custom = new ExceptionCustomFailure("db", sql);

		assertSame(sql, custom.exception().orElseThrow());
		assertSame(sql, custom.exceptionOrNull());
		assertSame(sql, custom.toException());
		final FailureException rex = assertInstanceOf(FailureException.class, custom.toRuntimeException());
		assertSame(sql, rex.getCause());
		assertEquals(0, rex.getStackTrace().length);

		// With context: observation unwraps the single real exception; toException wraps stacklessly with context
		final var contextual = custom.withContext("saving order");
		assertSame(sql, contextual.exception().orElseThrow());
		assertSame(sql, contextual.exceptionOrNull());

		final FailureException thrown = assertInstanceOf(FailureException.class, contextual.toException());
		assertEquals("saving order", thrown.getMessage());
		assertSame(sql, thrown.getCause());
		assertEquals(0, thrown.getStackTrace().length);
		assertSame(contextual, thrown.failure());
	}

	// -----------------------------------------------------------------------
	// 1 exception — wrapped in ContextualFailure chain
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("context chain over single exception: exception()/exceptionOrNull() unwrap original; toException() wraps stacklessly with context")
	void testContextChainOverSingleException() {
		final var io = new IOException("connection reset");
		final var err = Failure.from(io)
				.withContext("reading manifest")
				.withContext("loading dataset");

		// Observation: context is already in err.message(), so exception()/exceptionOrNull() return the exact IOException
		assertSame(io, err.exception().orElseThrow());
		assertSame(io, err.exceptionOrNull());

		// Throw conversion: stackless FailureException carrying the context chain and original cause
		final FailureException thrown = assertInstanceOf(FailureException.class, err.toException());
		assertEquals("loading dataset: reading manifest", thrown.getMessage());
		assertSame(io, thrown.getCause());
		assertEquals(0, thrown.getStackTrace().length);
		assertEquals(0, thrown.getSuppressed().length);
		assertSame(err, thrown.failure());

		final FailureException unchecked = assertInstanceOf(FailureException.class, err.toRuntimeException());
		assertEquals("loading dataset: reading manifest", unchecked.getMessage());
		assertSame(io, unchecked.getCause());
		assertEquals(0, unchecked.getStackTrace().length);
	}

	// -----------------------------------------------------------------------
	// 1 exception inside a FailureSet (with non-exception siblings)
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("FailureSet with 1 bare exception + non-exception siblings: exception()/exceptionOrNull() unwrap it; toException() uses cause")
	void testFailureSetWithSingleBareException() {
		final var io = new IOException("timeout");
		final var tree = Failure.joined(
				Failure.from("validation warning"),
				Failure.from(io),
				Code.INVALID
		);

		// Observation unwraps the single real exception directly
		assertSame(io, tree.exception().orElseThrow());
		assertSame(io, tree.exceptionOrNull());

		// Throw preserves the full FailureSet message and attaches the exception as cause
		final FailureException thrown = assertInstanceOf(FailureException.class, tree.toException());
		assertEquals(tree.message(), thrown.getMessage());
		assertEquals(0, thrown.getStackTrace().length);
		assertSame(io, thrown.getCause());
		assertSame(tree, thrown.failure());
		assertEquals(0, thrown.getSuppressed().length);

		final FailureException unchecked = assertInstanceOf(FailureException.class, tree.toRuntimeException());
		assertEquals(tree.message(), unchecked.getMessage());
		assertSame(io, unchecked.getCause());
		assertEquals(0, unchecked.getSuppressed().length);
	}

	@Test
	@DisplayName("contextual FailureSet with 1 contextual exception: exception()/exceptionOrNull() unwrap it; toException() attaches relative context as cause")
	void testContextualFailureSetWithSingleContextualException() {
		final var io = new IOException("eof");
		final var childErr = Failure.from(io).withContext("reading header");
		final var tree = Failure.joined(
				Failure.from("bad checksum"),
				childErr
		).withContext("importing file");

		// Observation: context is already in tree.message(), so exception()/exceptionOrNull() return unwrapped io
		assertSame(io, tree.exception().orElseThrow());
		assertSame(io, tree.exceptionOrNull());

		// Throw: root carries full tree.message(), cause carries relative context ("reading header") -> io
		final FailureException thrown = assertInstanceOf(FailureException.class, tree.toException());
		assertEquals(tree.message(), thrown.getMessage());
		assertEquals(0, thrown.getStackTrace().length);
		assertSame(tree, thrown.failure());
		assertEquals(0, thrown.getSuppressed().length);

		final FailureException cause = assertInstanceOf(FailureException.class, thrown.getCause());
		assertEquals("reading header", cause.getMessage());
		assertSame(io, cause.getCause());
		assertEquals(0, cause.getStackTrace().length);
		assertSame(childErr, cause.failure());
	}

	// -----------------------------------------------------------------------
	// 2+ exceptions inside a FailureSet (unlabeled and contextual)
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("unlabeled FailureSet with 2+ exceptions: cause is first exception, remaining are Suppressed")
	void testMultipleExceptionsInUnlabeledFailureSet() {
		final var io = new IOException("disk full");
		final var sql = new SQLException("constraint violation");
		final var iae = new IllegalArgumentException("bad port");

		final var sqlCtx = Failure.from(sql).withContext("inserting row");
		final var tree = Failure.joined(
				Failure.from(io),
				Failure.from("non-exception sibling"),
				Failure.joined(sqlCtx, Failure.from(iae).withContext("parsing").withContext("step 2"))
		);

		// Observation: stackless aggregate with count header, cause = first, suppressed = rest
		final FailureException obs = assertInstanceOf(FailureException.class, tree.exception().orElseThrow());
		assertEquals("3 exceptions occurred", obs.getMessage());
		assertEquals(0, obs.getStackTrace().length);
		assertSame(tree, obs.failure());
		assertSame(io, obs.getCause());
		assertEquals(2, obs.getSuppressed().length);

		final FailureException sup0 = assertInstanceOf(FailureException.class, obs.getSuppressed()[0]);
		assertEquals("inserting row", sup0.getMessage());
		assertSame(sql, sup0.getCause());
		assertEquals(0, sup0.getStackTrace().length);
		assertSame(sqlCtx, sup0.failure());

		final FailureException sup1 = assertInstanceOf(FailureException.class, obs.getSuppressed()[1]);
		assertEquals("step 2: parsing", sup1.getMessage());
		assertSame(iae, sup1.getCause());
		assertEquals(0, sup1.getStackTrace().length);

		// exceptionOrNull() matches exception()
		final FailureException obsNull = assertInstanceOf(FailureException.class, tree.exceptionOrNull());
		assertEquals(obs.getMessage(), obsNull.getMessage());
		assertSame(io, obsNull.getCause());
		assertEquals(2, obsNull.getSuppressed().length);

		// Throw: root carries full tree.message(), same cause + Suppressed structure
		final FailureException thrown = assertInstanceOf(FailureException.class, tree.toException());
		assertEquals(tree.message(), thrown.getMessage());
		assertEquals(0, thrown.getStackTrace().length);
		assertSame(tree, thrown.failure());
		assertSame(io, thrown.getCause());
		assertEquals(2, thrown.getSuppressed().length);
		assertEquals("inserting row", thrown.getSuppressed()[0].getMessage());
		assertEquals("step 2: parsing", thrown.getSuppressed()[1].getMessage());
	}

	@Test
	@DisplayName("contextual FailureSet with 2+ exceptions includes outer context in header, first as cause, rest as Suppressed")
	void testMultipleExceptionsInContextualFailureSet() {
		final var ex1 = new IOException("first");
		final var ex2 = new IOException("second");

		final var tree = Failure.joined(
				Failure.from(ex1).withContext("node-1"),
				Failure.from(ex2)
		).withContext("syncing cluster").withContext("startup");

		final FailureException obs = assertInstanceOf(FailureException.class, tree.exception().orElseThrow());
		assertEquals("startup: syncing cluster (2 exceptions)", obs.getMessage());
		assertEquals(0, obs.getStackTrace().length);
		assertSame(tree, obs.failure());

		final FailureException cause = assertInstanceOf(FailureException.class, obs.getCause());
		assertEquals("node-1", cause.getMessage());
		assertSame(ex1, cause.getCause());
		assertEquals(0, cause.getStackTrace().length);

		assertEquals(1, obs.getSuppressed().length);
		assertSame(ex2, obs.getSuppressed()[0]);

		final FailureException thrown = assertInstanceOf(FailureException.class, tree.toException());
		assertEquals(tree.message(), thrown.getMessage());
		assertEquals("node-1", thrown.getCause().getMessage());
		assertSame(ex1, thrown.getCause().getCause());
		assertEquals(1, thrown.getSuppressed().length);
		assertSame(ex2, thrown.getSuppressed()[0]);
	}

	// -----------------------------------------------------------------------
	// FailureException constructor
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("FailureException constructor rejects null Failure and exposes failure()")
	void testFailureExceptionConstructor() {
		assertThrows(NullPointerException.class, () -> new FailureException(null));

		final var err = Failure.from("boom");
		final var fex = new FailureException(err);
		assertEquals("boom", fex.getMessage());
		assertSame(err, fex.failure());
		assertTrue(fex.getStackTrace().length > 0);
	}
}
