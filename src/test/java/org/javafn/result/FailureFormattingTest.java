package org.javafn.result;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class FailureFormattingTest {

    enum ValidationCode implements Failure.CustomFailure {
        MISSING_FIELD,
        OUT_OF_RANGE;
        @Override public String message() { return name(); }
    }

    record MultilineCustomFailure(String body) implements Failure.CustomFailure {
        @Override
        public String message() {
            return body;
        }
    }

    @Test
    @DisplayName("single-leaf context chains render inline separated by ': '")
    void testInlineContextChainOverLeaf() {
        var err = Failure.from("connection refused")
                .withContext("connecting to db")
                .withContext("loading user profile")
                .withContext("GET /users/42");

        assertEquals(
                "GET /users/42: loading user profile: connecting to db: connection refused",
                err.message()
        );
    }

    @Test
    @DisplayName("root FailureSet renders items separated by newlines without bullets")
    void testRootFailureSetUnbulleted() {
        var err = Failure.joined(
                Failure.from("first error"),
                ValidationCode.MISSING_FIELD.withContext("field 'name'"),
                Failure.from(new IOException("disk full"))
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
    @DisplayName("ContextualFailure over FailureSet renders a header followed by indented ASCII bullets")
    void testContextOverFailureSet() {
        var err = Failure.joined(
                Failure.from("missing id"),
                ValidationCode.OUT_OF_RANGE.withContext("age")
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
    @DisplayName("chained contexts over FailureSet collapse into a single header line")
    void testChainedContextsOverFailureSet() {
        var err = Failure.joined(
                Failure.from("bad header"),
                Failure.from("truncated body")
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
    @DisplayName("nested contextual FailureSets indent cleanly at each ContextualFailure level")
    void testNestedContextualLists() {
        var row1 = Failure.joined(
                Failure.from("missing id"),
                Failure.from("invalid date")
        ).withContext("row 1");

        var row2 = Failure.from("value out of range").withContext("row 2");

        var row3Deep = Failure.joined(
                Failure.from("lat out of bounds"),
                Failure.from("lon out of bounds")
        ).withContext("coordinates");
        var row3 = Failure.joined(
                row3Deep,
                Failure.from("unknown CRS")
        ).withContext("row 3");

        var batch = Failure.joined(row1, row2, row3).withContext("importing batch");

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
    @DisplayName("unlabeled nested FailureSets visually flatten at the current indentation level")
    void testUnlabeledNestedFailureSetsFlattenVisually() {
        var inner = Failure.joined(Failure.from("b"), Failure.from("c"));
        var deeper = Failure.joined(Failure.from("d"), Failure.from("e"));
        var middle = Failure.joined(inner, deeper);
        var root = Failure.joined(Failure.from("a"), middle, Failure.from("f"));

        // Structural AST is still nested
        var rootList = assertInstanceOf(Failure.FailureSet.class, root);
        assertEquals(3, rootList.failures().size());
        assertInstanceOf(Failure.FailureSet.class, rootList.failures().get(1));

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

        // And inside a contextual FailureSet (all peers at depth 1 with bullets)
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
        var rootLeaf = new MultilineCustomFailure("line 1\r\nline 2\nline 3\n\n");
        assertEquals("line 1\nline 2\nline 3", rootLeaf.format(Failure.FormatOptions.DEFAULT));

        // Unbulleted ContextualFailure over multi-line leaf: continuation lines indent by one level
        var ctxLeaf = Failure.from("line 1\nline 2").withContext("sql error");
        assertEquals(
                """
                sql error: line 1
                  line 2""",
                ctxLeaf.message()
        );

        // Bulleted multi-line leaf and bulleted contextual multi-line leaf inside FailureSet
        var list = Failure.joined(
                new MultilineCustomFailure("first line\nsecond line"),
                Failure.from("detail 1\ndetail 2").withContext("sub-check")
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
        assertEquals("ctx: ", Failure.from("").withContext("ctx").message());
    }

    @Test
    @DisplayName("format(FormatOptions) applies custom indent and bullet strings and validates non-null arguments")
    void testCustomFormatOptions() {
        var tree = Failure.joined(
                Failure.from("alpha\nalpha-cont"),
                Failure.joined(
                        Failure.from("beta"),
                        Failure.from("gamma")
                ).withContext("group")
        ).withContext("top");

        var custom = new Failure.FormatOptions("    ", "* ");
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
        assertThrows(NullPointerException.class, () -> new Failure.FormatOptions(null, "- "));
        assertThrows(NullPointerException.class, () -> new Failure.FormatOptions("  ", null));
    }

    @Test
    @DisplayName("message() never embeds stack traces for ExceptionFailure trees")
    void testNoStackTracesInMessage() {
        var ex = new IOException("socket closed");
        var tree = Failure.joined(
                Failure.from(ex).withContext("reading response"),
                Failure.from("retry exhausted")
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
        assertFalse(rendered.contains(FailureFormattingTest.class.getName()));
    }
}
