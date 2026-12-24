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

class AnyErrorTest {

    enum TestError {
        FILE_NOT_FOUND,
        ACCESS_DENIED {
            @Override
            public String toString() {
                return "custom-access-denied";
            }
        }
    }

    record DomainError(int httpStatus, String detail) implements AnyError.CustomError {
        @Override
        public String message() {
            return "[" + httpStatus + "] " + detail;
        }
    }

    // -----------------------------------------------------------------------
    // Leaf construction: StringError, ExceptionError, EnumError, CustomError
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("StringError captures plain and formatted messages and delegates toString()")
    void testStringError() {
        var plain = AnyError.from("simple error");
        assertInstanceOf(AnyError.StringError.class, plain);
        assertEquals("simple error", plain.message());
        assertEquals("simple error", plain.toString());
        assertTrue(plain.ownException().isEmpty());

        var formatted = AnyError.from("code %d: %s", 404, "missing");
        assertEquals("code 404: missing", formatted.message());
        assertEquals("code 404: missing", formatted.toString());

        assertThrows(NullPointerException.class, () -> new AnyError.StringError(null));
    }

    @Test
    @DisplayName("ExceptionError formats simple class name with optional message and delegates toString()")
    void testExceptionError() {
        var withMsg = new IllegalArgumentException("invalid argument");
        var errWithMsg = AnyError.from(withMsg);
        assertInstanceOf(AnyError.ExceptionError.class, errWithMsg);
        assertSame(withMsg, errWithMsg.error());
        assertSame(withMsg, errWithMsg.ownException().orElseThrow());
        assertEquals("IllegalArgumentException: invalid argument", errWithMsg.message());
        assertEquals(errWithMsg.message(), errWithMsg.toString());

        var nullMsg = new IOException();
        var errNullMsg = AnyError.from(nullMsg);
        assertEquals("IOException", errNullMsg.message());

        var blankMsg = new IOException("   ");
        var errBlankMsg = AnyError.from(blankMsg);
        assertEquals("IOException", errBlankMsg.message());

        var anonEx = new Exception("anonymous boom") {};
        var errAnon = AnyError.from(anonEx);
        assertEquals(anonEx.getClass().getName() + ": anonymous boom", errAnon.message());

        assertThrows(NullPointerException.class, () -> new AnyError.ExceptionError(null));
    }

    @Test
    @DisplayName("EnumError captures enum, exposes declaring class via type(), and delegates toString()")
    void testEnumError() {
        var err = AnyError.from(TestError.FILE_NOT_FOUND);
        assertInstanceOf(AnyError.EnumError.class, err);
        assertEquals(TestError.FILE_NOT_FOUND, err.error());
        assertEquals(TestError.class, err.type());
        assertEquals("FILE_NOT_FOUND", err.message());
        assertEquals("FILE_NOT_FOUND", err.toString());
        assertTrue(err.ownException().isEmpty());

        // Enum constant with a class body should still report the declaring enum class via type()
        var bodyErr = AnyError.from(TestError.ACCESS_DENIED);
        assertEquals(TestError.class, bodyErr.type());
        assertEquals("ACCESS_DENIED", bodyErr.message());

        assertThrows(NullPointerException.class, () -> new AnyError.EnumError<>(null));
    }

    @Test
    @DisplayName("CustomError acts as a LeafError and composes with context, joined, joining, and fail")
    void testCustomError() {
        var domain = new DomainError(403, "forbidden resource");
        assertInstanceOf(AnyError.LeafError.class, domain);
        assertEquals("[403] forbidden resource", domain.message());
        assertTrue(domain.ownException().isEmpty());
        assertEquals(List.of(domain), domain.walk().toList());

        var contextual = domain.withContext("while loading dataset %s", "ds-1");
        assertEquals("while loading dataset ds-1: [403] forbidden resource", contextual.message());

        var grouped = AnyError.joined(domain, AnyError.from("secondary failure"));
        assertInstanceOf(AnyError.ErrorList.class, grouped);
        assertEquals("[403] forbidden resource\nsecondary failure", grouped.message());

        assertSame(domain, assertErr(domain.fail()));
    }

    // -----------------------------------------------------------------------
    // ErrorWithContext
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("ErrorWithContext supports plain and formatted context and delegates toString()")
    void testErrorWithContext() {
        var base = AnyError.from("simple error");
        var plainCtx = base.withContext("critical error");
        assertInstanceOf(AnyError.ErrorWithContext.class, plainCtx);
        assertEquals("critical error: simple error", plainCtx.message());
        assertEquals(plainCtx.message(), plainCtx.toString());

        var formattedCtx = base.withContext("stage %d (%s)", 2, "ingest");
        assertEquals("stage 2 (ingest): simple error", formattedCtx.message());

        assertThrows(NullPointerException.class, () -> new AnyError.ErrorWithContext(null, base));
        assertThrows(NullPointerException.class, () -> new AnyError.ErrorWithContext("ctx", null));
    }

    // -----------------------------------------------------------------------
    // ErrorList invariants & AnyError.from(List<String>)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("ErrorList enforces >= 2 elements, makes a defensive immutable copy, and delegates toString()")
    void testErrorListInvariants() {
        assertThrows(NullPointerException.class, () -> new AnyError.ErrorList(null));
        assertThrows(IllegalArgumentException.class, () -> new AnyError.ErrorList(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new AnyError.ErrorList(List.of(AnyError.from("only one"))));

        var mutable = new ArrayList<AnyError>();
        mutable.add(AnyError.from("err1"));
        mutable.add(AnyError.from("err2"));
        var list = new AnyError.ErrorList(mutable);

        // Mutating original list does not affect ErrorList
        mutable.add(AnyError.from("err3"));
        assertEquals(2, list.errors().size());
        assertEquals("err1\nerr2", list.message());
        assertEquals(list.message(), list.toString());

        // Returned list is unmodifiable
        assertThrows(UnsupportedOperationException.class, () -> list.errors().add(AnyError.from("err4")));
    }

    @Test
    @DisplayName("AnyError.from(List<String>) rejects empty, unwraps single, and groups multiple")
    void testFromStringList() {
        assertThrows(IllegalArgumentException.class, () -> AnyError.from(List.of()));

        var single = AnyError.from(List.of("only one"));
        assertInstanceOf(AnyError.StringError.class, single);
        assertEquals("only one", single.message());

        var multiple = AnyError.from(List.of("err1", "err2"));
        assertInstanceOf(AnyError.ErrorList.class, multiple);
        assertEquals("err1\nerr2", multiple.message());
    }

    // -----------------------------------------------------------------------
    // Structural composition: joined(...) and joining()
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("joined(...) rejects empty, unwraps single element, and wraps 2+ without flattening nested ErrorLists")
    void testJoined() {
        assertThrows(IllegalArgumentException.class, () -> AnyError.joined(List.of()));
        assertThrows(IllegalArgumentException.class, () -> AnyError.joined());
        assertThrows(NullPointerException.class, () -> AnyError.joined((List<AnyError>) null));
        assertThrows(NullPointerException.class, () -> AnyError.joined((AnyError[]) null));

        var e1 = AnyError.from("e1");
        var e2 = AnyError.from("e2");
        var e3 = AnyError.from("e3");

        // Single element unwraps to the exact same instance
        assertSame(e1, AnyError.joined(e1));
        assertSame(e1, AnyError.joined(List.of(e1)));

        // Multiple elements wrap in ErrorList
        var inner = AnyError.joined(e1, e2);
        var innerList = assertInstanceOf(AnyError.ErrorList.class, inner);
        assertEquals(List.of(e1, e2), innerList.errors());

        // Nested ErrorList is preserved structurally (not flattened)
        var outer = AnyError.joined(inner, e3);
        var outerList = assertInstanceOf(AnyError.ErrorList.class, outer);
        assertEquals(2, outerList.errors().size());
        assertSame(inner, outerList.errors().get(0));
        assertSame(e3, outerList.errors().get(1));
    }

    @Test
    @DisplayName("joining() collects empty, single, multiple, nested, and parallel streams accurately")
    void testJoiningCollector() {
        assertEquals(Optional.empty(), Stream.<AnyError>empty().collect(AnyError.joining()));

        var e1 = AnyError.from("e1");
        var single = Stream.of(e1).collect(AnyError.joining());
        assertTrue(single.isPresent());
        assertSame(e1, single.get());

        var e2 = AnyError.from("e2");
        var nested = AnyError.joined(AnyError.from("n1"), AnyError.from("n2"));
        var multi = Stream.<AnyError>of(e1, nested, e2).collect(AnyError.joining()).orElseThrow();
        var multiList = assertInstanceOf(AnyError.ErrorList.class, multi);
        assertEquals(3, multiList.errors().size());
        assertSame(nested, multiList.errors().get(1));

        // Parallel stream exercises the collector's combiner and preserves encounter order
        var parallelResult = IntStream.range(0, 64)
                .parallel()
                .<AnyError>mapToObj(i -> AnyError.from("err-" + i))
                .collect(AnyError.joining())
                .orElseThrow();
        var parallelList = assertInstanceOf(AnyError.ErrorList.class, parallelResult);
        assertEquals(64, parallelList.errors().size());
        assertEquals("err-0", parallelList.errors().get(0).message());
        assertEquals("err-63", parallelList.errors().get(63).message());
    }

    // -----------------------------------------------------------------------
    // fold(...) and fail* helpers
    // -----------------------------------------------------------------------

    @Test
    @SuppressWarnings("removal")
    @DisplayName("deprecated fold aggregates errors across all Result types, unwrapping a single error")
    void testFold() {
        assertOk(AnyError.fold());
        assertOk(AnyError.fold(List.of()));
        assertOk(AnyError.fold(Result.ok("1"), IntResult.ok(2), VoidResult.ok()));

        // Single Err returns that exact AnyError unwrapped
        var singleErr = AnyError.from("sole failure");
        var resSingle = AnyError.fold(Result.ok("1"), singleErr.fail(), IntResult.ok(2));
        assertSame(singleErr, assertErr(resSingle));

        // Multiple Errs across different Result variants
        var resMixed = AnyError.fold(
                Result.ok("1"),
                Result.<String>err("err2"),
                IntResult.err("err3"),
                LongResult.ok(4L),
                DoubleResult.err("err5"),
                VoidResult.err("err6")
        );
        var folded = assertInstanceOf(AnyError.ErrorList.class, assertErr(resMixed));
        assertEquals(4, folded.errors().size());
        assertEquals("err2\nerr3\nerr5\nerr6", folded.message());
    }

    @Test
    @DisplayName("static from and fail factories support formatted context messages for exceptions and enums")
    void testStaticFromAndFailWithContext() {
        var ex = new IOException("io");
        AnyError.ErrorWithContext exCtx = AnyError.from(ex, "reading '%s' (attempt %d)", "cfg.toml", 2);
        assertEquals("reading 'cfg.toml' (attempt 2): IOException: io", exCtx.message());
        assertSame(ex, exCtx.exception().orElseThrow().getCause());
        assertThrows(NullPointerException.class, () -> AnyError.from(ex, null));

        AnyError.ErrorWithContext enumCtx = AnyError.from(TestError.FILE_NOT_FOUND, "path '%s'", "/tmp/a");
        assertEquals("path '/tmp/a': FILE_NOT_FOUND", enumCtx.message());
        assertEquals(Optional.of(TestError.FILE_NOT_FOUND), enumCtx.findEnum(TestError.class));
        assertThrows(NullPointerException.class, () -> AnyError.from(TestError.FILE_NOT_FOUND, null));

        assertEquals("msg", assertErr(AnyError.fail("msg")).message());
        assertEquals("code 500", assertErr(AnyError.fail("code %d", 500)).message());
        assertEquals("m1\nm2", assertErr(AnyError.fail(List.of("m1", "m2"))).message());
        assertSame(ex, assertErr(AnyError.fail(ex)).exception().orElseThrow());
        assertEquals("reading 'cfg.toml': IOException: io",
                assertErr(AnyError.fail(ex, "reading '%s'", "cfg.toml")).message());
        assertEquals("FILE_NOT_FOUND", assertErr(AnyError.fail(TestError.FILE_NOT_FOUND)).message());
        assertEquals("path '/tmp/a': FILE_NOT_FOUND",
                assertErr(AnyError.fail(TestError.FILE_NOT_FOUND, "path '%s'", "/tmp/a")).message());
    }

    @Test
    @DisplayName("instance fail* methods wrap AnyError into each Result variant")
    void testInstanceFailMethods() {
        var err = AnyError.from("msg");
        assertSame(err, assertErr(err.fail()));
        assertSame(err, assertErr(err.failInt()));
        assertSame(err, assertErr(err.failLong()));
        assertSame(err, assertErr(err.failDouble()));
        assertSame(err, assertErr(err.failVoid()));
    }

    // -----------------------------------------------------------------------
    // Deprecated compatibility
    // -----------------------------------------------------------------------

    @Test
    @SuppressWarnings("removal")
    @DisplayName("deprecated join combines errors into flattened ErrorList")
    void testDeprecatedJoin() {
        var e1 = AnyError.from("e1");
        var e2 = AnyError.from("e2");
        var e3 = AnyError.from("e3");

        // String + String
        var res1 = e1.join(e2);
        assertEquals("e1\ne2", res1.message());
        assertInstanceOf(AnyError.ErrorList.class, res1);

        // ErrorList + String
        var res2 = res1.join(e3);
        assertEquals("e1\ne2\ne3", res2.message());

        // String + ErrorList
        var res3 = e1.join(res1);
        assertEquals("e1\ne1\ne2", res3.message());

        // ErrorList + ErrorList
        var el1 = AnyError.joined(List.of(e1, e2));
        var el2 = AnyError.joined(List.of(e2, e3));
        var res4 = el1.join(el2);
        assertEquals("e1\ne2\ne2\ne3", res4.message());

        // Join with null
        assertSame(e1, e1.join(null));
        assertSame(el1, el1.join(null));
    }
}
