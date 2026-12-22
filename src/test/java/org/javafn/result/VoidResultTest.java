package org.javafn.result;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;

class VoidResultTest {

    @Test
    @DisplayName("VoidResult.ok factory creates an Ok instance")
    void testOkFactory() {
        var res = VoidResult.ok();
        assertTrue(res.isOk());
        assertFalse(res.isErr());
    }

    @Test
    @DisplayName("VoidResult.err factories create Err instances")
    void testErrFactories() {
        // String err
        var res1 = VoidResult.err("error message");
        assertTrue(res1.isErr());
        assertEquals("error message", assertErr(res1).message());

        // List err
        var messages = List.of("err1", "err2");
        var res2 = VoidResult.err(messages);
        assertTrue(res2.isErr());
        AnyError res2Err = assertErr(res2);
        assertInstanceOf(AnyError.ErrorList.class, res2Err);
        AnyError.ErrorList res2ErrLst = (AnyError.ErrorList) res2Err;
        assertEquals(res2ErrLst.errors().size(), messages.size());
        assertEquals(res2ErrLst.errors().stream().map(AnyError::message).toList(), messages);

        // Exception err
        var ex = new RuntimeException("exception");
        var res3 = VoidResult.<RuntimeException>err(ex);
        assertTrue(res3.isErr());
        assertEquals(ex, assertErr(res3).except());

        // Enum err
        enum MyError { FAIL }
        var res4 = VoidResult.<MyError>err(MyError.FAIL);
        assertTrue(res4.isErr());
        AnyError res4Err = assertErr(res4);
        assertInstanceOf(AnyError.EnumError.class, res4Err);
        AnyError.EnumError<? extends Enum<?>> res4ErrEnum = (AnyError.EnumError<?>) assertErr(res4);
        assertEquals(MyError.class, res4ErrEnum.type());
        assertEquals(MyError.FAIL, res4ErrEnum.error());
    }

    @Test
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
    @DisplayName("withContext on Err wraps error in ErrorWithContext")
    void testWithContextErrWrapsError() {
        var res = VoidResult.err("fail");
        var result = res.withContext("added context");
        assertTrue(result.isErr());
        assertInstanceOf(AnyError.ErrorWithContext.class, assertErr(result));
        assertEquals("added context: fail", assertErr(result).message());
    }

    @Test
    @DisplayName("VoidResult.Errs.extract and extractOr unwrap Err values in mapMulti")
    void testErrsExtract() {
        final List<VoidResult> results = List.of(
                VoidResult.ok(), VoidResult.err("e1"), VoidResult.ok(), VoidResult.err("e2"));

        final List<String> errsOnly = results.stream()
                .mapMulti(VoidResult.Errs.extract())
                .map(AnyError::message)
                .toList();
        assertEquals(List.of("e1", "e2"), errsOnly);

        final AtomicInteger okCount = new AtomicInteger();
        final List<String> errsWithSideEffect = results.stream()
                .mapMulti(VoidResult.Errs.extractOr(okCount::incrementAndGet))
                .map(AnyError::message)
                .toList();
        assertEquals(List.of("e1", "e2"), errsWithSideEffect);
        assertEquals(2, okCount.get());
    }
}
