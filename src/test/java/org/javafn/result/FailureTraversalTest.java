package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class FailureTraversalTest {

    enum HttpCode {
        BAD_REQUEST,
        NOT_FOUND,
        CONFLICT
    }

    enum AuthCode {
        EXPIRED_TOKEN,
        FORBIDDEN
    }

    record AuditError(String auditId, String detail) implements Failure.CustomFailure {
        @Override
        public String message() {
            return "[" + auditId + "] " + detail;
        }
    }

    record ExceptionCarryingCustomFailure(String tag, Exception cause) implements Failure.CustomFailure {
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
    @DisplayName("walk() visits single leaf and nested ContextualFailure/FailureSet trees in strict pre-order")
    void testWalkPreOrder() {
        var leaf1 = Failure.from("leaf-1");
        assertEquals(List.of(leaf1), leaf1.walk().toList());

        var leaf2 = Failure.from(HttpCode.NOT_FOUND);
        var leaf3 = new AuditError("AUD-1", "missing signature");
        var innerCtx = leaf2.withContext("inner");
        var innerList = Failure.joined(innerCtx, leaf3);
        var outerList = Failure.joined(leaf1, innerList);
        var root = outerList.withContext("root");

        assertEquals(
                List.of(root, outerList, leaf1, innerList, innerCtx, leaf2, leaf3),
                root.walk().toList()
        );
    }

    @Test
    @DisplayName("leaves() returns only LeafFailure nodes in pre-order, skipping branch nodes")
    void testLeaves() {
        var strErr = Failure.from("plain");
        var exErr = Failure.from(new IOException("disk"));
        var enumErr = Failure.from(HttpCode.BAD_REQUEST);
        var customErr = new AuditError("AUD-2", "invalid hash");

        var tree = Failure.joined(
                strErr.withContext("step 1"),
                Failure.joined(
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
    @DisplayName("findAll and findFirst match concrete variants, CustomFailure subtypes, and super-interfaces")
    void testFindAllAndFindFirst() {
        var str1 = Failure.from("first string");
        var str2 = Failure.from("second string");
        var audit1 = new AuditError("AUD-1", "first audit");
        var audit2 = new AuditError("AUD-2", "second audit");
        var enumErr = Failure.from(HttpCode.CONFLICT);

        var ctx1 = str1.withContext("c1");
        var innerList = Failure.joined(audit1, str2);
        var rootList = Failure.joined(ctx1, innerList, enumErr, audit2);
        var root = rootList.withContext("root");

        // Concrete leaf variant
        assertEquals(List.of(str1, str2), root.findAll(Failure.StringFailure.class).toList());
        assertEquals(Optional.of(str1), root.findFirst(Failure.StringFailure.class));

        // CustomFailure subtype and CustomFailure interface
        assertEquals(List.of(audit1, audit2), root.findAll(AuditError.class).toList());
        assertEquals(Optional.of(audit1), root.findFirst(AuditError.class));
        assertEquals(List.of(audit1, audit2), root.findAll(Failure.CustomFailure.class).toList());

        // Branch variants
        assertEquals(List.of(root, ctx1), root.findAll(Failure.ContextualFailure.class).toList());
        assertEquals(List.of(rootList, innerList), root.findAll(Failure.FailureSet.class).toList());

        // Super-interface LeafFailure matches leaves()
        assertEquals(root.leaves().toList(), root.findAll(Failure.LeafFailure.class).toList());

        // Absent type
        assertEquals(List.of(), root.findAll(Failure.ExceptionFailure.class).toList());
        assertTrue(root.findFirst(Failure.ExceptionFailure.class).isEmpty());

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
        var tree = Failure.joined(
                Failure.from("no exception here"),
                Failure.from(HttpCode.BAD_REQUEST),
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

        var tree = Failure.joined(
                Failure.from("header"),
                Failure.from(fnf).withContext("open file"),
                Failure.joined(
                        Failure.from(iae),
                        Failure.from(io).withContext("socket")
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
    @DisplayName("exceptions() includes exceptions surfaced by CustomFailure overriding ownException()")
    void testCustomFailureOwnException() {
        var io = new IOException("custom io");
        var custom = new ExceptionCarryingCustomFailure("storage", io);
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
        var tree = Failure.joined(
                Failure.from("non-enum"),
                Failure.from(AuthCode.EXPIRED_TOKEN).withContext("auth"),
                Failure.joined(
                        Failure.from(HttpCode.NOT_FOUND),
                        Failure.from(AuthCode.FORBIDDEN),
                        Failure.from(HttpCode.CONFLICT).withContext("write")
                ).withContext("request")
        ).withContext("gateway");

        assertEquals(List.of(HttpCode.NOT_FOUND, HttpCode.CONFLICT), tree.findEnums(HttpCode.class).toList());
        assertEquals(Optional.of(HttpCode.NOT_FOUND), tree.findEnum(HttpCode.class));

        assertEquals(List.of(AuthCode.EXPIRED_TOKEN, AuthCode.FORBIDDEN), tree.findEnums(AuthCode.class).toList());
        assertEquals(Optional.of(AuthCode.EXPIRED_TOKEN), tree.findEnum(AuthCode.class));

        // Enum type not present in tree
        var stringOnly = Failure.from("just text");
        assertEquals(List.of(), stringOnly.findEnums(HttpCode.class).toList());
        assertTrue(stringOnly.findEnum(HttpCode.class).isEmpty());

        // Null guard
        assertThrows(NullPointerException.class, () -> tree.findEnums(null));
        assertThrows(NullPointerException.class, () -> tree.findEnum(null));
    }
}
