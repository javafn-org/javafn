package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

class FailureTest {

    enum TestError {
        FILE_NOT_FOUND,
        ACCESS_DENIED {
            @Override
            public String toString() {
                return "custom-access-denied";
            }
        }
    }

    record DomainError(int httpStatus, String detail) implements Failure.CustomFailure {
        @Override
        public String message() {
            return "[" + httpStatus + "] " + detail;
        }
    }

    // -----------------------------------------------------------------------
    // Leaf construction: StringFailure, ExceptionFailure, EnumFailure, CustomFailure
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("StringFailure captures plain and formatted messages and delegates toString()")
    void testStringFailure() {
        var plain = Failure.from("simple error");
        assertInstanceOf(Failure.StringFailure.class, plain);
        assertEquals("simple error", plain.message());
        assertEquals("simple error", plain.toString());
        assertTrue(plain.ownException().isEmpty());

        var formatted = Failure.from("code %d: %s", 404, "missing");
        assertEquals("code 404: missing", formatted.message());
        assertEquals("code 404: missing", formatted.toString());

        assertThrows(NullPointerException.class, () -> new Failure.StringFailure(null));
    }

    @Test
    @DisplayName("ExceptionFailure formats simple class name with optional message and delegates toString()")
    void testExceptionFailure() {
        var withMsg = new IllegalArgumentException("invalid argument");
        var errWithMsg = Failure.from(withMsg);
        assertInstanceOf(Failure.ExceptionFailure.class, errWithMsg);
        assertSame(withMsg, errWithMsg.error());
        assertSame(withMsg, errWithMsg.ownException().orElseThrow());
        assertEquals("IllegalArgumentException: invalid argument", errWithMsg.message());
        assertEquals(errWithMsg.message(), errWithMsg.toString());

        var nullMsg = new IOException();
        var errNullMsg = Failure.from(nullMsg);
        assertEquals("IOException", errNullMsg.message());

        var blankMsg = new IOException("   ");
        var errBlankMsg = Failure.from(blankMsg);
        assertEquals("IOException", errBlankMsg.message());

        var anonEx = new Exception("anonymous boom") {};
        var errAnon = Failure.from(anonEx);
        assertEquals(anonEx.getClass().getName() + ": anonymous boom", errAnon.message());

        assertThrows(NullPointerException.class, () -> new Failure.ExceptionFailure(null));
    }

    @Test
    @DisplayName("EnumFailure captures enum, exposes declaring class via type(), and delegates toString()")
    void testEnumFailure() {
        var err = Failure.from(TestError.FILE_NOT_FOUND);
        assertInstanceOf(Failure.EnumFailure.class, err);
        assertEquals(TestError.FILE_NOT_FOUND, err.error());
        assertEquals(TestError.class, err.type());
        assertEquals("FILE_NOT_FOUND", err.message());
        assertEquals("FILE_NOT_FOUND", err.toString());
        assertTrue(err.ownException().isEmpty());

        // Enum constant with a class body should still report the declaring enum class via type()
        var bodyErr = Failure.from(TestError.ACCESS_DENIED);
        assertEquals(TestError.class, bodyErr.type());
        assertEquals("ACCESS_DENIED", bodyErr.message());

        assertThrows(NullPointerException.class, () -> new Failure.EnumFailure<>(null));
    }

    @Test
    @DisplayName("CustomFailure acts as a LeafFailure and composes with context, joined, joining, and fail")
    void testCustomFailure() {
        var domain = new DomainError(403, "forbidden resource");
        assertInstanceOf(Failure.LeafFailure.class, domain);
        assertEquals("[403] forbidden resource", domain.message());
        assertTrue(domain.ownException().isEmpty());
        assertEquals(List.of(domain), domain.walk().toList());

        var contextual = domain.withContext("while loading dataset %s", "ds-1");
        assertEquals("while loading dataset ds-1: [403] forbidden resource", contextual.message());

        var grouped = Failure.joined(domain, Failure.from("secondary failure"));
        assertInstanceOf(Failure.FailureSet.class, grouped);
        assertEquals("[403] forbidden resource\nsecondary failure", grouped.message());

        assertSame(domain, assertErr(domain.fail()));
    }

    // -----------------------------------------------------------------------
    // ContextualFailure
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("ContextualFailure supports plain and formatted context and delegates toString()")
    void testContextualFailure() {
        var base = Failure.from("simple error");
        var plainCtx = base.withContext("critical error");
        assertInstanceOf(Failure.ContextualFailure.class, plainCtx);
        assertEquals("critical error: simple error", plainCtx.message());
        assertEquals(plainCtx.message(), plainCtx.toString());

        var formattedCtx = base.withContext("stage %d (%s)", 2, "ingest");
        assertEquals("stage 2 (ingest): simple error", formattedCtx.message());

        assertThrows(NullPointerException.class, () -> new Failure.ContextualFailure(null, base));
        assertThrows(NullPointerException.class, () -> new Failure.ContextualFailure("ctx", null));
    }

    // -----------------------------------------------------------------------
    // FailureSet invariants & Failure.from(List<String>)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("FailureSet enforces >= 2 elements, makes a defensive immutable copy, and delegates toString()")
    void testFailureSetInvariants() {
        assertThrows(NullPointerException.class, () -> new Failure.FailureSet((List<Failure>) null));
        assertThrows(IllegalArgumentException.class, () -> new Failure.FailureSet(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Failure.FailureSet(List.of(Failure.from("only one"))));

        var mutable = new ArrayList<Failure>();
        mutable.add(Failure.from("err1"));
        mutable.add(Failure.from("err2"));
        var list = new Failure.FailureSet(mutable);

        // Mutating original list does not affect FailureSet
        mutable.add(Failure.from("err3"));
        assertEquals(2, list.failures().size());
        assertEquals("err1\nerr2", list.message());
        assertEquals(list.message(), list.toString());

        // Returned list is unmodifiable
        assertThrows(UnsupportedOperationException.class, () -> list.failures().add(Failure.from("err4")));
    }

    @Test
    @DisplayName("Failure.from(List<String>) rejects empty, unwraps single, and groups multiple")
    void testFromStringList() {
        assertThrows(IllegalArgumentException.class, () -> Failure.from(List.of()));

        var single = Failure.from(List.of("only one"));
        assertInstanceOf(Failure.StringFailure.class, single);
        assertEquals("only one", single.message());

        var multiple = Failure.from(List.of("err1", "err2"));
        assertInstanceOf(Failure.FailureSet.class, multiple);
        assertEquals("err1\nerr2", multiple.message());
    }

    // -----------------------------------------------------------------------
    // Structural composition: joined(...) and joining()
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("joined(...) rejects empty, unwraps single element, and wraps 2+ without flattening nested FailureSets")
    void testJoined() {
        assertThrows(IllegalArgumentException.class, () -> Failure.joined(List.of()));
        assertThrows(IllegalArgumentException.class, () -> Failure.joined());
        assertThrows(NullPointerException.class, () -> Failure.joined((List<Failure>) null));
        assertThrows(NullPointerException.class, () -> Failure.joined((Failure[]) null));

        var e1 = Failure.from("e1");
        var e2 = Failure.from("e2");
        var e3 = Failure.from("e3");

        // Single element unwraps to the exact same instance
        assertSame(e1, Failure.joined(e1));
        assertSame(e1, Failure.joined(List.of(e1)));

        // Multiple elements wrap in FailureSet
        var inner = Failure.joined(e1, e2);
        var innerList = assertInstanceOf(Failure.FailureSet.class, inner);
        assertEquals(List.of(e1, e2), innerList.failures());

        // Nested FailureSet is preserved structurally (not flattened)
        var outer = Failure.joined(inner, e3);
        var outerList = assertInstanceOf(Failure.FailureSet.class, outer);
        assertEquals(2, outerList.failures().size());
        assertSame(inner, outerList.failures().get(0));
        assertSame(e3, outerList.failures().get(1));
    }

    @Test
    @DisplayName("joining() collects empty, single, multiple, nested, and parallel streams accurately")
    void testJoiningCollector() {
        assertEquals(Optional.empty(), Stream.<Failure>empty().collect(Failure.joining()));

        var e1 = Failure.from("e1");
        var single = Stream.of(e1).collect(Failure.joining());
        assertTrue(single.isPresent());
        assertSame(e1, single.get());

        var e2 = Failure.from("e2");
        var nested = Failure.joined(Failure.from("n1"), Failure.from("n2"));
        var multi = Stream.<Failure>of(e1, nested, e2).collect(Failure.joining()).orElseThrow();
        var multiList = assertInstanceOf(Failure.FailureSet.class, multi);
        assertEquals(3, multiList.failures().size());
        assertSame(nested, multiList.failures().get(1));

        // Parallel stream exercises the collector's combiner and preserves encounter order
        var parallelResult = IntStream.range(0, 64)
                .parallel()
                .<Failure>mapToObj(i -> Failure.from("err-" + i))
                .collect(Failure.joining())
                .orElseThrow();
        var parallelList = assertInstanceOf(Failure.FailureSet.class, parallelResult);
        assertEquals(64, parallelList.failures().size());
        assertEquals("err-0", parallelList.failures().get(0).message());
        assertEquals("err-63", parallelList.failures().get(63).message());
    }

    // -----------------------------------------------------------------------
    // fold(...) and fail* helpers
    // -----------------------------------------------------------------------

    @Test
    @SuppressWarnings("removal")
    @DisplayName("deprecated fold aggregates errors across all Result types, unwrapping a single error")
    void testFold() {
        assertOk(Failure.fold());
        assertOk(Failure.fold(List.of()));
        assertOk(Failure.fold(Result.ok("1"), IntResult.ok(2), VoidResult.ok()));

        // Single Err returns that exact Failure unwrapped
        var singleErr = Failure.from("sole failure");
        var resSingle = Failure.fold(Result.ok("1"), singleErr.fail(), IntResult.ok(2));
        assertSame(singleErr, assertErr(resSingle));

        // Multiple Errs across different Result variants
        var resMixed = Failure.fold(
                Result.ok("1"),
                Result.<String>err("err2"),
                IntResult.err("err3"),
                LongResult.ok(4L),
                DoubleResult.err("err5"),
                VoidResult.err("err6")
        );
        var folded = assertInstanceOf(Failure.FailureSet.class, assertErr(resMixed));
        assertEquals(4, folded.failures().size());
        assertEquals("err2\nerr3\nerr5\nerr6", folded.message());
    }

    @Test
    @DisplayName("static from and fail factories support formatted context messages for exceptions and enums")
    void testStaticFromAndFailWithContext() {
        var ex = new IOException("io");
        Failure.ContextualFailure exCtx = Failure.from(ex, "reading '%s' (attempt %d)", "cfg.toml", 2);
        assertEquals("reading 'cfg.toml' (attempt 2): IOException: io", exCtx.message());
        assertSame(ex, exCtx.exception().orElseThrow());
        assertSame(ex, exCtx.exceptionOrNull());
        assertThrows(NullPointerException.class, () -> Failure.from(ex, null));

        Failure.ContextualFailure enumCtx = Failure.from(TestError.FILE_NOT_FOUND, "path '%s'", "/tmp/a");
        assertEquals("path '/tmp/a': FILE_NOT_FOUND", enumCtx.message());
        assertEquals(Optional.of(TestError.FILE_NOT_FOUND), enumCtx.findEnum(TestError.class));
        assertThrows(NullPointerException.class, () -> Failure.from(TestError.FILE_NOT_FOUND, null));

        assertEquals("msg", assertErr(Failure.fail("msg")).message());
        assertEquals("code 500", assertErr(Failure.fail("code %d", 500)).message());
        assertEquals("m1\nm2", assertErr(Failure.fail(List.of("m1", "m2"))).message());
        assertSame(ex, assertErr(Failure.fail(ex)).exception().orElseThrow());
        assertEquals("reading 'cfg.toml': IOException: io",
                assertErr(Failure.fail(ex, "reading '%s'", "cfg.toml")).message());
        assertEquals("FILE_NOT_FOUND", assertErr(Failure.fail(TestError.FILE_NOT_FOUND)).message());
        assertEquals("path '/tmp/a': FILE_NOT_FOUND",
                assertErr(Failure.fail(TestError.FILE_NOT_FOUND, "path '%s'", "/tmp/a")).message());
    }

    @Test
    @DisplayName("instance fail* methods wrap Failure into each Result variant")
    void testInstanceFailMethods() {
        var err = Failure.from("msg");
        assertSame(err, assertErr(err.fail()));
        assertSame(err, assertErr(err.failInt()));
        assertSame(err, assertErr(err.failLong()));
        assertSame(err, assertErr(err.failDouble()));
        assertSame(err, assertErr(err.failVoid()));
    }

}
