package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.javafn.result.ResultAssertions.assertErr;
import static org.javafn.result.ResultAssertions.assertOk;

/**
 * Tests the {@link AnyResult} interface across every backing implementation
 * ({@link Result}, {@link IntResult}, {@link LongResult}, {@link DoubleResult},
 * {@link VoidResult}), for both the {@code Ok} and {@code Err} variants of each.
 * <p>
 * All functions are tested uniformly over a list of implementations so that any
 * deviation in any backing implementation is surfaced here.
 */
class AnyResultTest {

    // -----------------------------------------------------------------------
    // Tested values
    // -----------------------------------------------------------------------

    static final String OK_STRING = "ok value";
    static final Integer OK_INT = 42;
    static final Long OK_LONG = 42L;
    static final Double OK_DOUBLE = 42.0;
    static final VoidResult.Unit OK_UNIT = VoidResult.Unit.NIL;

    static final String ERR_MESSAGE = "any result error";
    static final Failure ERR = Failure.from(ERR_MESSAGE);
    static final Failure MAPPED_ERR = Failure.from("mapped error");

    // -----------------------------------------------------------------------
    // Lists of every implementation type, for both variants
    // -----------------------------------------------------------------------

    /**
     * One {@code Ok} instance of each AnyResult implementation type.
     */
    static final List<AnyResult<?, ?>> OKS = List.of(
            Result.ok(OK_STRING),
            IntResult.ok(OK_INT),
            LongResult.ok(OK_LONG),
            DoubleResult.ok(OK_DOUBLE),
            VoidResult.ok()
    );

    /**
     * One {@code Err} instance of each AnyResult implementation type.
     */
    static final List<AnyResult<?, ?>> ERRS = List.of(
            Result.<String>err(ERR),
            IntResult.err(ERR),
            LongResult.err(ERR),
            DoubleResult.err(ERR),
            VoidResult.err(ERR)
    );

    static List<AnyResult<?, ?>> oks() {
        return OKS;
    }

    static List<AnyResult<?, ?>> errs() {
        return ERRS;
    }

    // -----------------------------------------------------------------------
    // isOk / isErr
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("isOk returns true for every Ok implementation")
    void isOkTrueForOk(AnyResult<?, ?> res) {
        assertTrue(res.isOk());
        assertFalse(res.isErr());
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("isErr returns true for every Err implementation")
    void isErrTrueForErr(AnyResult<?, ?> res) {
        assertFalse(res.isOk());
        assertTrue(res.isErr());
    }

    @Test
    @DisplayName("implementation lists cover each backing type once per variant")
    void listsCoverEachImplementation() {
        assertEquals(5, OKS.size());
        assertEquals(5, ERRS.size());
    }

    // -----------------------------------------------------------------------
    // optErr / expectErr
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("optErr is empty for every Ok implementation")
    void optErrEmptyForOk(AnyResult<?, ?> res) {
        assertTrue(res.optErr().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("optErr contains the error for every Err implementation")
    void optErrContainsErrorForErr(AnyResult<?, ?> res) {
        assertTrue(res.optErr().isPresent());
        assertEquals(ERR, res.optErr().get());
    }

    @ParameterizedTest
    @SuppressWarnings("removal")
    @MethodSource("oks")
    @DisplayName("expectErr throws for every Ok implementation")
    void expectErrThrowsForOk(AnyResult<?, ?> res) {
        assertThrows(IllegalStateException.class, res::expectErr);
    }

    @ParameterizedTest
    @SuppressWarnings("removal")
    @MethodSource("errs")
    @DisplayName("expectErr returns the error for every Err implementation")
    void expectErrReturnsErrorForErr(AnyResult<?, ?> res) {
        assertEquals(ERR, res.expectErr());
    }

    // -----------------------------------------------------------------------
    // filterErr / isErrAnd
    // -----------------------------------------------------------------------

    static final Predicate<Failure> ERR_MATCHES = e -> e.message().equals(ERR_MESSAGE);
    static final Predicate<Failure> ERR_DOES_NOT_MATCH = e -> e.message().equals("something else");

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("filterErr returns true for every Ok implementation")
    void filterErrTrueForOk(AnyResult<?, ?> res) {
        assertTrue(res.filterErr(ERR_MATCHES));
        assertTrue(res.filterErr(ERR_DOES_NOT_MATCH));
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("filterErr applies the predicate to the error for every Err implementation")
    void filterErrAppliesPredicateForErr(AnyResult<?, ?> res) {
        assertTrue(res.filterErr(ERR_MATCHES));
        assertFalse(res.filterErr(ERR_DOES_NOT_MATCH));
    }

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("isErrAnd returns false for every Ok implementation")
    void isErrAndFalseForOk(AnyResult<?, ?> res) {
        assertFalse(res.isErrAnd(ERR_MATCHES));
        assertFalse(res.isErrAnd(ERR_DOES_NOT_MATCH));
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("isErrAnd applies the predicate to the error for every Err implementation")
    void isErrAndAppliesPredicateForErr(AnyResult<?, ?> res) {
        assertTrue(res.isErrAnd(ERR_MATCHES));
        assertFalse(res.isErrAnd(ERR_DOES_NOT_MATCH));
    }

    // -----------------------------------------------------------------------
    // res
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("res returns this for every Ok implementation")
    void resReturnsThisForOk(AnyResult<?, ?> res) {
        assertSame(res, res.res());
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("res returns this for every Err implementation")
    void resReturnsThisForErr(AnyResult<?, ?> res) {
        assertSame(res, res.res());
    }

    // -----------------------------------------------------------------------
    // boxed
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("boxed returns an Ok Result for every Ok implementation")
    void boxedOkForOk(AnyResult<?, ?> res) {
        Result<?> boxed = res.boxed();
        assertInstanceOf(Result.class, boxed);
        assertOk(boxed);
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("boxed returns an Err Result for every Err implementation")
    void boxedErrForErr(AnyResult<?, ?> res) {
        Result<?> boxed = res.boxed();
        assertInstanceOf(Result.class, boxed);
        assertEquals(ERR, assertErr(boxed));
    }

    // -----------------------------------------------------------------------
    // mapErr
    // -----------------------------------------------------------------------

    static final Function<Failure, Failure> MAP_ERR = e -> MAPPED_ERR;

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("mapErr returns this unmodified for every Ok implementation")
    void mapErrReturnsThisForOk(AnyResult<?, ?> res) {
        AnyResult<?, ?> mapped = res.mapErr(MAP_ERR);
        assertSame(res, mapped);
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("mapErr maps the error and returns a new Err for every Err implementation")
    void mapErrMapsErrorForErr(AnyResult<?, ?> res) {
        AnyResult<?, ?> mapped = res.mapErr(MAP_ERR);
        assertNotSame(res, mapped);
        assertEquals(MAPPED_ERR, assertErr(mapped));
    }

    // -----------------------------------------------------------------------
    // ifErr
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @MethodSource("oks")
    @DisplayName("ifErr performs no operation and returns this for every Ok implementation")
    void ifErrNoOpForOk(AnyResult<?, ?> res) {
        boolean[] invoked = { false };
        Consumer<Failure> fn = e -> invoked[0] = true;
        AnyResult<?, ?> returned = res.ifErr(fn);
        assertSame(res, returned);
        assertFalse(invoked[0]);
    }

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("ifErr applies the consumer and returns this for every Err implementation")
    void ifErrAppliesConsumerForErr(AnyResult<?, ?> res) {
        boolean[] invoked = { false };
        Consumer<Failure> fn = e -> {
            assertEquals(ERR, e);
            invoked[0] = true;
        };
        AnyResult<?, ?> returned = res.ifErr(fn);
        assertSame(res, returned);
        assertTrue(invoked[0]);
    }

    // -----------------------------------------------------------------------
    // AnyErrVariant exception delegation
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @MethodSource("errs")
    @DisplayName("AnyErrVariant delegates exception(), toException(), and toRuntimeException() for StringFailure")
    void anyErrVariantExceptionDelegationForStringFailure(AnyResult<?, ?> res) {
        AnyErrVariant err = assertInstanceOf(AnyErrVariant.class, res);
        assertTrue(err.exception().isEmpty());
        assertNull(err.exceptionOrNull());
        Exception ex = err.toException();
        assertInstanceOf(FailureException.class, ex);
        assertEquals(ERR_MESSAGE, ex.getMessage());
        assertTrue(ex.getStackTrace().length > 0);
        RuntimeException rex = err.toRuntimeException();
        assertInstanceOf(FailureException.class, rex);
        assertEquals(ERR_MESSAGE, rex.getMessage());
    }

    @Test
    @DisplayName("AnyErrVariant delegates exception(), toException(), and toRuntimeException() for ExceptionFailure across all Result types")
    void anyErrVariantExceptionDelegationForExceptionFailure() {
        var checked = new java.io.IOException("disk error");
        List<AnyErrVariant> checkedErrs = List.of(
                Result.<Exception, String>err(checked),
                IntResult.err(checked),
                LongResult.err(checked),
                DoubleResult.err(checked),
                VoidResult.err(checked)
        );
        for (AnyErrVariant err : checkedErrs) {
            assertSame(checked, err.exception().orElseThrow());
            assertSame(checked, err.exceptionOrNull());
            assertSame(checked, err.toException());
            RuntimeException wrapped = err.toRuntimeException();
            assertInstanceOf(FailureException.class, wrapped);
            assertSame(checked, wrapped.getCause());
            assertEquals(0, wrapped.getStackTrace().length);
        }

        var unchecked = new IllegalStateException("bad state");
        List<AnyErrVariant> uncheckedErrs = List.of(
                Result.<Exception, String>err(unchecked),
                IntResult.err(unchecked),
                LongResult.err(unchecked),
                DoubleResult.err(unchecked),
                VoidResult.err(unchecked)
        );
        for (AnyErrVariant err : uncheckedErrs) {
            assertSame(unchecked, err.exception().orElseThrow());
            assertSame(unchecked, err.exceptionOrNull());
            assertSame(unchecked, err.toException());
            assertSame(unchecked, err.toRuntimeException());
        }
    }

    // -----------------------------------------------------------------------
    // Covariant Err.withContext / Err.mapErr & contextual err() factories
    // -----------------------------------------------------------------------

    enum SampleCode { NOT_FOUND }

    @Test
    @DisplayName("Err.withContext and Err.mapErr return covariant Err types supporting chaining into .into*() conversions")
    void errCovariantWithContextAndMapErrChainInto() {
        Result.Err<Integer> resErr = Result.err("root");
        Result.Err<Integer> resCtx = resErr.withContext("step %d", 1);
        Result<String> propagatedFromRes = resCtx.into();
        assertEquals("step 1: root", assertErr(propagatedFromRes).message());

        Result<String> mappedFromRes = resErr.mapErr(e -> e.withContext("mapped")).into();
        assertEquals("mapped: root", assertErr(mappedFromRes).message());

        // Chaining directly from Result.err(e).withContext(...).into() infers return target type
        Result<String> directChain = Result.err("boom").withContext("ctx %s", "A").into();
        assertEquals("ctx A: boom", assertErr(directChain).message());

        IntResult.Err intErr = IntResult.err("root").withContext("int %d", 1);
        assertEquals("int 1: root", assertErr(intErr.into()).message());
        assertEquals("mapped: int 1: root", assertErr(intErr.mapErr(e -> e.withContext("mapped")).intoVoid()).message());

        LongResult.Err longErr = LongResult.err("root").withContext("long %d", 2);
        assertEquals("long 2: root", assertErr(longErr.into()).message());
        assertEquals("mapped: long 2: root", assertErr(longErr.mapErr(e -> e.withContext("mapped")).intoInt()).message());

        DoubleResult.Err dblErr = DoubleResult.err("root").withContext("dbl %d", 3);
        assertEquals("dbl 3: root", assertErr(dblErr.into()).message());
        assertEquals("mapped: dbl 3: root", assertErr(dblErr.mapErr(e -> e.withContext("mapped")).intoLong()).message());

        VoidResult.Err voidErr = VoidResult.err("root").withContext("void %d", 4);
        assertEquals("void 4: root", assertErr(voidErr.into()).message());
        assertEquals("mapped: void 4: root", assertErr(voidErr.mapErr(e -> e.withContext("mapped")).intoDouble()).message());

        // Through AnyErrVariant interface
        AnyErrVariant variant = resErr;
        Result<String> viaVariant = variant.withContext("via %s", "variant").into();
        assertEquals("via variant: root", assertErr(viaVariant).message());
        Result<String> mappedViaVariant = variant.mapErr(e -> e.withContext("m")).into();
        assertEquals("m: root", assertErr(mappedViaVariant).message());
    }

    @Test
    @DisplayName("contextual err() factories wrap Failure, Exception, and Enum with formatted context across all Result types")
    void contextualErrFactoriesAcrossAllResultTypes() {
        var io = new java.io.IOException("disk");
        var base = Failure.from("leaf");

        // Generic Result<String> infers target type directly without .into()
        Result<String> rEx = Result.err(io, "reading '%s'", "a.txt");
        Result<String> rEnum = Result.err(SampleCode.NOT_FOUND, "id %d", 7);
        Result<String> rAny = Result.err(base, "outer %s", "ctx");
        assertEquals("reading 'a.txt': IOException: disk", assertErr(rEx).message());
        assertSame(io, assertErr(rEx).exception().orElseThrow());
        assertSame(io, assertErr(rEx).exceptionOrNull());
        assertEquals("id 7: NOT_FOUND", assertErr(rEnum).message());
        assertEquals(java.util.Optional.of(SampleCode.NOT_FOUND), assertErr(rEnum).findEnum(SampleCode.class));
        assertEquals("outer ctx: leaf", assertErr(rAny).message());

        // Primitive & Void Result variants
        assertEquals("reading 'a.txt': IOException: disk", assertErr(IntResult.err(io, "reading '%s'", "a.txt")).message());
        assertEquals("id 7: NOT_FOUND", assertErr(IntResult.err(SampleCode.NOT_FOUND, "id %d", 7)).message());
        assertEquals("outer ctx: leaf", assertErr(IntResult.err(base, "outer %s", "ctx")).message());

        assertEquals("reading 'a.txt': IOException: disk", assertErr(LongResult.err(io, "reading '%s'", "a.txt")).message());
        assertEquals("id 7: NOT_FOUND", assertErr(LongResult.err(SampleCode.NOT_FOUND, "id %d", 7)).message());
        assertEquals("outer ctx: leaf", assertErr(LongResult.err(base, "outer %s", "ctx")).message());

        assertEquals("reading 'a.txt': IOException: disk", assertErr(DoubleResult.err(io, "reading '%s'", "a.txt")).message());
        assertEquals("id 7: NOT_FOUND", assertErr(DoubleResult.err(SampleCode.NOT_FOUND, "id %d", 7)).message());
        assertEquals("outer ctx: leaf", assertErr(DoubleResult.err(base, "outer %s", "ctx")).message());

        assertEquals("reading 'a.txt': IOException: disk", assertErr(VoidResult.err(io, "reading '%s'", "a.txt")).message());
        assertEquals("id 7: NOT_FOUND", assertErr(VoidResult.err(SampleCode.NOT_FOUND, "id %d", 7)).message());
        assertEquals("outer ctx: leaf", assertErr(VoidResult.err(base, "outer %s", "ctx")).message());
    }
}
