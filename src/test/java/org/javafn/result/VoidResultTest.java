package org.javafn.result;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

class VoidResultTest {

    @Test
    @DisplayName("VoidResult.ok factory creates an Ok instance")
    void testOkFactory() {
        var res = VoidResult.ok();
        assertOk(res);
    }

    @Test
    @DisplayName("VoidResult.err factories create Err instances")
    void testErrFactories() {
        // String err
        var res1 = VoidResult.err("error message");
        assertEquals("error message", assertErr(res1).message());

        // List err
        var messages = List.of("err1", "err2");
        var res2 = VoidResult.err(messages);
        Failure res2Err = assertErr(res2);
        assertInstanceOf(Failure.FailureSet.class, res2Err);
        Failure.FailureSet res2ErrLst = (Failure.FailureSet) res2Err;
        assertEquals(res2ErrLst.failures().size(), messages.size());
        assertEquals(res2ErrLst.failures().stream().map(Failure::message).toList(), messages);

        // Exception err
        var ex = new RuntimeException("exception");
        var res3 = VoidResult.<RuntimeException>err(ex);
        assertEquals(ex, assertErr(res3).exception().orElseThrow());

        // Enum err
        enum MyError { FAIL }
        var res4 = VoidResult.<MyError>err(MyError.FAIL);
        Failure res4Err = assertErr(res4);
        assertInstanceOf(Failure.EnumFailure.class, res4Err);
        Failure.EnumFailure<? extends Enum<?>> res4ErrEnum = (Failure.EnumFailure<?>) assertErr(res4);
        assertEquals(MyError.class, res4ErrEnum.type());
        assertEquals(MyError.FAIL, res4ErrEnum.error());
    }

    @Test
    @SuppressWarnings("removal")
    @DisplayName("expectErr throws exception when VoidResult is Ok")
    void testExpectErrFailure() {
        var res = VoidResult.ok();
        assertThrows(IllegalStateException.class, res::expectErr);
    }

    @Test
    @DisplayName("withContext on Ok returns the same instance")
    void testWithContextOkReturnsSameInstance() {
        var res = VoidResult.ok();
        var result = res.withContext("added context");
        assertSame(res, result);
    }

    @Test
    @DisplayName("withContext on Err wraps error in ContextualFailure")
    void testWithContextErrWrapsError() {
        var res = VoidResult.err("fail");
        var result = res.withContext("added context");
        assertInstanceOf(Failure.ContextualFailure.class, assertErr(result));
        assertEquals("added context: fail", assertErr(result).message());
    }

    @Test
    @DisplayName("VoidResult.Errs.extract and extractOr unwrap Err values in mapMulti")
    void testErrsExtract() {
        final List<VoidResult> results = List.of(
                VoidResult.ok(), VoidResult.err("e1"), VoidResult.ok(), VoidResult.err("e2"));

        final List<String> errsOnly = results.stream()
                .mapMulti(VoidResult.Errs.extract())
                .map(Failure::message)
                .toList();
        assertEquals(List.of("e1", "e2"), errsOnly);

        final AtomicInteger okCount = new AtomicInteger();
        final List<String> errsWithSideEffect = results.stream()
                .mapMulti(VoidResult.Errs.extractOr(okCount::incrementAndGet))
                .map(Failure::message)
                .toList();
        assertEquals(List.of("e1", "e2"), errsWithSideEffect);
        assertEquals(2, okCount.get());
    }
}
