package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class AnyErrorFormattingTest {

    enum ValidationCode {
        MISSING_FIELD,
        OUT_OF_RANGE
    }

    record MultilineCustomError(String body) implements AnyError.CustomError {
        @Override
        public String message() {
            return body;
        }
    }

    @Test
    @DisplayName("single-leaf context chains render inline separated by ': '")
    void testInlineContextChainOverLeaf() {
        var err = AnyError.from("connection refused")
                .withContext("connecting to db")
                .withContext("loading user profile")
                .withContext("GET /users/42");

        assertEquals(
                "GET /users/42: loading user profile: connecting to db: connection refused",
                err.message()
        );
    }

    @Test
    @DisplayName("root ErrorList renders items separated by newlines without bullets")
    void testRootErrorListUnbulleted() {
        var err = AnyError.joined(
                AnyError.from("first error"),
                AnyError.from(ValidationCode.MISSING_FIELD).withContext("field 'name'"),
                AnyError.from(new IOException("disk full"))
        );

        assertEquals(
                """
                first error
                field 'name': MISSING_FIELD
                IOException: disk full""",
                err.message()
        );
    }

    @Test
    @DisplayName("ErrorWithContext over ErrorList renders a header followed by indented ASCII bullets")
    void testContextOverErrorList() {
        var err = AnyError.joined(
                AnyError.from("missing id"),
                AnyError.from(ValidationCode.OUT_OF_RANGE).withContext("age")
        ).withContext("validating record");

        assertEquals(
                """
                validating record:
                  - missing id
                  - age: OUT_OF_RANGE""",
                err.message()
        );
    }

    @Test
    @DisplayName("chained contexts over ErrorList collapse into a single header line")
    void testChainedContextsOverErrorList() {
        var err = AnyError.joined(
                AnyError.from("bad header"),
                AnyError.from("truncated body")
        ).withContext("parsing payload").withContext("handling request");

        assertEquals(
                """
                handling request: parsing payload:
                  - bad header
                  - truncated body""",
                err.message()
        );
    }

    @Test
    @DisplayName("nested contextual ErrorLists indent cleanly at each ErrorWithContext level")
    void testNestedContextualLists() {
        var row1 = AnyError.joined(
                AnyError.from("missing id"),
                AnyError.from("invalid date")
        ).withContext("row 1");

        var row2 = AnyError.from("value out of range").withContext("row 2");

        var row3Deep = AnyError.joined(
                AnyError.from("lat out of bounds"),
                AnyError.from("lon out of bounds")
        ).withContext("coordinates");
        var row3 = AnyError.joined(
                row3Deep,
                AnyError.from("unknown CRS")
        ).withContext("row 3");

        var batch = AnyError.joined(row1, row2, row3).withContext("importing batch");

        assertEquals(
                """
                importing batch:
                  - row 1:
                    - missing id
                    - invalid date
                  - row 2: value out of range
                  - row 3:
                    - coordinates:
                      - lat out of bounds
                      - lon out of bounds
                    - unknown CRS""",
                batch.message()
        );
    }

    @Test
    @DisplayName("unlabeled nested ErrorLists visually flatten at the current indentation level")
    void testUnlabeledNestedErrorListsFlattenVisually() {
        var inner = AnyError.joined(AnyError.from("b"), AnyError.from("c"));
        var deeper = AnyError.joined(AnyError.from("d"), AnyError.from("e"));
        var middle = AnyError.joined(inner, deeper);
        var root = AnyError.joined(AnyError.from("a"), middle, AnyError.from("f"));

        // Structural AST is still nested
        var rootList = assertInstanceOf(AnyError.ErrorList.class, root);
        assertEquals(3, rootList.errors().size());
        assertInstanceOf(AnyError.ErrorList.class, rootList.errors().get(1));

        // Rendered output flattens unlabeled lists at root (unbulleted)
        assertEquals(
                """
                a
                b
                c
                d
                e
                f""",
                root.message()
        );

        // And inside a contextual ErrorList (all peers at depth 1 with bullets)
        var labeled = root.withContext("all checks failed");
        assertEquals(
                """
                all checks failed:
                  - a
                  - b
                  - c
                  - d
                  - e
                  - f""",
                labeled.message()
        );
    }

    @Test
    @DisplayName("multi-line leaf messages align continuation lines cleanly under root, context, and bullets")
    void testMultilineLeafAlignment() {
        // Root leaf via format(): continuation lines stay unindented; CRLF normalized and trailing newlines trimmed
        var rootLeaf = new MultilineCustomError("line 1\r\nline 2\nline 3\n\n");
        assertEquals("line 1\nline 2\nline 3", rootLeaf.format(AnyError.FormatOptions.DEFAULT));

        // Unbulleted ErrorWithContext over multi-line leaf: continuation lines indent by one level
        var ctxLeaf = AnyError.from("line 1\nline 2").withContext("sql error");
        assertEquals(
                """
                sql error: line 1
                  line 2""",
                ctxLeaf.message()
        );

        // Bulleted multi-line leaf and bulleted contextual multi-line leaf inside ErrorList
        var list = AnyError.joined(
                new MultilineCustomError("first line\nsecond line"),
                AnyError.from("detail 1\ndetail 2").withContext("sub-check")
        ).withContext("report");

        assertEquals(
                """
                report:
                  - first line
                    second line
                  - sub-check: detail 1
                    detail 2""",
                list.message()
        );

        // Empty string leaf does not crash
        assertEquals("ctx: ", AnyError.from("").withContext("ctx").message());
    }

    @Test
    @DisplayName("format(FormatOptions) applies custom indent and bullet strings and validates non-null arguments")
    void testCustomFormatOptions() {
        var tree = AnyError.joined(
                AnyError.from("alpha\nalpha-cont"),
                AnyError.joined(
                        AnyError.from("beta"),
                        AnyError.from("gamma")
                ).withContext("group")
        ).withContext("top");

        var custom = new AnyError.FormatOptions("    ", "* ");
        assertEquals(
                """
                top:
                    * alpha
                      alpha-cont
                    * group:
                        * beta
                        * gamma""",
                tree.format(custom)
        );

        assertThrows(NullPointerException.class, () -> tree.format(null));
        assertThrows(NullPointerException.class, () -> new AnyError.FormatOptions(null, "- "));
        assertThrows(NullPointerException.class, () -> new AnyError.FormatOptions("  ", null));
    }

    @Test
    @DisplayName("message() never embeds stack traces for ExceptionError trees")
    void testNoStackTracesInMessage() {
        var ex = new IOException("socket closed");
        var tree = AnyError.joined(
                AnyError.from(ex).withContext("reading response"),
                AnyError.from("retry exhausted")
        ).withContext("http call");

        String rendered = tree.message();
        assertEquals(
                """
                http call:
                  - reading response: IOException: socket closed
                  - retry exhausted""",
                rendered
        );
        assertFalse(rendered.contains("\tat "));
        assertFalse(rendered.contains(AnyErrorFormattingTest.class.getName()));
    }
}
