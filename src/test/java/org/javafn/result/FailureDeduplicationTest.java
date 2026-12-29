package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests storage-time deduplication, occurrence counting ({@code (xN)}),
 * {@link Failure.ExceptionFailure} value equality, and {@link Failure.FailureSet} invariants.
 */
class FailureDeduplicationTest {

	enum Reason implements Failure.CustomFailure {
		MISSING, EXPIRED;
		@Override public String message() { return name(); }
	}

	// -----------------------------------------------------------------------
	// ExceptionFailure value equality & hashCode
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("ExceptionFailure equals/hashCode compare class, message, and direct cause class/message")
	void testExceptionFailureValueEquality() {
		final var e1 = Failure.from(new IOException("Connection refused"));
		final var e2 = Failure.from(new IOException("Connection refused"));
		final var eDiffMsg = Failure.from(new IOException("Connection reset"));
		final var eDiffClass = Failure.from(new SQLException("Connection refused"));
		final var eNullMsg1 = Failure.from(new IOException((String) null));
		final var eNullMsg2 = Failure.from(new IOException((String) null));

		assertEquals(e1, e2);
		assertEquals(e1.hashCode(), e2.hashCode());
		assertNotEquals(e1, eDiffMsg);
		assertNotEquals(e1, eDiffClass);
		assertEquals(eNullMsg1, eNullMsg2);
		assertEquals(eNullMsg1.hashCode(), eNullMsg2.hashCode());
		assertNotEquals(e1, eNullMsg1);

		// Direct cause class and message distinguish otherwise identical outer exceptions
		final var withCauseA1 = Failure.from(new IOException("wrap", new IllegalArgumentException("bad")));
		final var withCauseA2 = Failure.from(new IOException("wrap", new IllegalArgumentException("bad")));
		final var withCauseB = Failure.from(new IOException("wrap", new IllegalArgumentException("other")));
		final var withCauseC = Failure.from(new IOException("wrap", new IllegalStateException("bad")));
		final var withoutCause = Failure.from(new IOException("wrap"));

		assertEquals(withCauseA1, withCauseA2);
		assertEquals(withCauseA1.hashCode(), withCauseA2.hashCode());
		assertNotEquals(withCauseA1, withCauseB);
		assertNotEquals(withCauseA1, withCauseC);
		assertNotEquals(withCauseA1, withoutCause);

		// Suppressed exceptions do not break value equality
		final var sup1 = new IOException("disk full");
		sup1.addSuppressed(new IllegalStateException("cleanup failed"));
		final var sup2 = new IOException("disk full");
		assertEquals(Failure.from(sup1), Failure.from(sup2));
		assertEquals(Failure.from(sup1).hashCode(), Failure.from(sup2).hashCode());
	}

	@Test
	@DisplayName("ContextualFailure over equal ExceptionFailures are equal and deduplicate together")
	void testContextualExceptionFailureEquality() {
		final var c1 = Failure.from(new IOException("timeout")).withContext("fetching item");
		final var c2 = Failure.from(new IOException("timeout")).withContext("fetching item");
		final var cDiffCtx = Failure.from(new IOException("timeout")).withContext("saving item");

		assertEquals(c1, c2);
		assertEquals(c1.hashCode(), c2.hashCode());
		assertNotEquals(c1, cDiffCtx);
	}

	// -----------------------------------------------------------------------
	// FailureSet invariants & counts
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("FailureSet enforces totalCount >= 2 and positive counts; allows single unique entry with count >= 2")
	void testFailureSetInvariants() {
		assertThrows(IllegalArgumentException.class, () -> new Failure.FailureSet(Map.of()));
		assertThrows(IllegalArgumentException.class, () -> new Failure.FailureSet(Map.of(Failure.from("only one"), 1)));
		assertThrows(IllegalArgumentException.class, () -> new Failure.FailureSet(Map.of(Failure.from("bad"), 0)));
		assertThrows(IllegalArgumentException.class, () -> new Failure.FailureSet(Map.of(Failure.from("bad"), -2)));

		final var dup = new Failure.FailureSet(Map.of(Failure.from("Connection refused"), 5));
		assertEquals(1, dup.uniqueCount());
		assertEquals(5, dup.totalCount());
		assertEquals(List.of(Failure.from("Connection refused")), dup.failures());
		assertEquals(Map.of(Failure.from("Connection refused"), 5), dup.counts());
		assertThrows(UnsupportedOperationException.class, () -> dup.counts().put(Failure.from("x"), 1));
	}

	// -----------------------------------------------------------------------
	// (xN) formatting: single-unique inline vs multi-unique bullets
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("single unique repeated failure renders inline with (xN) suffix and no lone bullet")
	void testSingleUniqueRepeatedFormatting() {
		final var repeated = Failure.joined(
				Failure.from(new IOException("Connection refused")),
				Failure.from(new IOException("Connection refused")),
				Failure.from(new IOException("Connection refused"))
		);

		final var set = assertInstanceOf(Failure.FailureSet.class, repeated);
		assertEquals(1, set.uniqueCount());
		assertEquals(3, set.totalCount());
		assertEquals("IOException: Connection refused (x3)", repeated.message());

		// Wrapped in context: still inline, no lone bullet!
		final var contextual = repeated.withContext("syncing batch");
		assertEquals("syncing batch: IOException: Connection refused (x3)", contextual.message());

		// Nested context chain over single-unique FailureSet
		final var deep = contextual.withContext("job 42");
		assertEquals("job 42: syncing batch: IOException: Connection refused (x3)", deep.message());
	}

	@Test
	@DisplayName("multiple unique failures render as bullets with (xN) only on entries with count > 1")
	void testMultiUniqueRepeatedFormatting() {
		final var joined = Failure.joined(
				Failure.from(new IOException("Connection refused")),
				Failure.from("bad header"),
				Failure.from(new IOException("Connection refused")),
				Reason.MISSING,
				Failure.from("bad header"),
				Failure.from(new IOException("Connection refused"))
		);

		final var set = assertInstanceOf(Failure.FailureSet.class, joined);
		assertEquals(3, set.uniqueCount());
		assertEquals(6, set.totalCount());
		assertEquals(List.of(
				Failure.from(new IOException("Connection refused")),
				Failure.from("bad header"),
				Reason.MISSING
		), set.failures());

		assertEquals("""
				IOException: Connection refused (x3)
				bad header (x2)
				MISSING""", joined.message());

		assertEquals("""
				importing records:
				  - IOException: Connection refused (x3)
				  - bad header (x2)
				  - MISSING""", joined.withContext("importing records").message());
	}

	@Test
	@DisplayName("multi-line failure with repeat count appends (xN) at the end of the leaf")
	void testMultiLineRepeatedFormatting() {
		final var multi = Failure.from("line 1\nline 2");
		final var repeated = Failure.joined(multi, multi);
		assertEquals("line 1\nline 2 (x2)", repeated.message());

		final var contextual = repeated.withContext("step");
		assertEquals("step: line 1\n  line 2 (x2)", contextual.message());
	}

	// -----------------------------------------------------------------------
	// Failure.joining() & large homogeneous batches
	// -----------------------------------------------------------------------

	@Test
	@DisplayName("Failure.joining() collapses 1000 identical exceptions into 1 unique entry with count 1000")
	void testLargeHomogeneousStreamDeduplication() {
		final Failure combined = IntStream.range(0, 1_000)
				.mapToObj(i -> Failure.from(new IOException("Connection refused")))
				.collect(Failure.joining())
				.orElseThrow();

		final var set = assertInstanceOf(Failure.FailureSet.class, combined);
		assertEquals(1, set.uniqueCount());
		assertEquals(1_000, set.totalCount());
		assertEquals("IOException: Connection refused (x1000)", combined.message());

		// First real exception instance is retained; observation returns that single unwrapped exception
		final Exception observed = combined.exception().orElseThrow();
		assertInstanceOf(IOException.class, observed);
		assertEquals("Connection refused", observed.getMessage());
		assertSame(observed, combined.exceptionOrNull());
	}

	@Test
	@DisplayName("parallel stream Failure.joining() accurately sums duplicate counts across combiner partitions")
	void testParallelJoiningSumsCounts() {
		final Failure combined = IntStream.range(0, 500)
				.parallel()
				.mapToObj(i -> (i % 2 == 0)
						? Failure.from("even error")
						: Failure.from(new IOException("odd error")))
				.collect(Failure.joining())
				.orElseThrow();

		final var set = assertInstanceOf(Failure.FailureSet.class, combined);
		assertEquals(2, set.uniqueCount());
		assertEquals(500, set.totalCount());
		assertEquals(250, set.counts().get(Failure.from("even error")));
		assertEquals(250, set.counts().get(Failure.from(new IOException("odd error"))));
	}

	@Test
	@DisplayName("Failure.joined retains first exception instance when deduplicating equal ExceptionFailures")
	void testFirstExceptionInstanceRetained() {
		final var first = new IOException("disk full");
		final var second = new IOException("disk full");

		final var combined = Failure.joined(Failure.from(first), Failure.from(second));
		assertSame(first, combined.exception().orElseThrow());
		assertSame(first, combined.exceptionOrNull());
		assertEquals(List.of(first), combined.exceptions().toList());
	}

	@Test
	@DisplayName("nested FailureSet inside Failure.joined preserves hierarchy while outer FailureSet counts occurrences")
	void testNestedFailureSetPreservation() {
		final var inner = Failure.joined(Failure.from("a"), Failure.from("b"));
		final var outer = Failure.joined(inner, Failure.from("c"));

		final var outerSet = assertInstanceOf(Failure.FailureSet.class, outer);
		assertEquals(2, outerSet.uniqueCount());
		assertEquals(2, outerSet.totalCount());
		assertEquals("a\nb\nc", outer.message());

		// Joining two identical inner FailureSets counts the inner set twice
		final var repeatedInner = Failure.joined(inner, inner);
		final var repSet = assertInstanceOf(Failure.FailureSet.class, repeatedInner);
		assertEquals(1, repSet.uniqueCount());
		assertEquals(2, repSet.totalCount());
	}

	@Test
	@DisplayName("Failure.fold deduplicates duplicate failures across mixed Result types")
	void testFailureFoldDeduplication() {
		final var folded = Failure.fold(
				Result.ok("ok"),
				IntResult.err(new IOException("boom")),
				LongResult.err(new IOException("boom")),
				VoidResult.err("other")
		).optErr().orElseThrow();

		final var set = assertInstanceOf(Failure.FailureSet.class, folded);
		assertEquals(2, set.uniqueCount());
		assertEquals(3, set.totalCount());
		assertEquals("IOException: boom (x2)\nother", folded.message());
	}

	@Test
	@DisplayName("ResultBatch collector collapses 1000 duplicate errors into bounded errorCounts map")
	void testResultBatchCollectorDeduplication() {
		final ResultBatch<Integer> batch = IntStream.range(0, 1_000)
				.mapToObj(i -> (i % 100 == 0)
						? Result.<Integer>ok(i)
						: Result.<IOException, Integer>err(new IOException("Connection refused")))
				.collect(ResultBatch.collector());

		assertEquals(10, batch.oks().size());
		assertEquals(1, batch.errors().size());
		assertEquals(990, batch.errorCount());
		assertEquals(1_000, batch.size());
		assertEquals(Map.of(Failure.from(new IOException("Connection refused")), 990), batch.errorCounts());

		final Failure foldedErr = batch.fold().optErr().orElseThrow();
		assertEquals("IOException: Connection refused (x990)", foldedErr.message());
		assertEquals(foldedErr, batch.joinedError().orElseThrow());

		// mapErrs collapsing distinct failures merges their counts
		final ResultBatch<String> distinct = Stream.of(
				Result.<String>err("err-1"),
				Result.<String>err("err-2"),
				Result.<String>err("err-1")
		).collect(ResultBatch.collector());
		assertEquals(2, distinct.errors().size());
		assertEquals(3, distinct.errorCount());

		final ResultBatch<String> collapsed = distinct.mapErrs(f -> Failure.from("normalized"));
		assertEquals(1, collapsed.errors().size());
		assertEquals(3, collapsed.errorCount());
		assertEquals("normalized (x3)", collapsed.joinedError().orElseThrow().message());

		// append merges counts across batches
		final ResultBatch<String> appended = collapsed.append(collapsed);
		assertEquals(1, appended.errors().size());
		assertEquals(6, appended.errorCount());
		assertEquals("normalized (x6)", appended.joinedError().orElseThrow().message());
	}
}
