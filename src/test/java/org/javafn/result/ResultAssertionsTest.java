package org.javafn.result;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultAssertionsTest {

	@Test
	void assertOkReturnsValuesForAllVariants() {
		assertEquals("hello", assertOk(Result.ok("hello")));
		assertEquals("hello", assertOk(Result.ok("hello"), "custom msg"));
		assertEquals(42, assertOk(IntResult.ok(42)));
		assertEquals(42, assertOk(IntResult.ok(42), "custom msg"));
		assertEquals(99L, assertOk(LongResult.ok(99L)));
		assertEquals(99L, assertOk(LongResult.ok(99L), "custom msg"));
		assertEquals(3.14, assertOk(DoubleResult.ok(3.14)));
		assertEquals(3.14, assertOk(DoubleResult.ok(3.14), "custom msg"));
		assertOk(VoidResult.ok());
		assertOk(VoidResult.ok(), "custom msg");
	}

	@Test
	void assertOkThrowsAssertionErrorWithoutCauseForStringError() {
		final AssertionError err = assertThrows(AssertionError.class, () -> assertOk(Result.err("bad input")));
		assertTrue(err.getMessage().contains("bad input"), err.getMessage());
		assertNull(err.getCause());

		final AssertionError withMsg = assertThrows(AssertionError.class, () -> assertOk(IntResult.err("bad int"), "parsing port"));
		assertTrue(withMsg.getMessage().contains("parsing port"), withMsg.getMessage());
		assertTrue(withMsg.getMessage().contains("bad int"), withMsg.getMessage());
		assertNull(withMsg.getCause());

		assertThrows(AssertionError.class, () -> assertOk(LongResult.err("bad long")));
		assertThrows(AssertionError.class, () -> assertOk(DoubleResult.err("bad double")));
		assertThrows(AssertionError.class, () -> assertOk(VoidResult.err("bad void")));
	}

	@Test
	void assertOkAttachesOriginalExceptionAsCauseForExceptionError() {
		final IOException io = new IOException("disk full");
		final AssertionError direct = assertThrows(AssertionError.class, () -> assertOk(Result.err(io)));
		assertSame(io, direct.getCause());

		final AssertionError wrapped = assertThrows(
				AssertionError.class,
				() -> assertOk(Result.err(io).withContext("reading manifest").withContext("loading dataset"))
		);
		assertTrue(wrapped.getCause() instanceof AnyErrorException, "Expected stackless AnyErrorException wrapper");
		assertEquals("loading dataset: reading manifest", wrapped.getCause().getMessage());
		assertEquals(0, wrapped.getCause().getStackTrace().length);
		assertSame(io, wrapped.getCause().getCause());
		assertTrue(wrapped.getMessage().contains("loading dataset"), wrapped.getMessage());
		assertTrue(wrapped.getMessage().contains("reading manifest"), wrapped.getMessage());
	}

	@Test
	void assertOkAttachesMaterializedExceptionsFromErrorList() {
		final IOException firstIo = new IOException("first failure");
		final IOException secondIo = new IOException("second failure");

		final AnyError mixedList = new AnyError.ErrorList(List.of(
				AnyError.from("string error"),
				AnyError.from(firstIo).withContext("step 2"),
				AnyError.from(secondIo)
		));
		final AssertionError fromMixed = assertThrows(AssertionError.class, () -> assertOk(Result.err(mixedList)));
		assertTrue(fromMixed.getCause() instanceof AnyErrorException, "Expected stackless AnyErrorException wrapper");
		assertEquals(0, fromMixed.getCause().getStackTrace().length);
		assertNull(fromMixed.getCause().getCause());
		final Throwable[] suppressed = fromMixed.getCause().getSuppressed();
		assertEquals(2, suppressed.length);
		assertTrue(suppressed[0] instanceof AnyErrorException);
		assertEquals("step 2", suppressed[0].getMessage());
		assertSame(firstIo, suppressed[0].getCause());
		assertSame(secondIo, suppressed[1]);
		assertTrue(fromMixed.getMessage().contains("string error"), fromMixed.getMessage());
		assertTrue(fromMixed.getMessage().contains("step 2"), fromMixed.getMessage());

		final AnyError nestedList = new AnyError.ErrorList(List.of(
				AnyError.from("outer string"),
				new AnyError.ErrorList(List.of(AnyError.from("inner string"), AnyError.from(secondIo)))
		));
		final AssertionError fromNested = assertThrows(AssertionError.class, () -> assertOk(Result.err(nestedList)));
		assertSame(secondIo, fromNested.getCause());

		final AnyError stringsOnly = new AnyError.ErrorList(List.of(
				AnyError.from("err 1"),
				AnyError.from("err 2")
		));
		final AssertionError fromStrings = assertThrows(AssertionError.class, () -> assertOk(Result.err(stringsOnly)));
		assertNull(fromStrings.getCause());
		assertTrue(fromStrings.getMessage().contains("err 1"), fromStrings.getMessage());
		assertTrue(fromStrings.getMessage().contains("err 2"), fromStrings.getMessage());
	}

	@Test
	void assertErrReturnsAnyErrorForAllVariants() {
		final AnyError err = AnyError.from("boom");
		assertSame(err, assertErr(Result.err(err)));
		assertSame(err, assertErr(Result.err(err), "custom msg"));
		assertSame(err, assertErr(IntResult.err(err)));
		assertSame(err, assertErr(LongResult.err(err)));
		assertSame(err, assertErr(DoubleResult.err(err)));
		assertSame(err, assertErr(VoidResult.err(err)));
	}

	@Test
	void assertErrThrowsAssertionErrorWhenOk() {
		final AssertionError direct = assertThrows(AssertionError.class, () -> assertErr(Result.ok("hello")));
		assertTrue(direct.getMessage().contains("Expected Err"), direct.getMessage());
		assertTrue(direct.getMessage().contains("hello"), direct.getMessage());
		assertNull(direct.getCause());

		final AssertionError withMsg = assertThrows(AssertionError.class, () -> assertErr(IntResult.ok(42), "validating input"));
		assertTrue(withMsg.getMessage().contains("validating input"), withMsg.getMessage());
		assertTrue(withMsg.getMessage().contains("42"), withMsg.getMessage());

		assertThrows(AssertionError.class, () -> assertErr(LongResult.ok(99L)));
		assertThrows(AssertionError.class, () -> assertErr(DoubleResult.ok(3.14)));
		assertThrows(AssertionError.class, () -> assertErr(VoidResult.ok()));
	}
}
