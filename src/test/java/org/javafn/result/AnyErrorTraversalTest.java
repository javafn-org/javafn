package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AnyErrorTraversalTest {

    enum HttpCode {
        BAD_REQUEST,
        NOT_FOUND,
        CONFLICT
    }

    enum AuthCode {
        EXPIRED_TOKEN,
        FORBIDDEN
    }

    record AuditError(String auditId, String detail) implements AnyError.CustomError {
        @Override
        public String message() {
            return "[" + auditId + "] " + detail;
        }
    }

    record ExceptionCarryingCustomError(String tag, Exception cause) implements AnyError.CustomError {
        @Override
        public String message() {
            return tag + ": " + cause.getMessage();
        }

        @Override
        public Optional<Exception> ownException() {
            return Optional.of(cause);
        }
    }

    // -----------------------------------------------------------------------
    // walk() & leaves()
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("walk() visits single leaf and nested ErrorWithContext/ErrorList trees in strict pre-order")
    void testWalkPreOrder() {
        var leaf1 = AnyError.from("leaf-1");
        assertEquals(List.of(leaf1), leaf1.walk().toList());

        var leaf2 = AnyError.from(HttpCode.NOT_FOUND);
        var leaf3 = new AuditError("AUD-1", "missing signature");
        var innerCtx = leaf2.withContext("inner");
        var innerList = AnyError.joined(innerCtx, leaf3);
        var outerList = AnyError.joined(leaf1, innerList);
        var root = outerList.withContext("root");

        assertEquals(
                List.of(root, outerList, leaf1, innerList, innerCtx, leaf2, leaf3),
                root.walk().toList()
        );
    }

    @Test
    @DisplayName("leaves() returns only LeafError nodes in pre-order, skipping branch nodes")
    void testLeaves() {
        var strErr = AnyError.from("plain");
        var exErr = AnyError.from(new IOException("disk"));
        var enumErr = AnyError.from(HttpCode.BAD_REQUEST);
        var customErr = new AuditError("AUD-2", "invalid hash");

        var tree = AnyError.joined(
                strErr.withContext("step 1"),
                AnyError.joined(
                        exErr.withContext("read").withContext("step 2"),
                        enumErr
                ).withContext("nested"),
                customErr
        ).withContext("pipeline");

        assertEquals(List.of(strErr, exErr, enumErr, customErr), tree.leaves().toList());
    }

    // -----------------------------------------------------------------------
    // findAll(Class) & findFirst(Class)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("findAll and findFirst match concrete variants, CustomError subtypes, and super-interfaces")
    void testFindAllAndFindFirst() {
        var str1 = AnyError.from("first string");
        var str2 = AnyError.from("second string");
        var audit1 = new AuditError("AUD-1", "first audit");
        var audit2 = new AuditError("AUD-2", "second audit");
        var enumErr = AnyError.from(HttpCode.CONFLICT);

        var ctx1 = str1.withContext("c1");
        var innerList = AnyError.joined(audit1, str2);
        var rootList = AnyError.joined(ctx1, innerList, enumErr, audit2);
        var root = rootList.withContext("root");

        // Concrete leaf variant
        assertEquals(List.of(str1, str2), root.findAll(AnyError.StringError.class).toList());
        assertEquals(Optional.of(str1), root.findFirst(AnyError.StringError.class));

        // CustomError subtype and CustomError interface
        assertEquals(List.of(audit1, audit2), root.findAll(AuditError.class).toList());
        assertEquals(Optional.of(audit1), root.findFirst(AuditError.class));
        assertEquals(List.of(audit1, audit2), root.findAll(AnyError.CustomError.class).toList());

        // Branch variants
        assertEquals(List.of(root, ctx1), root.findAll(AnyError.ErrorWithContext.class).toList());
        assertEquals(List.of(rootList, innerList), root.findAll(AnyError.ErrorList.class).toList());

        // Super-interface LeafError matches leaves()
        assertEquals(root.leaves().toList(), root.findAll(AnyError.LeafError.class).toList());

        // Absent type
        assertEquals(List.of(), root.findAll(AnyError.ExceptionError.class).toList());
        assertTrue(root.findFirst(AnyError.ExceptionError.class).isEmpty());

        // Null guard
        assertThrows(NullPointerException.class, () -> root.findAll(null));
        assertThrows(NullPointerException.class, () -> root.findFirst(null));
    }

    // -----------------------------------------------------------------------
    // exceptions() & findException(Class)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("exceptions() returns empty stream when tree contains no exceptions")
    void testExceptionsEmpty() {
        var tree = AnyError.joined(
                AnyError.from("no exception here"),
                AnyError.from(HttpCode.BAD_REQUEST),
                new AuditError("AUD-3", "clean")
        ).withContext("validation");

        assertEquals(List.of(), tree.exceptions().toList());
        assertTrue(tree.findException(Exception.class).isEmpty());
    }

    @Test
    @DisplayName("exceptions() and findException(Class) find exact and superclass matches in pre-order")
    void testExceptionsAndFindException() {
        var fnf = new FileNotFoundException("missing.txt");
        var iae = new IllegalArgumentException("bad arg");
        var io = new IOException("connection reset");

        var tree = AnyError.joined(
                AnyError.from("header"),
                AnyError.from(fnf).withContext("open file"),
                AnyError.joined(
                        AnyError.from(iae),
                        AnyError.from(io).withContext("socket")
                ).withContext("io batch")
        ).withContext("job");

        assertEquals(List.of(fnf, iae, io), tree.exceptions().toList());

        // Exact subtype match
        assertSame(fnf, tree.findException(FileNotFoundException.class).orElseThrow());
        assertSame(iae, tree.findException(IllegalArgumentException.class).orElseThrow());

        // Superclass match returns first matching exception in pre-order (FileNotFoundException extends IOException)
        assertSame(fnf, tree.findException(IOException.class).orElseThrow());
        assertSame(fnf, tree.findException(Exception.class).orElseThrow());
        assertSame(iae, tree.findException(RuntimeException.class).orElseThrow());

        // Non-matching type
        assertTrue(tree.findException(IllegalStateException.class).isEmpty());

        // Null guard
        assertThrows(NullPointerException.class, () -> tree.findException(null));
    }

    @Test
    @DisplayName("exceptions() includes exceptions surfaced by CustomError overriding ownException()")
    void testCustomErrorOwnException() {
        var io = new IOException("custom io");
        var custom = new ExceptionCarryingCustomError("storage", io);
        var tree = custom.withContext("while saving");

        assertEquals(List.of(io), tree.exceptions().toList());
        assertSame(io, tree.findException(IOException.class).orElseThrow());
    }

    // -----------------------------------------------------------------------
    // findEnums(Class) & findEnum(Class)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("findEnums and findEnum filter by requested enum class in pre-order across nested trees")
    void testFindEnumsAndFindEnum() {
        var tree = AnyError.joined(
                AnyError.from("non-enum"),
                AnyError.from(AuthCode.EXPIRED_TOKEN).withContext("auth"),
                AnyError.joined(
                        AnyError.from(HttpCode.NOT_FOUND),
                        AnyError.from(AuthCode.FORBIDDEN),
                        AnyError.from(HttpCode.CONFLICT).withContext("write")
                ).withContext("request")
        ).withContext("gateway");

        assertEquals(List.of(HttpCode.NOT_FOUND, HttpCode.CONFLICT), tree.findEnums(HttpCode.class).toList());
        assertEquals(Optional.of(HttpCode.NOT_FOUND), tree.findEnum(HttpCode.class));

        assertEquals(List.of(AuthCode.EXPIRED_TOKEN, AuthCode.FORBIDDEN), tree.findEnums(AuthCode.class).toList());
        assertEquals(Optional.of(AuthCode.EXPIRED_TOKEN), tree.findEnum(AuthCode.class));

        // Enum type not present in tree
        var stringOnly = AnyError.from("just text");
        assertEquals(List.of(), stringOnly.findEnums(HttpCode.class).toList());
        assertTrue(stringOnly.findEnum(HttpCode.class).isEmpty());

        // Null guard
        assertThrows(NullPointerException.class, () -> tree.findEnums(null));
        assertThrows(NullPointerException.class, () -> tree.findEnum(null));
    }
}
