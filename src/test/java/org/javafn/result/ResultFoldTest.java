package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResultFoldTest {

    @Test
    @DisplayName("empty fold finishes with Ok(AllOk)")
    void testEmptyFold() {
        final ResultFold fold = ResultFold.create();
        final Result<ResultFold.AllOk> res = fold.finish();
        assertTrue(res.isOk());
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

        assertTrue(combined instanceof Result.Ok<String> ok && "hello:42:9000000000:3.14".equals(ok.value()));
    }

    @Test
    @DisplayName("wildcard Result<? extends T> can be added to a Slot<T>")
    void testWildcardVariance() {
        final Result<? extends CharSequence> wildcardRes = Result.ok("subtyped");
        final ResultFold fold = ResultFold.create();
        final ResultFold.Slot<CharSequence> slot = fold.add(wildcardRes);

        final Result<CharSequence> out = fold.finish().map(oks -> oks.get(slot));
        assertTrue(out instanceof Result.Ok<CharSequence> ok && "subtyped".equals(ok.value()));
    }

    @Test
    @DisplayName("single error returns that exact AnyError without wrapping in ErrorList")
    void testSingleError() {
        enum MyErr { BAD }
        final AnyError expected = AnyError.from(MyErr.BAD);

        final ResultFold fold = ResultFold.create();
        fold.add(Result.ok("ok"));
        fold.add(IntResult.err(expected));
        fold.add(LongResult.ok(1L));

        final Result<ResultFold.AllOk> res = fold.finish();
        assertTrue(res instanceof Result.Err<?> err && err.value() == expected);
    }

    @Test
    @DisplayName("single VoidResult error causes fold to fail")
    void testSingleVoidError() {
        final ResultFold fold = ResultFold.create();
        fold.add(Result.ok("ok"));
        fold.add(VoidResult.err("void failed"));

        final Result<ResultFold.AllOk> res = fold.finish();
        assertTrue(res instanceof Result.Err<?> err && "void failed".equals(err.value().message()));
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
        assertInstanceOf(Result.Err.class, res);
        final AnyError err = ((Result.Err<ResultFold.AllOk>) res).value();
        assertInstanceOf(AnyError.ErrorList.class, err);
        final List<String> messages = ((AnyError.ErrorList) err).errors().stream()
                .map(AnyError::message)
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
        assertEquals(7, okFold.finish().mapToInt(oks -> oks.get(slot)).opt().orElseThrow());
        assertEquals(7, okFold.finish().mapToInt(oks -> oks.get(slot)).opt().orElseThrow());

        final ResultFold errFold = ResultFold.create();
        errFold.add(Result.err("e1"));
        errFold.add(Result.err("e2"));
        final Result<ResultFold.AllOk> first = errFold.finish();
        final Result<ResultFold.AllOk> second = errFold.finish();
        assertTrue(first instanceof Result.Err<?> e1 && second instanceof Result.Err<?> e2
                && e1.value().message().equals(e2.value().message()));
    }

    @Test
    @DisplayName("slot can be read multiple times from AllOk")
    void testSlotReusable() {
        final ResultFold fold = ResultFold.create();
        final ResultFold.IntSlot n = fold.add(IntResult.ok(5));

        final IntResult squared = fold.finish().mapToInt(oks -> oks.get(n) * oks.get(n));
        assertTrue(squared instanceof IntResult.Ok ok && ok.value() == 25);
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

        assertTrue(range instanceof Result.Err<?> err
                && "min (10) must not exceed max (5)".equals(err.value().message()));
    }
}
