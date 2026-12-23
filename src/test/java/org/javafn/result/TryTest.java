package org.javafn.result;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import java.util.function.IntFunction;
import java.util.function.LongFunction;
import java.util.function.DoubleFunction;
import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

class TryTest {

    @Test
    @DisplayName("Try.toGet returns Ok on success")
    void testToGetSuccess() {
        var res = Try.toGet(() -> "success");
        assertEquals("success", assertOk(res));
    }

    @Test
    @DisplayName("Try.toGet returns Err on exception")
    void testToGetFailure() {
        var ex = new RuntimeException("boom");
        var res = Try.toGet(() -> {
            throw ex;
        });
        assertEquals(ex, assertErr(res).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toGetInt returns Ok on success")
    void testToGetIntSuccess() {
        var res = Try.toGetInt(() -> 123);
        assertEquals(123, assertOk(res));
    }

    @Test
    @DisplayName("Try.toGetInt returns Err on exception")
    void testToGetIntFailure() {
        var ex = new RuntimeException("boom");
        var res = Try.toGetInt(() -> {
            throw ex;
        });
        assertEquals(ex, assertErr(res).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toGetLong returns Ok on success")
    void testToGetLongSuccess() {
        var res = Try.toGetLong(() -> 123L);
        assertEquals(123L, assertOk(res));
    }

    @Test
    @DisplayName("Try.toGetLong returns Err on exception")
    void testToGetLongFailure() {
        var ex = new RuntimeException("boom");
        var res = Try.toGetLong(() -> {
            throw ex;
        });
        assertEquals(ex, assertErr(res).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toGetDouble returns Ok on success")
    void testToGetDoubleSuccess() {
        var res = Try.toGetDouble(() -> 123.4);
        assertEquals(123.4, assertOk(res));
    }

    @Test
    @DisplayName("Try.toGetDouble returns Err on exception")
    void testToGetDoubleFailure() {
        var ex = new RuntimeException("boom");
        var res = Try.toGetDouble(() -> {
            throw ex;
        });
        assertEquals(ex, assertErr(res).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.to returns Ok when runnable succeeds")
    void testToSuccess() {
        var res = Try.to(() -> {});
        assertOk(res);
    }

    @Test
    @DisplayName("Try.to returns Err when runnable fails")
    void testToFailure() {
        var ex = new RuntimeException("boom");
        var res = Try.to(() -> {
            throw ex;
        });
        assertEquals(ex, assertErr(res).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toUse returns function that captures success and failure")
    void testToUse() {
        final var ex = new RuntimeException("boom");
        var fn = Try.toUse((String s) -> {
            if ("fail".equals(s)) throw ex;
        });
        
        assertOk(fn.apply("success"));
        var failRes = fn.apply("fail");
        assertEquals(ex, assertErr(failRes).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toMap returns function that captures success and failure")
    void testToMap() {
        var ex = new RuntimeException("boom");
        var fn = Try.toMap((String s) -> {
            if ("fail".equals(s)) throw ex;
            return s + "-ok";
        });
        
        var okRes = fn.apply("hi");
        assertEquals("hi-ok", assertOk(okRes));
        
        var errRes = fn.apply("fail");
        assertEquals(ex, assertErr(errRes).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toMapToInt returns function that captures success and failure")
    void testToMapToInt() {
        var ex = new RuntimeException("boom");
        var fn = Try.toMapToInt((String s) -> {
            if ("fail".equals(s)) throw ex;
            return Integer.parseInt(s);
        });
        
        var okRes = fn.apply("123");
        assertEquals(123, assertOk(okRes));
        
        var errRes = fn.apply("fail");
        assertEquals(ex, assertErr(errRes).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toMapToLong returns function that captures success and failure")
    void testToMapToLong() {
        var ex = new RuntimeException("boom");
        var fn = Try.toMapToLong((String s) -> {
            if ("fail".equals(s)) throw ex;
            return Long.parseLong(s);
        });
        
        var okRes = fn.apply("123");
        assertEquals(123L, assertOk(okRes));
        
        var errRes = fn.apply("fail");
        assertEquals(ex, assertErr(errRes).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toMapToDouble returns function that captures success and failure")
    void testToMapToDouble() {
        var ex = new RuntimeException("boom");
        var fn = Try.toMapToDouble((String s) -> {
            if ("fail".equals(s)) throw ex;
            return Double.parseDouble(s);
        });
        
        var okRes = fn.apply("123.4");
        assertEquals(123.4, assertOk(okRes));
        
        var errRes = fn.apply("fail");
        assertEquals(ex, assertErr(errRes).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toMapFromInt returns function that captures success and failure")
    void testToMapFromInt() {
        var ex = new RuntimeException("boom");
        IntFunction<Result<String>> fn = Try.toMapFromInt(i -> {
            if (i < 0) throw ex;
            return "val-" + i;
        });
        
        var okRes = fn.apply(10);
        assertEquals("val-10", assertOk(okRes));
        
        var errRes = fn.apply(-1);
        assertEquals(ex, assertErr(errRes).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toMapFromLong returns function that captures success and failure")
    void testToMapFromLong() {
        var ex = new RuntimeException("boom");
        LongFunction<Result<String>> fn = Try.toMapFromLong(l -> {
            if (l < 0) throw ex;
            return "val-" + l;
        });
        
        var okRes = fn.apply(10L);
        assertEquals("val-10", assertOk(okRes));
        
        var errRes = fn.apply(-1L);
        assertEquals(ex, assertErr(errRes).exception().orElseThrow());
    }

    @Test
    @DisplayName("Try.toMapFromDouble returns function that captures success and failure")
    void testToMapFromDouble() {
        var ex = new RuntimeException("boom");
        DoubleFunction<Result<String>> fn = Try.toMapFromDouble(d -> {
            if (d < 0) throw ex;
            return "val-" + d;
        });
        
        var okRes = fn.apply(10.0);
        assertEquals("val-10.0", assertOk(okRes));
        
        var errRes = fn.apply(-1.0);
        assertEquals(ex, assertErr(errRes).exception().orElseThrow());
    }
}
