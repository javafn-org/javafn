package org.javafn.either;

import org.junit.jupiter.api.Test;

import static org.javafn.either.EitherAssertions.assertLeft;
import static org.javafn.either.EitherAssertions.assertRight;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EitherAssertionsTest {

	@Test
	void assertLeftAndAssertRightReturnValues() {
		assertEquals(42, assertLeft(Either.left(42)));
		assertEquals(42, assertLeft(Either.left(42), "custom msg"));
		assertEquals("hello", assertRight(Either.right("hello")));
		assertEquals("hello", assertRight(Either.right("hello"), "custom msg"));
	}

	@Test
	void assertLeftAndAssertRightThrowAssertionErrorOnWrongVariant() {
		final AssertionError leftErr = assertThrows(AssertionError.class, () -> assertLeft(Either.right("nope")));
		assertTrue(leftErr.getMessage().contains("Expected Left"), leftErr.getMessage());
		assertTrue(leftErr.getMessage().contains("nope"), leftErr.getMessage());
		assertNull(leftErr.getCause());

		final AssertionError leftWithMsg = assertThrows(AssertionError.class, () -> assertLeft(Either.right("nope"), "reading timerange"));
		assertTrue(leftWithMsg.getMessage().contains("reading timerange"), leftWithMsg.getMessage());
		assertTrue(leftWithMsg.getMessage().contains("nope"), leftWithMsg.getMessage());

		final AssertionError rightErr = assertThrows(AssertionError.class, () -> assertRight(Either.left(99)));
		assertTrue(rightErr.getMessage().contains("Expected Right"), rightErr.getMessage());
		assertTrue(rightErr.getMessage().contains("99"), rightErr.getMessage());
		assertNull(rightErr.getCause());

		final AssertionError rightWithMsg = assertThrows(AssertionError.class, () -> assertRight(Either.left(99), "reading hitrange"));
		assertTrue(rightWithMsg.getMessage().contains("reading hitrange"), rightWithMsg.getMessage());
		assertTrue(rightWithMsg.getMessage().contains("99"), rightWithMsg.getMessage());
	}
}
