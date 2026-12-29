package org.javafn.result;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

class IntResultTest {

    @Test
    @DisplayName("IntResult.ok factory creates an Ok instance with value")
    void testOkFactory() {
        var res = IntResult.ok(123);
        assertEquals(123, assertOk(res));
    }

    @Test
    @DisplayName("IntResult.err factories create Err instances")
    void testErrFactories() {
        // String err
        var res1 = IntResult.err("error message");
        assertEquals("error message", assertErr(res1).message());

        // List err
        var messages = List.of("err1", "err2");
        var res2 = IntResult.err(messages);
        Failure res2Err = assertErr(res2);
        assertInstanceOf(Failure.FailureSet.class, res2Err);
        Failure.FailureSet res2ErrLst = (Failure.FailureSet) res2Err;
        assertEquals(res2ErrLst.failures().size(), messages.size());
        assertEquals(res2ErrLst.failures().stream().map(Failure::message).toList(), messages);

        // Exception err
        var ex = new RuntimeException("exception");
        var res3 = IntResult.<RuntimeException>err(ex);
        assertEquals(ex, assertErr(res3).exception().orElseThrow());

        // CustomFailure (enum) err
        enum MyError implements Failure.CustomFailure {
            FAIL;
            @Override public String message() { return name(); }
        }
        var res4 = IntResult.err(MyError.FAIL);
        assertSame(MyError.FAIL, assertErr(res4));
    }

    @Test
    @DisplayName("withContext on Ok returns the same instance")
    void testWithContextOkReturnsSameInstance() {
        var res = IntResult.ok(123);
        var result = res.withContext("added context");
        assertSame(res, result);
    }

    @Test
    @DisplayName("withContext on Err wraps error in ContextualFailure")
    void testWithContextErrWrapsError() {
        var res = IntResult.err("fail");
        var result = res.withContext("added context");
        assertInstanceOf(Failure.ContextualFailure.class, assertErr(result));
        assertEquals("added context: fail", assertErr(result).message());
    }
}
