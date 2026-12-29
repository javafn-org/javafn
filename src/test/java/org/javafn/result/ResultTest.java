package org.javafn.result;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

class ResultTest {

    @Test
    @DisplayName("Result.ok factory creates an Ok instance with value")
    void testOkFactory() {
        var res = Result.ok("hello");
        assertEquals("hello", assertOk(res));
    }

    @Test
    @DisplayName("Result.err factories create Err instances")
    void testErrFactories() {
        // String err
        var res1 = Result.<String>err("error message");
        assertEquals("error message", assertErr(res1).message());

        // List err
        var messages = List.of("err1", "err2");
        var res2 = Result.<String>err(messages);
        Failure res2Err = assertErr(res2);
        assertInstanceOf(Failure.FailureSet.class, res2Err);
        Failure.FailureSet res2ErrLst = (Failure.FailureSet) res2Err;
        assertEquals(res2ErrLst.failures().size(), messages.size());
        assertEquals(res2ErrLst.failures().stream().map(Failure::message).toList(), messages);

        // Exception err
        var ex = new RuntimeException("exception");
        var res3 = Result.<RuntimeException, String>err(ex);
        assertEquals(ex, assertErr(res3).exception().orElseThrow());

        // Enum err
        enum MyError { FAIL }
        var res4 = Result.<MyError, String>err(MyError.FAIL);
        Failure res4Err = assertErr(res4);
        assertInstanceOf(Failure.EnumFailure.class, res4Err);
        Failure.EnumFailure<? extends Enum<?>> res4ErrEnum = (Failure.EnumFailure<?>) assertErr(res4);
        assertEquals(MyError.class, res4ErrEnum.type());
        assertEquals(MyError.FAIL, res4ErrEnum.error());
    }

    @Test
    @SuppressWarnings("removal")
    @DisplayName("expectOk throws exception when Result is Err")
    void testExpectOkFailure() {
        var res = Result.<String>err("fail");
        assertThrows(IllegalStateException.class, res::expectOk);
    }

    @Test
    @SuppressWarnings("removal")
    @DisplayName("expectErr throws exception when Result is Ok")
    void testExpectErrFailure() {
        var res = Result.ok("success");
        assertThrows(IllegalStateException.class, res::expectErr);
    }

    @Test
    @DisplayName("withContext on Ok returns the same instance")
    void testWithContextOkReturnsSameInstance() {
        var res = Result.ok("hello");
        var result = res.withContext("added context");
        assertSame(res, result);
    }

    @Test
    @DisplayName("withContext on Err wraps error in ContextualFailure")
    void testWithContextErrWrapsError() {
        var res = Result.<String>err("fail");
        var result = res.withContext("added context");
        assertInstanceOf(Failure.ContextualFailure.class, assertErr(result));
        assertEquals("added context: fail", assertErr(result).message());
    }
}
