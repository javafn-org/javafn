package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;

class AnyErrorExceptionTest {

    enum Code {
        INVALID,
        DENIED
    }

    record PlainCustomError(String text) implements AnyError.CustomError {
        @Override
        public String message() {
            return text;
        }
    }

    record ExceptionCustomError(String tag, Exception cause) implements AnyError.CustomError {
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
    // 0 real exceptions
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("0 exceptions: exception() is empty; toException() and toRuntimeException() create stack-traced AnyErrorException")
    void testZeroExceptions() {
        AnyError[] trees = {
                AnyError.from("plain failure"),
                AnyError.from(Code.INVALID),
                new PlainCustomError("custom failure"),
                AnyError.from("leaf").withContext("outer"),
                AnyError.joined(AnyError.from("a"), AnyError.from(Code.DENIED)).withContext("batch")
        };

        for (AnyError tree : trees) {
            assertTrue(tree.exception().isEmpty(), "exception() must be empty for " + tree);

            Exception ex = tree.toException();
            AnyErrorException aex = assertInstanceOf(AnyErrorException.class, ex);
            assertEquals(tree.message(), aex.getMessage());
            assertSame(tree, aex.error());
            assertNull(aex.getCause());
            assertEquals(0, aex.getSuppressed().length);
            assertTrue(aex.getStackTrace().length > 0, "expected real stack trace at conversion site");

            RuntimeException rex = tree.toRuntimeException();
            AnyErrorException arex = assertInstanceOf(AnyErrorException.class, rex);
            assertEquals(tree.message(), arex.getMessage());
            assertSame(tree, arex.error());
            assertTrue(arex.getStackTrace().length > 0);
        }
    }

    // -----------------------------------------------------------------------
    // Bare ExceptionError (and CustomError carrying an exception)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("bare checked ExceptionError returns original for exception()/toException() and stackless wrapper for toRuntimeException()")
    void testBareCheckedException() {
        var io = new IOException("connection reset");
        var err = AnyError.from(io);

        assertSame(io, err.exception().orElseThrow());
        assertSame(io, err.toException());

        RuntimeException rex = err.toRuntimeException();
        AnyErrorException wrapped = assertInstanceOf(AnyErrorException.class, rex);
        assertSame(io, wrapped.getCause());
        assertSame(err, wrapped.error());
        assertEquals(err.message(), wrapped.getMessage());
        assertEquals(0, wrapped.getStackTrace().length, "wrapper around real exception must be stackless");
    }

    @Test
    @DisplayName("bare unchecked ExceptionError returns the exact same RuntimeException across all three methods")
    void testBareUncheckedException() {
        var ise = new IllegalStateException("corrupt state");
        var err = AnyError.from(ise);

        assertSame(ise, err.exception().orElseThrow());
        assertSame(ise, err.toException());
        assertSame(ise, err.toRuntimeException());
    }

    @Test
    @DisplayName("CustomError overriding ownException() participates in exception()/toException()/toRuntimeException()")
    void testCustomErrorWithOwnException() {
        var sql = new SQLException("deadlock");
        var custom = new ExceptionCustomError("db", sql);

        assertSame(sql, custom.exception().orElseThrow());
        assertSame(sql, custom.toException());
        AnyErrorException rex = assertInstanceOf(AnyErrorException.class, custom.toRuntimeException());
        assertSame(sql, rex.getCause());
        assertEquals(0, rex.getStackTrace().length);

        var contextual = custom.withContext("tx-42");
        AnyErrorException obs = assertInstanceOf(AnyErrorException.class, contextual.exception().orElseThrow());
        assertEquals("tx-42", obs.getMessage());
        assertSame(sql, obs.getCause());
        assertSame(contextual, obs.error());
        assertEquals(0, obs.getStackTrace().length);
    }

    // -----------------------------------------------------------------------
    // Context chain over a single exception
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("context chain over single exception produces stackless AnyErrorException with context message and original cause")
    void testContextChainOverSingleException() {
        var io = new IOException("permission denied");
        var err = AnyError.from(io)
                .withContext("opening config.yaml")
                .withContext("starting service");

        // Observation: stackless wrapper carrying context chain (not duplicating leaf message) and original cause
        AnyErrorException observed = assertInstanceOf(AnyErrorException.class, err.exception().orElseThrow());
        assertEquals("starting service: opening config.yaml", observed.getMessage());
        assertSame(io, observed.getCause());
        assertSame(err, observed.error());
        assertEquals(0, observed.getStackTrace().length);
        assertEquals(0, observed.getSuppressed().length);

        // Throw conversion: same shape (stackless AnyErrorException is already a RuntimeException)
        AnyErrorException thrown = assertInstanceOf(AnyErrorException.class, err.toException());
        assertEquals("starting service: opening config.yaml", thrown.getMessage());
        assertSame(io, thrown.getCause());
        assertSame(err, thrown.error());
        assertEquals(0, thrown.getStackTrace().length);

        AnyErrorException unchecked = assertInstanceOf(AnyErrorException.class, err.toRuntimeException());
        assertEquals("starting service: opening config.yaml", unchecked.getMessage());
        assertSame(io, unchecked.getCause());
        assertEquals(0, unchecked.getStackTrace().length);
    }

    // -----------------------------------------------------------------------
    // ErrorList with 1 exception + non-exception siblings
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("ErrorList with 1 bare exception + non-exception siblings: exception() unwraps it, toException() uses Suppressed")
    void testErrorListSingleBareException() {
        var io = new IOException("timeout");
        var tree = AnyError.joined(
                AnyError.from("validation warning"),
                AnyError.from(io),
                AnyError.from(Code.INVALID)
        );

        // Observation returns the sole real exception directly (no context on it)
        assertSame(io, tree.exception().orElseThrow());

        // Throw conversion preserves full tree message and attaches real exception as Suppressed
        AnyErrorException thrown = assertInstanceOf(AnyErrorException.class, tree.toException());
        assertEquals(tree.message(), thrown.getMessage());
        assertSame(tree, thrown.error());
        assertNull(thrown.getCause());
        assertEquals(0, thrown.getStackTrace().length);
        assertEquals(1, thrown.getSuppressed().length);
        assertSame(io, thrown.getSuppressed()[0]);

        // toRuntimeException() returns the same shape
        AnyErrorException unchecked = assertInstanceOf(AnyErrorException.class, tree.toRuntimeException());
        assertEquals(tree.message(), unchecked.getMessage());
        assertNull(unchecked.getCause());
        assertEquals(1, unchecked.getSuppressed().length);
        assertSame(io, unchecked.getSuppressed()[0]);
    }

    @Test
    @DisplayName("contextual ErrorList with 1 contextual exception: exception() combines full context path; toException() uses relative context on Suppressed")
    void testContextualErrorListSingleContextualException() {
        var io = new IOException("eof");
        var childErr = AnyError.from(io).withContext("reading header");
        var tree = AnyError.joined(
                AnyError.from("bad checksum"),
                childErr
        ).withContext("loading archive");

        // Observation combines outer + inner context into one stackless wrapper with io as cause
        AnyErrorException observed = assertInstanceOf(AnyErrorException.class, tree.exception().orElseThrow());
        assertEquals("loading archive: reading header", observed.getMessage());
        assertSame(io, observed.getCause());
        assertSame(tree, observed.error());
        assertEquals(0, observed.getStackTrace().length);
        assertEquals(0, observed.getSuppressed().length);

        // Throw conversion uses full tree message on outer and attaches child-relative context wrapper as Suppressed
        AnyErrorException thrown = assertInstanceOf(AnyErrorException.class, tree.toException());
        assertEquals(tree.message(), thrown.getMessage());
        assertSame(tree, thrown.error());
        assertNull(thrown.getCause());
        assertEquals(0, thrown.getStackTrace().length);
        assertEquals(1, thrown.getSuppressed().length);

        AnyErrorException suppressed = assertInstanceOf(AnyErrorException.class, thrown.getSuppressed()[0]);
        assertEquals("reading header", suppressed.getMessage());
        assertSame(io, suppressed.getCause());
        assertSame(childErr, suppressed.error());
        assertEquals(0, suppressed.getStackTrace().length);
    }

    // -----------------------------------------------------------------------
    // ErrorList with 2+ real exceptions (unlabeled & contextual, flat & nested)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("unlabeled ErrorList with 2+ exceptions uses count header for exception() and tree message for toException(), all peers Suppressed")
    void testUnlabeledErrorListMultipleExceptions() {
        var io = new IOException("disk full");
        var sql = new SQLException("constraint violation");
        var iae = new IllegalArgumentException("bad id");

        var sqlCtx = AnyError.from(sql).withContext("inserting row");
        var tree = AnyError.joined(
                AnyError.from(io),
                AnyError.from("non-exception sibling"),
                AnyError.joined(sqlCtx, AnyError.from(iae).withContext("parsing").withContext("step 2"))
        );

        // Observation
        AnyErrorException obs = assertInstanceOf(AnyErrorException.class, tree.exception().orElseThrow());
        assertEquals("3 exceptions occurred", obs.getMessage());
        assertSame(tree, obs.error());
        assertNull(obs.getCause());
        assertEquals(0, obs.getStackTrace().length);
        assertEquals(3, obs.getSuppressed().length);

        assertSame(io, obs.getSuppressed()[0]);

        AnyErrorException sup1 = assertInstanceOf(AnyErrorException.class, obs.getSuppressed()[1]);
        assertEquals("inserting row", sup1.getMessage());
        assertSame(sql, sup1.getCause());
        assertSame(sqlCtx, sup1.error());
        assertEquals(0, sup1.getStackTrace().length);

        AnyErrorException sup2 = assertInstanceOf(AnyErrorException.class, obs.getSuppressed()[2]);
        assertEquals("step 2: parsing", sup2.getMessage());
        assertSame(iae, sup2.getCause());
        assertEquals(0, sup2.getStackTrace().length);

        // Throw conversion
        AnyErrorException thrown = assertInstanceOf(AnyErrorException.class, tree.toException());
        assertEquals(tree.message(), thrown.getMessage());
        assertSame(tree, thrown.error());
        assertNull(thrown.getCause());
        assertEquals(0, thrown.getStackTrace().length);
        assertEquals(3, thrown.getSuppressed().length);
        assertSame(io, thrown.getSuppressed()[0]);
        assertSame(sql, thrown.getSuppressed()[1].getCause());
        assertSame(iae, thrown.getSuppressed()[2].getCause());
    }

    @Test
    @DisplayName("contextual ErrorList with 2+ exceptions includes outer context in observation header and relative contexts on Suppressed")
    void testContextualErrorListMultipleExceptions() {
        var ex1 = new IOException("node-1 unreachable");
        var ex2 = new IOException("node-2 unreachable");

        var tree = AnyError.joined(
                AnyError.from(ex1).withContext("node-1"),
                AnyError.from(ex2)
        ).withContext("syncing cluster").withContext("scheduled job");

        // Observation header combines outer contexts + count
        AnyErrorException obs = assertInstanceOf(AnyErrorException.class, tree.exception().orElseThrow());
        assertEquals("scheduled job: syncing cluster (2 exceptions)", obs.getMessage());
        assertSame(tree, obs.error());
        assertNull(obs.getCause());
        assertEquals(0, obs.getStackTrace().length);
        assertEquals(2, obs.getSuppressed().length);

        AnyErrorException sup0 = assertInstanceOf(AnyErrorException.class, obs.getSuppressed()[0]);
        assertEquals("node-1", sup0.getMessage());
        assertSame(ex1, sup0.getCause());
        assertEquals(0, sup0.getStackTrace().length);
        assertSame(ex2, obs.getSuppressed()[1]);

        // Throw conversion carries full rendered tree message
        AnyErrorException thrown = assertInstanceOf(AnyErrorException.class, tree.toException());
        assertEquals(tree.message(), thrown.getMessage());
        assertNull(thrown.getCause());
        assertEquals(2, thrown.getSuppressed().length);
        assertEquals("node-1", thrown.getSuppressed()[0].getMessage());
        assertSame(ex1, thrown.getSuppressed()[0].getCause());
        assertSame(ex2, thrown.getSuppressed()[1]);
    }

    // -----------------------------------------------------------------------
    // AnyErrorException constructor & deprecated compatibility delegates
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("AnyErrorException constructor rejects null AnyError and exposes error()")
    void testAnyErrorExceptionConstructor() {
        assertThrows(NullPointerException.class, () -> new AnyErrorException(null));

        var err = AnyError.from("boom");
        var aex = new AnyErrorException(err);
        assertSame(err, aex.error());
        assertEquals("boom", aex.getMessage());
        assertTrue(aex.getStackTrace().length > 0);
    }

    @Test
    @SuppressWarnings("removal")
    @DisplayName("deprecated except(), exceptUnchecked(), and 2-arg from()/fail() delegate cleanly")
    void testDeprecatedCompatibility() {
        var checked = new IOException("disk");
        var errChecked = AnyError.from(checked);
        assertSame(checked, errChecked.except());
        AnyErrorException unchecked = assertInstanceOf(AnyErrorException.class, errChecked.exceptUnchecked());
        assertSame(checked, unchecked.getCause());
        assertEquals(0, unchecked.getStackTrace().length);

        var strErr = AnyError.from("just a message");
        assertInstanceOf(AnyErrorException.class, strErr.except());
        assertInstanceOf(AnyErrorException.class, strErr.exceptUnchecked());

        // Legacy 2-arg from(Exception, String) & fail(Exception, String)
        var withPrefix = AnyError.from(checked, "reading file");
        assertEquals("reading file: IOException: disk", withPrefix.message());
        assertSame(checked, withPrefix.exception().orElseThrow().getCause());
        assertInstanceOf(AnyError.ExceptionError.class, AnyError.from(checked, null));
        assertEquals("reading file: IOException: disk", assertErr(AnyError.fail(checked, "reading file")).message());

        // Legacy 2-arg from(Enum, String) & fail(Enum, String)
        var withDetails = AnyError.from(Code.DENIED, "missing role");
        assertEquals("missing role: DENIED", withDetails.message());
        assertInstanceOf(AnyError.EnumError.class, AnyError.from(Code.DENIED, null));
        assertEquals("missing role: DENIED", assertErr(AnyError.fail(Code.DENIED, "missing role")).message());
    }
}
