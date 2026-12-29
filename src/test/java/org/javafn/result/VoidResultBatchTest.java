package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class VoidResultBatchTest {

	@Test
	@DisplayName("empty batch has no oks and no errors")
	void testEmptyBatch() {
		final var batch = VoidResultBatch.empty();
		assertEquals(0, batch.okCount());
		assertEquals(0, batch.errorCount());
		assertEquals(0, batch.size());
		assertTrue(batch.errors().isEmpty());
		assertTrue(batch.errorCounts().isEmpty());
		assertTrue(batch.joinedError().isEmpty());
		assertFalse(batch.hasErrors());
		assertFalse(batch.hasOks());
		assertFalse(batch.isOnlyErrors());
		assertFalse(batch.isOnlyOks());
		assertFalse(batch.hasBoth());
		assertTrue(batch.fold().isOk());
	}

	@Test
	@DisplayName("collector gathers mixed VoidResults and deduplicates repeated failures")
	void testCollectorAndDeduplication() {
		final var batch = Stream.of(
				VoidResult.ok(),
				VoidResult.err(new IOException("Connection refused")),
				VoidResult.ok(),
				VoidResult.err(new IOException("Connection refused")),
				VoidResult.err("invalid token")
		).collect(VoidResultBatch.collector());

		assertEquals(2, batch.okCount());
		assertEquals(3, batch.errorCount());
		assertEquals(5, batch.size());
		assertEquals(2, batch.errors().size());
		assertTrue(batch.hasErrors());
		assertTrue(batch.hasOks());
		assertTrue(batch.hasBoth());
		assertFalse(batch.isOnlyErrors());
		assertFalse(batch.isOnlyOks());

		assertEquals(Map.of(
				Failure.from(new IOException("Connection refused")), 2,
				Failure.from("invalid token"), 1
		), batch.errorCounts());

		final Failure joined = batch.joinedError().orElseThrow();
		assertEquals("IOException: Connection refused (x2)\ninvalid token", joined.message());
		assertEquals(joined, batch.fold().optErr().orElseThrow());
	}

	@Test
	@DisplayName("only oks batch folds to VoidResult.Ok")
	void testOnlyOks() {
		final var batch = Stream.of(VoidResult.ok(), VoidResult.ok())
				.collect(VoidResultBatch.collector());

		assertEquals(2, batch.okCount());
		assertEquals(0, batch.errorCount());
		assertEquals(2, batch.size());
		assertTrue(batch.isOnlyOks());
		assertFalse(batch.isOnlyErrors());
		assertTrue(batch.fold().isOk());
		assertTrue(batch.joinedError().isEmpty());
	}

	@Test
	@DisplayName("only errors batch folds to VoidResult.Err with joined Failure")
	void testOnlyErrors() {
		final var batch = Stream.of(VoidResult.err("a"), VoidResult.err("a"))
				.collect(VoidResultBatch.collector());

		assertEquals(0, batch.okCount());
		assertEquals(2, batch.errorCount());
		assertTrue(batch.isOnlyErrors());
		assertFalse(batch.isOnlyOks());
		assertEquals("a (x2)", batch.fold().optErr().orElseThrow().message());
	}

	@Test
	@DisplayName("mapErrs transforms failures and merges counts when keys collide")
	void testMapErrs() {
		final var batch = new VoidResultBatch(List.of(Failure.from("e1"), Failure.from("e2")), 3);
		final var mapped = batch.mapErrs(f -> Failure.from("same"));

		assertEquals(3, mapped.okCount());
		assertEquals(1, mapped.errors().size());
		assertEquals(2, mapped.errorCount());
		assertEquals("same (x2)", mapped.joinedError().orElseThrow().message());
	}

	@Test
	@DisplayName("reduce and consume pass distinct error list and okCount")
	void testReduceAndConsume() {
		final var batch = new VoidResultBatch(List.of(Failure.from("e1"), Failure.from("e1")), 4);
		final String summary = batch.reduce((errs, okCount) -> errs.size() + ":" + okCount);
		assertEquals("1:4", summary);

		final var captured = new AtomicInteger();
		batch.consume((errs, okCount) -> captured.set(errs.size() * 10 + okCount));
		assertEquals(14, captured.get());
	}

	@Test
	@DisplayName("append combines counts and handles null")
	void testAppend() {
		final var first = new VoidResultBatch(List.of(Failure.from("e1")), 2);
		final var second = new VoidResultBatch(List.of(Failure.from("e1"), Failure.from("e2")), 3);

		assertSame(first, first.append(null));

		final var combined = first.append(second);
		assertEquals(5, combined.okCount());
		assertEquals(3, combined.errorCount());
		assertEquals(2, combined.errors().size());
		assertEquals("e1 (x2)\ne2", combined.joinedError().orElseThrow().message());
	}
}
