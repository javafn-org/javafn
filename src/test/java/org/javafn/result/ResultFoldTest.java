package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;
import static org.junit.jupiter.api.Assertions.*;

class ResultFoldTest {

    @Test
    @DisplayName("empty fold finishes with Ok(AllOk)")
    void testEmptyFold() {
        final ResultFold fold = ResultFold.create();
        final Result<ResultFold.AllOk> res = fold.finish();
        assertOk(res);
    }

    @Test
    @DisplayName("all ok mixed results produce AllOk with exact values")
    void testAllOkMixedTypes() {
        final ResultFold fold = ResultFold.create();
        final ResultFold.Slot<String> strSlot = fold.add(Result.ok("hello"));
        final ResultFold.IntSlot intSlot = fold.add(IntResult.ok(42));
        final ResultFold.LongSlot longSlot = fold.add(LongResult.ok(9_000_000_000L));
        final ResultFold.DoubleSlot doubleSlot = fold.add(DoubleResult.ok(3.14));
        fold.add(VoidResult.ok());

        final Result<String> combined = fold.finish().map(oks ->
                "%s:%d:%d:%.2f".formatted(
                        oks.get(strSlot),
                        oks.get(intSlot),
                        oks.get(longSlot),
                        oks.get(doubleSlot)));

        assertEquals("hello:42:9000000000:3.14", assertOk(combined));
    }

    @Test
    @DisplayName("wildcard Result<? extends T> can be added to a Slot<T>")
    void testWildcardVariance() {
        final Result<? extends CharSequence> wildcardRes = Result.ok("subtyped");
        final ResultFold fold = ResultFold.create();
        final ResultFold.Slot<CharSequence> slot = fold.add(wildcardRes);

        final Result<CharSequence> out = fold.finish().map(oks -> oks.get(slot));
        assertEquals("subtyped", assertOk(out));
    }

    @Test
    @DisplayName("single error returns that exact Failure without wrapping in FailureSet")
    void testSingleError() {
        enum MyErr implements Failure.CustomFailure {
            BAD;
            @Override public String message() { return name(); }
        }
        final Failure expected = MyErr.BAD;

        final ResultFold fold = ResultFold.create();
        fold.add(Result.ok("ok"));
        fold.add(IntResult.err(expected));
        fold.add(LongResult.ok(1L));

        final Result<ResultFold.AllOk> res = fold.finish();
        assertSame(expected, assertErr(res));
    }

    @Test
    @DisplayName("single VoidResult error causes fold to fail")
    void testSingleVoidError() {
        final ResultFold fold = ResultFold.create();
        fold.add(Result.ok("ok"));
        fold.add(VoidResult.err("void failed"));

        final Result<ResultFold.AllOk> res = fold.finish();
        assertEquals("void failed", assertErr(res).message());
    }

    @Test
    @DisplayName("multiple errors across all result types are collected in order")
    void testMultipleErrorsCollectedInOrder() {
        final ResultFold fold = ResultFold.create();
        fold.add(Result.<String>err("obj err"));
        fold.add(IntResult.ok(1));
        fold.add(IntResult.err("int err"));
        fold.add(LongResult.err("long err"));
        fold.add(DoubleResult.ok(2.0));
        fold.add(DoubleResult.err("double err"));
        fold.add(VoidResult.err("void err"));

        final Result<ResultFold.AllOk> res = fold.finish();
        final Failure err = assertErr(res);
        assertInstanceOf(Failure.FailureSet.class, err);
        final List<String> messages = ((Failure.FailureSet) err).failures().stream()
                .map(Failure::message)
                .toList();
        assertEquals(List.of("obj err", "int err", "long err", "double err", "void err"), messages);
    }

    @Test
    @DisplayName("adding any result after finish throws IllegalStateException")
    void testAddAfterFinishThrows() {
        final ResultFold fold = ResultFold.create();
        fold.add(Result.ok("a"));
        fold.finish();

        assertThrows(IllegalStateException.class, () -> fold.add(Result.ok("b")));
        assertThrows(IllegalStateException.class, () -> fold.add(IntResult.ok(1)));
        assertThrows(IllegalStateException.class, () -> fold.add(LongResult.ok(1L)));
        assertThrows(IllegalStateException.class, () -> fold.add(DoubleResult.ok(1.0)));
        assertThrows(IllegalStateException.class, () -> fold.add(VoidResult.ok()));
    }

    @Test
    @DisplayName("calling add inside finish().map(...) callback throws IllegalStateException")
    void testAddInsideCallbackThrows() {
        final ResultFold fold = ResultFold.create();
        fold.add(Result.ok("a"));

        assertThrows(IllegalStateException.class, () ->
                fold.finish().map(oks -> fold.add(Result.err("sneaky"))));
    }

    @Test
    @DisplayName("reading a slot from a different ResultFold throws IllegalArgumentException")
    void testWrongOwnerSlotThrows() {
        final ResultFold fold1 = ResultFold.create();
        final ResultFold.Slot<String> s1 = fold1.add(Result.err("err"));
        final ResultFold.IntSlot i1 = fold1.add(IntResult.err("err"));
        final ResultFold.LongSlot l1 = fold1.add(LongResult.err("err"));
        final ResultFold.DoubleSlot d1 = fold1.add(DoubleResult.err("err"));

        final ResultFold fold2 = ResultFold.create();
        fold2.add(Result.ok("ok"));

        fold2.finish().ifOk(oks2 -> {
            assertThrows(IllegalArgumentException.class, () -> oks2.get(s1));
            assertThrows(IllegalArgumentException.class, () -> oks2.get(i1));
            assertThrows(IllegalArgumentException.class, () -> oks2.get(l1));
            assertThrows(IllegalArgumentException.class, () -> oks2.get(d1));
        });
    }

    @Test
    @DisplayName("calling finish() repeatedly is idempotent")
    void testFinishIdempotent() {
        final ResultFold okFold = ResultFold.create();
        final ResultFold.IntSlot slot = okFold.add(IntResult.ok(7));
        assertEquals(7, assertOk(okFold.finish().mapToInt(oks -> oks.get(slot))));
        assertEquals(7, assertOk(okFold.finish().mapToInt(oks -> oks.get(slot))));

        final ResultFold errFold = ResultFold.create();
        errFold.add(Result.err("e1"));
        errFold.add(Result.err("e2"));
        final Result<ResultFold.AllOk> first = errFold.finish();
        final Result<ResultFold.AllOk> second = errFold.finish();
        assertEquals(assertErr(first).message(), assertErr(second).message());
    }

    @Test
    @DisplayName("slot can be read multiple times from AllOk")
    void testSlotReusable() {
        final ResultFold fold = ResultFold.create();
        final ResultFold.IntSlot n = fold.add(IntResult.ok(5));

        final IntResult squared = fold.finish().mapToInt(oks -> oks.get(n) * oks.get(n));
        assertEquals(25, assertOk(squared));
    }

    @Test
    @DisplayName("flatMap after finish supports cross-field validation")
    void testCrossFieldValidation() {
        final ResultFold fold = ResultFold.create();
        final ResultFold.IntSlot min = fold.add(IntResult.ok(10));
        final ResultFold.IntSlot max = fold.add(IntResult.ok(5));

        final Result<String> range = fold.finish().flatMap(oks ->
                oks.get(min) > oks.get(max)
                        ? Result.err("min (%d) must not exceed max (%d)", oks.get(min), oks.get(max))
                        : Result.ok(oks.get(min) + ".." + oks.get(max)));

        assertEquals("min (10) must not exceed max (5)", assertErr(range).message());
    }

    @Test
    @DisplayName("duplicate failures across slots are deduplicated with occurrence counts")
    void duplicateFailuresAreDeduplicated() {
        final var fold = ResultFold.create();
        fold.add(Result.<String>err("missing field"));
        fold.add(IntResult.err("missing field"));
        fold.add(VoidResult.err("bad header"));

        final Failure err = fold.finish().optErr().orElseThrow();
        final var set = assertInstanceOf(Failure.FailureSet.class, err);
        assertEquals(2, set.uniqueCount());
        assertEquals(3, set.totalCount());
        assertEquals("missing field (x2)\nbad header", err.message());
    }
}
