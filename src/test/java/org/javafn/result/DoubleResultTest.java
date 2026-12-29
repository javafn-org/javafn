package org.javafn.result;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

class DoubleResultTest {

    @Test
    @DisplayName("DoubleResult.ok factory creates an Ok instance with value")
    void testOkFactory() {
        var res = DoubleResult.ok(123.4);
        assertEquals(123.4, assertOk(res));
    }

    @Test
    @DisplayName("DoubleResult.err factories create Err instances")
    void testErrFactories() {
        // String err
        var res1 = DoubleResult.err("error message");
        assertEquals("error message", assertErr(res1).message());

        // List err
        var messages = List.of("err1", "err2");
        var res2 = DoubleResult.err(messages);
        Failure res2Err = assertErr(res2);
        assertInstanceOf(Failure.FailureSet.class, res2Err);
        Failure.FailureSet res2ErrLst = (Failure.FailureSet) res2Err;
        assertEquals(res2ErrLst.failures().size(), messages.size());
        assertEquals(res2ErrLst.failures().stream().map(Failure::message).toList(), messages);

        // Exception err
        var ex = new RuntimeException("exception");
        var res3 = DoubleResult.<RuntimeException>err(ex);
        assertEquals(ex, assertErr(res3).exception().orElseThrow());

        // CustomFailure (enum) err
        enum MyError implements Failure.CustomFailure {
            FAIL;
            @Override public String message() { return name(); }
        }
        var res4 = DoubleResult.err(MyError.FAIL);
        assertSame(MyError.FAIL, assertErr(res4));
    }

    @Test
    @DisplayName("withContext on Ok returns the same instance")
    void testWithContextOkReturnsSameInstance() {
        var res = DoubleResult.ok(123.4);
        var result = res.withContext("added context");
        assertSame(res, result);
    }

    @Test
    @DisplayName("withContext on Err wraps error in ContextualFailure")
    void testWithContextErrWrapsError() {
        var res = DoubleResult.err("fail");
        var result = res.withContext("added context");
        assertInstanceOf(Failure.ContextualFailure.class, assertErr(result));
        assertEquals("added context: fail", assertErr(result).message());
    }
}
