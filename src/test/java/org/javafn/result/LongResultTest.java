package org.javafn.result;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

class LongResultTest {

    @Test
    @DisplayName("LongResult.ok factory creates an Ok instance with value")
    void testOkFactory() {
        var res = LongResult.ok(123L);
        assertEquals(123L, assertOk(res));
    }

    @Test
    @DisplayName("LongResult.err factories create Err instances")
    void testErrFactories() {
        // String err
        var res1 = LongResult.err("error message");
        assertEquals("error message", assertErr(res1).message());

        // List err
        var messages = List.of("err1", "err2");
        var res2 = LongResult.err(messages);
        Failure res2Err = assertErr(res2);
        assertInstanceOf(Failure.FailureSet.class, res2Err);
        Failure.FailureSet res2ErrLst = (Failure.FailureSet) res2Err;
        assertEquals(res2ErrLst.failures().size(), messages.size());
        assertEquals(res2ErrLst.failures().stream().map(Failure::message).toList(), messages);

        // Exception err
        var ex = new RuntimeException("exception");
        var res3 = LongResult.<RuntimeException>err(ex);
        assertEquals(ex, assertErr(res3).exception().orElseThrow());

        // CustomFailure (enum) err
        enum MyError implements Failure.CustomFailure {
            FAIL;
            @Override public String message() { return name(); }
        }
        var res4 = LongResult.err(MyError.FAIL);
        assertSame(MyError.FAIL, assertErr(res4));
    }

    @Test
    @DisplayName("withContext on Ok returns the same instance")
    void testWithContextOkReturnsSameInstance() {
        var res = LongResult.ok(123L);
        var result = res.withContext("added context");
        assertSame(res, result);
    }

    @Test
    @DisplayName("withContext on Err wraps error in ContextualFailure")
    void testWithContextErrWrapsError() {
        var res = LongResult.err("fail");
        var result = res.withContext("added context");
        assertInstanceOf(Failure.ContextualFailure.class, assertErr(result));
        assertEquals("added context: fail", assertErr(result).message());
    }
}
