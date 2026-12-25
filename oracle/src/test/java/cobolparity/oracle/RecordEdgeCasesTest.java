package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.engine.RunStoppedException;
import cobolparity.frontend.Frontend;
import cobolparity.ir.DataItem;
import cobolparity.ir.Program;
import cobolparity.oracle.generator.SourceProgram;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

/**
 * Records and tables at their edges: subscripts, starts and lengths of 0, 1, the last one and one more, at the first
 * and the last byte of a record and one byte beyond it, read from bytes that are no digits and from numbers of more
 * than 32 bits, in the statements that take them. Group moves of every relative size, redefinitions larger than their
 * item, INITIALIZE, VALUE, and moves between parts that share bytes.
 *
 * <p>Where every reference of a check stays inside its record, its output and the bytes of its records must be
 * GnuCOBOL's. Where one reaches outside, or where a literal is moved into a part longer than its item, GnuCOBOL's
 * result depends on memory that it does not own, so only the stop of cobol-parity's run is checked, with what its
 * diagnostic says. Which checks stop is worked out here by the rules of docs/adr/0008-records-and-tables.md, from the
 * numbers that GnuCOBOL reads from each item, written down by hand.
 */
@Tag("oracle")
class RecordEdgeCasesTest {
    private static final int CHECKS_PER_PROGRAM = 100;
    private static final long MOST_STEPS = 10_000_000;
    private static final String THIRTY_TWO_BITS = "lies further from its record than GnuCOBOL can count in 32 bits";
    private static final String SHARED_BYTES = "share bytes, and GnuCOBOL's result depends on the order";

    /**
     * Records and statements, with # where the number of the check belongs.
     *
     * @param data entries at level 01 or 77 with the items below them
     * @param statements sentences that display without ending the line
     */
    private record Check(String data, String statements) {
        Check numbered(int number) {
            String n = Integer.toString(number);
            return new Check(data.replace("#", n), statements.replace("#", n));
        }
    }

    /** A check whose run stops, and a part of the diagnostic that says why. */
    private record Stop(Check check, String reason) {}

    private record Group(String name, List<Check> compared, List<Stop> stopped) {}

    private static final class Checks {
        private final List<Check> compared = new ArrayList<>();
        private final List<Stop> stopped = new ArrayList<>();

        /** @param references every reference that can stop the run, in the order in which the run gets to them */
        void add(String data, String statements, Where... references) {
            Optional<String> stop = Stream.of(references).map(Where::stop).flatMap(Optional::stream).findFirst();
            if (stop.isPresent()) {
                stopped.add(new Stop(new Check(data, statements), stop.get()));
            } else {
                compared.add(new Check(data, statements));
            }
        }

        void stops(String data, String statements, String reason) {
            stopped.add(new Stop(new Check(data, statements), reason));
        }

        Group named(String name) {
            return new Group(name, compared, stopped);
        }
    }

    /** The place of a reference, worked out as GnuCOBOL does it, with the products and sums of 32-bit integers. */
    private static final class Where {
        private final int recordSize;
        private final int itemLength;
        private long offset;
        private long length;
        private boolean fits = true;
        private boolean empty;
        private String negative = "";
        private boolean literal;

        /**
         * @param offset the offset of the item in its record, from 0
         * @param length the length of the item
         */
        Where(int recordSize, int offset, int length) {
            this.recordSize = recordSize;
            this.itemLength = length;
            this.offset = offset;
            this.length = length;
        }

        Where subscript(long value, int size) {
            long term = (value - 1) * size;
            fits &= isInt(term);
            offset += term;
            return this;
        }

        /** A reference modification. Without a length it takes the rest of the item. */
        Where part(long start, OptionalLong given) {
            long before = start - 1;
            fits &= isInt(before);
            offset += before;
            length = given.isPresent() ? given.getAsLong() : length - before;
            if (length < 0) {
                negative = "has the length " + length + ",";
            } else if (length == 0) {
                empty = true;
            } else {
                fits &= isInt(length);
            }
            return this;
        }

        Where part(long start, long length) {
            return part(start, OptionalLong.of(length));
        }

        /**
         * The same place as the receiver of a literal. GnuCOBOL makes the literal as long as the item and moves the
         * length of the part from it, so a part longer than its item gets bytes from memory that GnuCOBOL does not own.
         */
        Where receivingALiteral() {
            Where copy = new Where(recordSize, 0, itemLength);
            copy.offset = offset;
            copy.length = length;
            copy.fits = fits;
            copy.empty = empty;
            copy.negative = negative;
            copy.literal = true;
            return copy;
        }

        Optional<String> stop() {
            if (!negative.isEmpty()) {
                return Optional.of(negative);
            }
            if (empty) {
                return Optional.empty();
            }
            if (!fits) {
                return Optional.of(THIRTY_TWO_BITS);
            }
            if (offset < 0 || offset + length > recordSize) {
                return Optional.of("takes bytes " + (offset + 1) + " to " + (offset + length) + " of a record of "
                        + recordSize + ",");
            }
            if (literal && length > itemLength) {
                return Optional.of("more than its item of " + itemLength + ",");
            }
            return Optional.empty();
        }

        private static boolean isInt(long number) {
            return number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE;
        }
    }

    /**
     * An item that gives a subscript, a start or a length, with the numbers GnuCOBOL reads from it: as a plain
     * subscript or start, each byte counts as its distance from 0 and only the lower 32 bits are kept. Behind + or -
     * and as a length, an unsigned item of up to nine digits counts a byte that is no digit as 0.
     */
    private record Index(String picture, String value, int plain, int behindSign) {
        String entry(String name) {
            return "01 " + name + "# PIC " + picture + " VALUE " + value + ".\n";
        }

        /** The number with a literal added, as a 32-bit integer of C adds it. */
        long plus(int addend) {
            return behindSign + addend;
        }
    }

    @TestFactory
    List<DynamicTest> recordsMatchGnuCobol() {
        Oracle oracle = Oracle.open();
        return Stream.of(
                        subscripts(),
                        tablesInTables(),
                        elementsAsSubscripts(),
                        elementsOnTheirOwn(),
                        subscriptsInStatements(),
                        startsAndLengths(),
                        partsOfGroupsNumbersAndElements(),
                        partsOfLengthZero(),
                        groupMoves(),
                        largerRedefinitions(),
                        initialize(),
                        values(),
                        movesBetweenSharedBytes(),
                        severalReceivers(),
                        conditionNames())
                .map(group -> dynamicTest(group.name(), () -> {
                    assertTrue(group.compared().size() >= 10, group.compared().size() + " checks are compared");
                    requireSameResults(oracle, group.compared());
                    requireStops(group.stopped());
                }))
                .toList();
    }

    // Subscripts

    /** Inside its record for a subscript from -9 to 19: the record is 58 bytes, its table starts at the 21st. */
    private static final String TABLE = """
            01 G#.
                05 H# PIC X(20) VALUE "ABCDEFGHIJKLMNOPQRST".
                05 T# PIC X(2) OCCURS 9 VALUE "tt".
                05 E# PIC X(20) VALUE "abcdefghijklmnopqrst".
            """;
    private static final String FILL_TABLE = "MOVE \"a1b2c3d4e5f6g7h8i9\" TO G#(21:18).\n";

    private static Where element(long subscript) {
        return new Where(58, 20, 2).subscript(subscript, 2);
    }

    private static final List<Index> SUBSCRIPTS = List.of(
            new Index("9", "0", 0, 0),
            new Index("9", "1", 1, 1),
            new Index("9", "9", 9, 9),
            new Index("99", "10", 10, 10),
            new Index("99", "19", 19, 19),
            new Index("99", "20", 20, 20),
            new Index("S9", "-9", -9, -9),
            new Index("S99", "-10", -10, -10),
            new Index("S9", "-1", -1, -1),
            new Index("S9", "-0", 0, 0),
            new Index("9(10)", "4294967297", 1, 1),
            new Index("9(10)", "4294967315", 19, 19),
            new Index("9(10)", "4294967316", 20, 20),
            new Index("S9(10)", "-4294967287", 9, 9),
            new Index("9(18)", "8589934593", 1, 1),
            new Index("9(19)", "9223372036854775807", -1, -1),
            new Index("9(20)", "18446744073709551617", 1, 1),
            new Index("9(10)", "2147483647", 2147483647, 2147483647),
            new Index("9", "\":\"", 10, 0),
            new Index("9", "\";\"", 11, 0),
            new Index("9", "\"/\"", -1, 0),
            new Index("9", "\" \"", -16, 0),
            new Index("99", "\"0;\"", 11, 0),
            new Index("99", "\" 3\"", -157, 3),
            new Index("99", "\"1;\"", 21, 10),
            new Index("S99", "\" 3\"", -157, -157));

    private static Group subscripts() {
        Checks checks = new Checks();
        for (Index index : SUBSCRIPTS) {
            String data = TABLE + index.entry("I");
            checks.add(data, statementsWith("I#"), element(index.plain()), element(index.plain()));
            for (int addend : new int[] {0, 1, -1}) {
                String form = addend < 0 ? "I# - " + -addend : "I# + " + addend;
                // The sum is a 32-bit integer of C.
                long value = (int) index.plus(addend);
                checks.add(data, statementsWith(form), element(value), element(value));
            }
        }
        return checks.named("subscripts of a table");
    }

    private static String statementsWith(String subscript) {
        return FILL_TABLE + "DISPLAY T#(" + subscript + ") NO ADVANCING.\nMOVE \"**\" TO T#(" + subscript + ").\n";
    }

    /** A table of three groups of 3 bytes, from the 7th byte of a record of 21. */
    private static Group tablesInTables() {
        String table = """
                01 G#.
                    05 H# PIC X(6) VALUE "ABCDEF".
                    05 U# OCCURS 3.
                        10 C# PIC X OCCURS 2.
                        10 D# PIC 9.
                    05 E# PIC X(6) VALUE "abcdef".
                """;
        Checks checks = new Checks();
        for (int i = -2; i <= 6; i++) {
            for (int j = -1; j <= 4; j++) {
                String data = table + "01 I# PIC S9 VALUE " + i + ".\n01 J# PIC S9 VALUE " + j + ".\n";
                checks.add(data, """
                                MOVE "xy1zw2uv3" TO G#(7:9).
                                DISPLAY C#(I# J#) D#(I#) U#(I#) NO ADVANCING.
                                MOVE "*" TO C#(I# J#).
                                """,
                        new Where(21, 6, 1).subscript(i, 3).subscript(j, 1),
                        new Where(21, 8, 1).subscript(i, 3),
                        new Where(21, 6, 3).subscript(i, 3));
                checks.add(data, """
                                MOVE "xy1zw2uv3" TO G#(7:9).
                                DISPLAY C#(I# + 1 J# - 1) NO ADVANCING.
                                MOVE "*" TO D#(I# - 1).
                                """,
                        new Where(21, 6, 1).subscript(i + 1, 3).subscript(j - 1, 1),
                        new Where(21, 8, 1).subscript(i - 1, 3));
            }
        }
        return checks.named("subscripts of a table in a table");
    }

    /** The elements of a table of 3 digits, between two more, pick elements of another table. */
    private static Group elementsAsSubscripts() {
        String digits = """
                01 K#.
                    05 KH# PIC 9 VALUE 7.
                    05 KT# PIC 9 OCCURS 3.
                    05 KE# PIC 9 VALUE 8.
                """;
        int[] digitAt = {7, 1, 2, 3, 8};
        Checks checks = new Checks();
        for (int j = -1; j <= 5; j++) {
            String data = TABLE + digits + "01 J# PIC S9 VALUE " + j + ".\n";
            Where digit = new Where(5, 1, 1).subscript(j, 1);
            if (digit.stop().isPresent()) {
                checks.add(data, "DISPLAY T#(KT#(J#)) NO ADVANCING.\n", digit);
                continue;
            }
            int picked = digitAt[j];
            for (String statement : List.of(
                    "DISPLAY KT#(J#) T#(KT#(J#)) NO ADVANCING.\nMOVE \"**\" TO T#(KT#(J#)).\n",
                    "MOVE T#(KT#(J#)) TO H#(KT#(J#):2).\nDISPLAY H# NO ADVANCING.\n",
                    "IF T#(KT#(J#)) = \"d4\" DISPLAY \"=\" NO ADVANCING END-IF.\n")) {
                checks.add(data, FILL_TABLE + "MOVE \"123\" TO K#(2:3).\n" + statement, element(picked));
            }
        }
        return checks.named("elements of a table as subscripts");
    }

    /**
     * Elements of a table. On its own, GnuCOBOL reads an element as if it had a sign, also when it has none: a last byte
     * that is no digit, no digit with a negative sign and no space becomes 0, in the element too, and the other bytes
     * count as their distance from 0. Behind + or - and as a length, it reads an element as a plain item.
     */
    private static final List<Index> ELEMENT_BYTES = List.of(
            new Index("99", "\"12\"", 12, 12),
            new Index("99", "\"1)\"", 10, 10),
            new Index("99", "\"1:\"", 10, 10),
            new Index("99", "\"1;\"", 10, 10),
            new Index("99", "\"1?\"", 10, 10),
            new Index("99", "\"1/\"", 10, 10),
            new Index("99", "\"1(\"", 10, 10),
            new Index("99", "\"1*\"", 10, 10),
            new Index("99", "\"0A\"", 0, 0),
            new Index("99", "\"1q\"", -11, 10),
            new Index("99", "\"0p\"", 0, 0),
            new Index("99", "\"0y\"", -9, 0),
            new Index("99", "\")1\"", -69, 1),
            new Index("99", "\"1 \"", -6, 10),
            new Index("99", "\" 1\"", -159, 1),
            new Index("99", "\"/5\"", -5, 5),
            new Index("9", "\":\"", 0, 0),
            new Index("9", "\"q\"", -1, 0),
            new Index("9", "\" \"", -16, 0),
            new Index("S99", "\"1:\"", 10, 10),
            new Index("S99", "\"1r\"", -12, -12));

    /** Elements with bytes that are no digits as subscripts, starts, lengths and the count of a PERFORM. */
    private static Group elementsOnTheirOwn() {
        Checks checks = new Checks();
        for (Index index : ELEMENT_BYTES) {
            int length = index.picture().replace("S", "").length();
            String table = "01 K#.\n    05 KT# PIC " + index.picture() + " OCCURS 2.\n";
            String fill = "MOVE " + index.value() + " TO K#(" + (length + 1) + ":" + length + ").\n";
            String data = TABLE + table;
            checks.add(data, FILL_TABLE + fill + "DISPLAY T#(KT#(2)) NO ADVANCING.\nDISPLAY K# NO ADVANCING.\n",
                    element(index.plain()));
            checks.add(data, FILL_TABLE + fill + "DISPLAY T#(KT#(2) + 1) K# NO ADVANCING.\n",
                    element((int) index.plus(1)));
            checks.add(data, FILL_TABLE + fill + "MOVE \"**\" TO T#(KT#(2) - 1).\nDISPLAY G# K# NO ADVANCING.\n",
                    element((int) index.plus(-1)));
            checks.add(data, fill + "PERFORM KT#(2) TIMES\nDISPLAY \"*\" NO ADVANCING\nEND-PERFORM.\n"
                    + "DISPLAY K# NO ADVANCING.\n");
            String parts = PARTS + table;
            checks.add(parts, fill + "DISPLAY \"[\" X#(KT#(2):2) \"]\" K# NO ADVANCING.\n",
                    x().part(index.plain(), 2));
            checks.add(parts, fill + "DISPLAY \"[\" X#(KT#(2) + 1:2) \"]\" K# NO ADVANCING.\n",
                    x().part((int) index.plus(1), 2));
            checks.add(parts, fill + "DISPLAY \"[\" X#(1:KT#(2)) \"]\" K# NO ADVANCING.\n",
                    x().part(1, index.behindSign()));
            Where rest = x().part(index.plain(), OptionalLong.empty());
            checks.add(parts, fill + "MOVE \"0123456789abcdef\" TO X#(KT#(2):).\nDISPLAY G# K# NO ADVANCING.\n",
                    rest, rest.receivingALiteral());
        }
        return checks.named("elements of a table on their own");
    }

    /**
     * Elements of a table of numbers, NT(0) and NT(5) included, in every statement that takes a number. The record
     * has 12 bytes, so NT from 0 to 5 lies inside it.
     */
    private static Group subscriptsInStatements() {
        String table = """
                01 N#.
                    05 NH# PIC 9(2) VALUE 11.
                    05 NT# PIC S9(2) OCCURS 4.
                    05 NE# PIC 9(2) VALUE 99.
                01 Q# PIC S9(3) VALUE 0.
                01 R# PIC S9(3) VALUE 0.
                """;
        String fill = "MOVE 12 TO NT#(1). MOVE -34 TO NT#(2).\nMOVE 56 TO NT#(3). MOVE -78 TO NT#(4).\n";
        List<String> statements = List.of(
                "ADD NT#(I#) TO NT#(1) NT#(I#).",
                "ADD 1 NT#(I#) GIVING Q#.",
                "SUBTRACT NT#(I#) FROM Q#.",
                "SUBTRACT 7 FROM NT#(I#) GIVING R#.",
                "MULTIPLY 3 BY NT#(I#).",
                "MULTIPLY NT#(I#) BY 2 GIVING Q# R#.",
                "DIVIDE NT#(I#) INTO 100 GIVING Q# REMAINDER R#.",
                "DIVIDE 7 INTO NT#(I#).",
                "COMPUTE NT#(I#) = NT#(I#) * 2 - NT#(1).",
                "COMPUTE Q# NT#(I#) = NT#(I#) / 3.",
                "IF NT#(I#) > 0 DISPLAY \"P\" NO ADVANCING\nELSE DISPLAY \"N\" NO ADVANCING END-IF.",
                "IF NT#(I#) = NH# OR NE# DISPLAY \"=\" NO ADVANCING END-IF.",
                "IF NT#(I#) NEGATIVE DISPLAY \"-\" NO ADVANCING END-IF.",
                "IF NT#(I#) NUMERIC DISPLAY \"9\" NO ADVANCING END-IF.",
                "EVALUATE NT#(I#) WHEN 11 DISPLAY \"H\" NO ADVANCING\nWHEN 99 DISPLAY \"E\" NO ADVANCING\n"
                        + "WHEN OTHER DISPLAY \"O\" NO ADVANCING END-EVALUATE.",
                "PERFORM NT#(I#) TIMES DISPLAY \"x\" NO ADVANCING\nEND-PERFORM.",
                "PERFORM VARYING NT#(I#) FROM 1 BY 1 UNTIL NT#(I#) > 3\nDISPLAY NT#(I#) NO ADVANCING\n"
                        + "END-PERFORM.",
                "MOVE NT#(I#) TO Q#.");
        Checks checks = new Checks();
        for (int i = -1; i <= 6; i++) {
            String data = table + "01 I# PIC S9 VALUE " + i + ".\n";
            for (String statement : statements) {
                checks.add(data, fill + statement + "\nDISPLAY N# Q# R# NO ADVANCING.\n", number(i));
            }
            // Each receiver is found after the one in front of it has been stored.
            checks.add(data, fill + "MOVE 4 TO I# NT#(I#).\nDISPLAY N# NO ADVANCING.\n", number(4));
            checks.add(data, fill + "ADD 1 TO I# NT#(I#).\nDISPLAY N# NO ADVANCING.\n", number(i + 1));
            checks.add(data, fill + "DISPLAY NT#(I#) NT#(I# + 1) NT#(I# - 1) NO ADVANCING.\n",
                    number(i), number(i + 1), number(i - 1));
        }
        return checks.named("subscripts in every statement");
    }

    private static Where number(long subscript) {
        return new Where(12, 2, 2).subscript(subscript, 2);
    }

    // Reference modification

    private static final List<Index> STARTS = List.of(
            new Index("9", "1", 1, 1),
            new Index("99", "10", 10, 10),
            new Index("99", "11", 11, 11),
            new Index("99", "15", 15, 15),
            new Index("99", "16", 16, 16),
            new Index("9", "0", 0, 0),
            new Index("S9", "-9", -9, -9),
            new Index("S99", "-10", -10, -10),
            new Index("9", "\":\"", 10, 0),
            new Index("9", "\"/\"", -1, 0),
            new Index("99", "\"0;\"", 11, 0),
            new Index("9(10)", "4294967297", 1, 1),
            new Index("S9(10)", "-4294967286", 10, 10),
            new Index("9(10)", "2147483647", 2147483647, 2147483647));

    /** A length is read as the number behind + or -. */
    private static final List<Index> LENGTHS = List.of(
            new Index("9", "0", 0, 0),
            new Index("9", "1", 1, 1),
            new Index("9", "2", 2, 2),
            new Index("9", "5", 5, 5),
            new Index("99", "10", 10, 10),
            new Index("99", "15", 15, 15),
            new Index("S9", "-1", -1, -1),
            new Index("9", "\":\"", 10, 0),
            new Index("99", "\" 3\"", -157, 3),
            new Index("S99", "\" 3\"", -157, -157),
            new Index("9(10)", "4294967298", 2, 2));

    /** X has 10 bytes and Y the 5 behind them, in a record of 15. W is a sender in a record of its own. */
    private static final String PARTS = """
            01 G#.
                05 X# PIC X(10) VALUE "ABCDEFGHIJ".
                05 Y# PIC X(5) VALUE "vwxyz".
            01 W# PIC X(20) VALUE "PQRSTUVWXYZpqrstuvwx".
            """;

    private static Where x() {
        return new Where(15, 0, 10);
    }

    private static Where y() {
        return new Where(15, 10, 5);
    }

    /** Shows the part, moves a literal into it and shows the record. */
    private static void addPart(Checks checks, String data, String part, Where where) {
        checks.add(data, "DISPLAY \"[\" " + part + " \"]\" NO ADVANCING.\nMOVE \"0123456789abcdef\" TO " + part
                + ".\nDISPLAY G# NO ADVANCING.\n", where, where.receivingALiteral());
    }

    /** SPACE, ZERO and an item take the length of the part, also where it is longer than its item. */
    private static void addOtherSenders(Checks checks, String data, String part, Where where) {
        for (String sender : List.of("SPACE", "ZERO", "W#")) {
            checks.add(data, "MOVE " + sender + " TO " + part + ".\nDISPLAY G# NO ADVANCING.\n", where);
        }
    }

    private static Group startsAndLengths() {
        Checks checks = new Checks();
        for (Index start : STARTS) {
            for (Index length : LENGTHS) {
                String data = PARTS + start.entry("S") + length.entry("L");
                OptionalLong given = OptionalLong.of(length.behindSign());
                addPart(checks, data, "X#(S#:L#)", x().part(start.plain(), given));
                addOtherSenders(checks, data, "X#(S#:L#)", x().part(start.plain(), given));
                addPart(checks, data, "Y#(S#:L#)", y().part(start.plain(), given));
                long after = (int) start.plus(1);
                OptionalLong shorter = OptionalLong.of((int) length.plus(-1));
                addPart(checks, data, "X#(S# + 1:L# - 1)", x().part(after, shorter));
            }
            String data = PARTS + start.entry("S");
            OptionalLong rest = OptionalLong.empty();
            addPart(checks, data, "X#(S#:)", x().part(start.plain(), rest));
            addOtherSenders(checks, data, "X#(S#:)", x().part(start.plain(), rest));
            addPart(checks, data, "Y#(S#:)", y().part(start.plain(), rest));
            addPart(checks, data, "X#(S#:2)", x().part(start.plain(), 2));
        }
        for (Index length : LENGTHS) {
            addPart(checks, PARTS + length.entry("L"), "X#(1:L#)", x().part(1, length.behindSign()));
        }
        return checks.named("starts and lengths of reference modification");
    }

    /**
     * @param text the literal the part is compared with for equality. GnuCOBOL's compiler settles = with a literal
     *     longer than the rest of an item from a literal start, and the front end rejects that, so the text fits.
     */
    private record Target(String part, Where where, String text) {}

    /**
     * Parts of a group, of a signed number with a decimal place, and of elements of a table, as text in every place
     * that takes it. The record has 13 bytes: A 3, N 4 and T 3 times 2.
     */
    private static Group partsOfGroupsNumbersAndElements() {
        String record = """
                01 G#.
                    05 A# PIC X(3) VALUE "ABC".
                    05 N# PIC S9(3)V9 VALUE -12.5.
                    05 T# PIC X(2) OCCURS 3 VALUE "tt".
                01 Q# PIC 9(3) VALUE 0.
                01 W# PIC X(4) VALUE "wwww".
                """;
        Checks checks = new Checks();
        for (int s = -3; s <= 5; s++) {
            for (int l = 0; l <= 4; l++) {
                String data = record + "01 S# PIC S9 VALUE " + s + ".\n01 L# PIC 9 VALUE " + l + ".\n";
                List<Target> targets = List.of(
                        new Target("G#(S#:L#)", new Where(13, 0, 13).part(s, l), "\"C-\""),
                        new Target("N#(S#:L#)", new Where(13, 3, 4).part(s, l), "\"C-\""),
                        new Target("T#(2)(S#:L#)", new Where(13, 9, 2).part(s, l), "\"C-\""),
                        new Target("T#(S#)(2:L#)", new Where(13, 7, 2).subscript(s, 2).part(2, l), "\"t\""));
                for (Target target : targets) {
                    String part = target.part();
                    Where where = target.where();
                    checks.add(data, "DISPLAY \"[\" " + part + " \"]\" NO ADVANCING.\n"
                                    + "IF " + part + " NUMERIC DISPLAY \"9\" NO ADVANCING END-IF.\n"
                                    + "IF " + part + " = " + target.text() + " DISPLAY \"=\" NO ADVANCING END-IF.\n"
                                    + "IF " + part + " > W# DISPLAY \">\" NO ADVANCING END-IF.\n"
                                    + "MOVE " + part + " TO Q# W#.\nMOVE \"%7\" TO " + part + ".\n"
                                    + "DISPLAY Q# W# N# G# NO ADVANCING.\n",
                            where, where, where, where, where, where.receivingALiteral());
                }
            }
        }
        return checks.named("parts of groups, numbers and elements");
    }

    /**
     * A length of 0 stops no run, wherever the part starts, unless a literal goes into an item of one byte: then it
     * takes the byte at the start.
     */
    private static Group partsOfLengthZero() {
        String record = """
                01 X# PIC X(6) VALUE "ABCDEF".
                01 L# PIC 9 VALUE 0.
                01 Q# PIC 9(2) VALUE 77.
                01 N# PIC S9(3) VALUE -5.
                01 W# PIC X(3) VALUE "www".
                """;
        Checks checks = new Checks();
        for (String start : List.of("0", "1", "6", "7", "99", "-9")) {
            String data = record + "01 S# PIC S99 VALUE " + start + ".\n";
            for (String condition : List.of("= SPACE", "= ZERO", "= \"A\"", "< \"A\"", "> \" \"", "POSITIVE",
                    "NEGATIVE", "ZERO", "NUMERIC", "ALPHABETIC", "= X#(2:L#)", "= N#", "= Q#", "= W#")) {
                checks.add(data, "IF X#(S#:L#) " + condition + " DISPLAY \"Y\" NO ADVANCING\n"
                        + "ELSE DISPLAY \"N\" NO ADVANCING END-IF.\n");
            }
            checks.add(data, "DISPLAY \"[\" X#(S#:L#) \"]\" NO ADVANCING.\n"
                    + "MOVE X#(S#:L#) TO Q# N# W#.\nMOVE \"ZZ\" TO X#(S#:L#).\n"
                    + "DISPLAY Q# N# W# X# NO ADVANCING.\n");
        }
        // Into an item of one byte, GnuCOBOL's compiler stores a literal that is not blank without looking at the
        // length: it takes the byte at the start, which must lie in the record.
        String bytes = """
                01 R#.
                    05 B# PIC X.
                    05 N# PIC 9.
                    05 G#.
                        10 GX# PIC X.
                    05 Z# PIC X(3).
                01 L# PIC 9 VALUE 0.
                """;
        String fill = "MOVE \"abcdef\" TO R#.\n";
        String show = "DISPLAY R# NO ADVANCING.\n";
        for (int start = -1; start <= 7; start++) {
            String data = bytes + "01 S# PIC S9 VALUE " + start + ".\n";
            for (String literal : List.of("\"2\"", "\"23\"", "2", "12", "-2", "0")) {
                checks.add(data, fill + "MOVE " + literal + " TO B#(S#:L#).\n" + show,
                        new Where(6, 0, 1).part(start, 1));
            }
            for (String sender : List.of("\" \"", "SPACE", "ZERO", "Z#")) {
                checks.add(data, fill + "MOVE " + sender + " TO B#(S#:L#).\n" + show);
            }
            checks.add(data, fill + "MOVE \"5\" TO N#(S#:L#) GX#(S#:L#) Z#(S#:L#).\n" + show,
                    new Where(6, 1, 1).part(start, 1), new Where(6, 2, 1).part(start, 1));
            Where rest = new Where(6, 0, 1).part(start, OptionalLong.empty());
            checks.add(data, fill + "MOVE \"5\" TO B#(S#:).\n" + show, rest, rest.receivingALiteral());
        }
        return checks.named("parts of length 0");
    }

    // Groups, redefinitions, INITIALIZE and VALUE

    /**
     * Every sender to groups shorter, as long as and longer than it, and groups to every receiver. Numeric literals
     * also go to groups around the length from which they keep their sign.
     */
    private static Group groupMoves() {
        String senders = """
                01 G3#.
                    05 G3A# PIC X VALUE "a".
                    05 G3B# PIC 9(2) VALUE 12.
                01 G5#.
                    05 G5A# PIC X(2) VALUE "bc".
                    05 G5B# PIC S9(3) VALUE -34.
                01 X4# PIC X(4) VALUE "WXYZ".
                01 N3# PIC 9(3) VALUE 42.
                01 S3# PIC S9(3) VALUE -42.
                01 D3# PIC 9V99 VALUE 1.5.
                01 E4# PIC S9(3)V9 VALUE -2.5.
                """;
        List<String> groups = List.of(
                "01 R#.\n    05 RA# PIC X.\n    05 RB# PIC 9.\n",
                "01 R#.\n    05 RA# PIC X(2).\n    05 RB# PIC 9(2).\n",
                "01 R#.\n    05 RA# PIC X(3).\n    05 RB# PIC S9(4).\n");
        List<String> elementary = List.of(
                "01 R# PIC X(4).\n", "01 R# PIC 9(4).\n", "01 R# PIC S9(4).\n", "01 R# PIC 9V99.\n",
                "01 R# PIC S9(2)V9.\n");
        List<String> toGroups = List.of("G3#", "G5#", "X4#", "N3#", "S3#", "D3#", "E4#", "\"AB\"", "\"ABCDEFGH\"",
                "7", "123456", "-45", "+6", "ZERO", "SPACE");
        Checks checks = new Checks();
        for (String receiver : groups) {
            for (String sender : toGroups) {
                checks.add(senders + receiver, "MOVE " + sender + " TO R#.\nDISPLAY \"[\" R# \"]\" NO ADVANCING.\n");
            }
        }
        for (String receiver : elementary) {
            for (String sender : List.of("G3#", "G5#")) {
                checks.add(senders + receiver, "MOVE " + sender + " TO R#.\nDISPLAY \"[\" R# \"]\" NO ADVANCING.\n");
            }
        }
        checks.add(senders + groups.getFirst(), "MOVE G5# TO R# X4# N3#.\nDISPLAY R# X4# N3# NO ADVANCING.\n");
        checks.add(senders + groups.getFirst(), "MOVE G5B# TO G3#.\nMOVE G3# TO G5B#.\n"
                + "DISPLAY G3# G5B# G5# NO ADVANCING.\n");
        // A literal keeps its sign in a group at least 16 bytes longer than its digits.
        for (String literal : List.of("-4", "+4", "4", "-0", "-0012", "+123456789012345678")) {
            int digits = literal.replaceAll("[-+]", "").length();
            for (int length = digits + 15; length <= digits + 17; length++) {
                String filler = "    05 FILLER PIC X(" + (length - 1) + ").\n";
                checks.add("01 L#.\n" + filler + "    05 LB# PIC 9.\n",
                        "MOVE " + literal + " TO L#.\nDISPLAY \"[\" L# \"]\" NO ADVANCING.\n");
                checks.add("01 T#.\n    05 TE# OCCURS 2.\n        10 FILLER PIC X(" + (length - 1) + ").\n"
                                + "        10 TB# PIC 9.\n",
                        "MOVE " + literal + " TO TE#(2).\nDISPLAY \"[\" T# \"]\" NO ADVANCING.\n");
                checks.add("01 C#.\n    88 C-ON# VALUE " + literal + ".\n" + filler + "    05 CB# PIC 9.\n",
                        "SET C-ON# TO TRUE.\nDISPLAY \"[\" C# \"]\" NO ADVANCING.\n");
            }
        }
        return checks.named("group moves of every size");
    }

    /** A record of 5 bytes whose first item has 2: the other 3 are binary zeros. */
    private static Group largerRedefinitions() {
        List<String> originals = List.of(
                "01 A# PIC X(2) VALUE \"AB\".\n", "01 A# PIC 9(2) VALUE 12.\n", "01 A# PIC S9(2) VALUE -12.\n");
        String redefinitions = """
                01 B# REDEFINES A# PIC X(5).
                01 N# REDEFINES A# PIC 9(5).
                01 M# REDEFINES A# PIC S9(5).
                01 V# REDEFINES A# PIC 9(3)V99.
                01 W# PIC 9(6) VALUE 1.
                01 Y# PIC X(6) VALUE "yyyyyy".
                """;
        List<String> statements = List.of(
                "DISPLAY \"[\" B# \"]\" NO ADVANCING.",
                "DISPLAY N# NO ADVANCING.",
                "DISPLAY M# NO ADVANCING.",
                "DISPLAY V# NO ADVANCING.",
                "IF B# = \"AB\" DISPLAY \"=\" NO ADVANCING END-IF.",
                "IF B# < \"AB\" DISPLAY \"<\" NO ADVANCING END-IF.",
                "IF B# > \"AB   \" DISPLAY \">\" NO ADVANCING END-IF.",
                "IF B# NUMERIC DISPLAY \"9\" NO ADVANCING END-IF.",
                "IF B# ALPHABETIC DISPLAY \"A\" NO ADVANCING END-IF.",
                "IF N# = 12 DISPLAY \"=\" NO ADVANCING END-IF.",
                "IF N# > 1200 DISPLAY \">\" NO ADVANCING END-IF.",
                "IF M# NEGATIVE DISPLAY \"-\" NO ADVANCING END-IF.",
                "MOVE B# TO Y#.",
                "MOVE N# TO W#.",
                "MOVE M# TO Y#.",
                "ADD 1 TO N#.",
                "ADD N# TO W#.",
                "COMPUTE W# = V# * 100.",
                "MOVE \"34\" TO A#.\nDISPLAY N# NO ADVANCING.",
                "MOVE 7 TO N#.\nDISPLAY A# NO ADVANCING.");
        Checks checks = new Checks();
        for (String original : originals) {
            for (String statement : statements) {
                checks.add(original + redefinitions, statement + "\nDISPLAY W# Y# NO ADVANCING.\n");
            }
        }
        // Numbers that start in the binary zeros, read in every way.
        String behind = """
                01 G# REDEFINES A#.
                    05 FILLER PIC X(2).
                    05 Z# PIC S9(4).
                    05 U# PIC 9(3)V9.
                    05 L# PIC S9(20).
                01 K# PIC S9(9)V9 VALUE 7.
                """;
        List<String> calculations = List.of(
                "COMPUTE K# = Z#.",
                "COMPUTE K# = U# + 1.",
                "COMPUTE K# = L# / 1000000000000.",
                "ADD Z# TO K#.",
                "ADD U# TO K#.",
                "ADD Z# TO K# ROUNDED.",
                "ADD Z# 1 GIVING K#.",
                "SUBTRACT Z# FROM K#.",
                "MULTIPLY Z# BY K#.",
                "DIVIDE 2 INTO Z# GIVING K#.",
                "ADD 1 TO Z#.",
                "ADD 1 TO U#.",
                "SUBTRACT 1 FROM Z#.",
                "MOVE Z# TO K#.",
                "IF Z# < 0 DISPLAY \"<\" NO ADVANCING END-IF.",
                "IF Z# = -10000 DISPLAY \"=\" NO ADVANCING END-IF.",
                "IF Z# + 0 = -10000 DISPLAY \"e\" NO ADVANCING END-IF.",
                "MOVE -1000 TO K#.\nIF U# = K# DISPLAY \"u\" NO ADVANCING END-IF.",
                "IF L# < 0 DISPLAY \"l\" NO ADVANCING END-IF.",
                "DISPLAY Z# U# NO ADVANCING.");
        for (String original : originals) {
            for (String statement : calculations) {
                checks.add(original + behind, statement + "\nDISPLAY K# \"[\" G# \"]\" NO ADVANCING.\n");
            }
        }
        return checks.named("redefinitions larger than their item");
    }

    /**
     * INITIALIZE of groups, of elements at the edges of their table, of parts and of the items it leaves out
     * elsewhere. The record has 16 bytes, and the table starts at the 9th, so T from -3 to 4 lies inside it.
     */
    private static Group initialize() {
        String record = """
                01 G#.
                    05 A# PIC X(2) VALUE "AB".
                    05 N# PIC S9(2)V9 VALUE -1.5.
                    05 FILLER PIC X(2) VALUE "FF".
                    05 F# PIC 9 VALUE 7.
                    05 R# REDEFINES F# PIC X.
                    05 T# OCCURS 3.
                        10 TA# PIC X VALUE "Q".
                        10 TN# PIC 9 VALUE 5.
                    05 H#.
                        10 HA# PIC X VALUE "H".
                        10 HB# REDEFINES HA# PIC 9.
                    05 FILLER.
                        10 FA# PIC X VALUE "f".
                01 GR# REDEFINES G#.
                    05 GRA# PIC 9(3).
                    05 GRB# PIC X(2).
                77 K# PIC S9(3)V9 VALUE -1.5.
                """;
        String stars = "MOVE \"****************\" TO G#.\n";
        String show = "DISPLAY \"[\" G# \"]\" K# NO ADVANCING.\n";
        Checks checks = new Checks();
        for (String statement : List.of("INITIALIZE G#.", "INITIALIZE GR#.", "INITIALIZE A# N# F#.",
                "INITIALIZE R#.", "INITIALIZE HB#.", "INITIALIZE H#.", "INITIALIZE FA#.", "INITIALIZE K#.",
                "INITIALIZE GRB# GRA#.", "INITIALIZE G#(4:5).", "INITIALIZE N#(2:2) K#(1:1).")) {
            checks.add(record, show + stars + statement + "\n" + show);
            checks.add(record, statement + "\n" + show);
        }
        for (int i = -4; i <= 5; i++) {
            String data = record + "01 I# PIC S9 VALUE " + i + ".\n";
            Where element = new Where(16, 8, 2).subscript(i, 2);
            checks.add(data, stars + "INITIALIZE T#(I#).\n" + show, element);
            checks.add(data, stars + "INITIALIZE TN#(I#) TA#(I# + 1).\n" + show,
                    new Where(16, 9, 1).subscript(i, 2), new Where(16, 8, 1).subscript(i + 1, 2));
            // I is 0 when T is found.
            checks.add(data, stars + "INITIALIZE I# T#(I# + 1).\n" + show, new Where(16, 8, 2).subscript(1, 2));
            checks.add(data, stars + "INITIALIZE G#(I#:3).\n" + show, new Where(16, 0, 16).part(i, 3));
        }
        // GnuCOBOL sets the first occurrence of a table and copies it over the others, with the bytes of its FILLER
        // items. A table with nothing to set keeps its bytes.
        String tables = """
                01 W#.
                    05 WB# OCCURS 4.
                        10 WC# PIC X.
                        10 PIC 9.
                    05 WH# OCCURS 2.
                        10 WI# PIC X.
                        10 WJ# OCCURS 2.
                            15 PIC X.
                        10 PIC X.
                    05 WK# OCCURS 2.
                        10 FILLER.
                            15 WP# PIC X.
                        10 PIC X.
                        10 WQ# PIC 9 OCCURS 2.
                        10 FILLER PIC XX.
                    05 WL# OCCURS 3.
                        10 FILLER PIC X.
                        10 WM# PIC 99.
                        10 WN# REDEFINES WM# PIC XX.
                """;
        String letters = "MOVE \"abcdefghijklmnopqrstuvwxyz1234567890\" TO W#.\n";
        String shown = "DISPLAY \"[\" W# \"]\" NO ADVANCING.\n";
        for (String statement : List.of("INITIALIZE W#.", "INITIALIZE WB#(2).", "INITIALIZE WH#(2) WB#(4).",
                "INITIALIZE WK#(1).", "INITIALIZE WQ#(2 1).", "INITIALIZE WJ#(1 2).", "INITIALIZE WL#(2) WN#(3).",
                "INITIALIZE WC#(3) WI#(1).")) {
            checks.add(tables, letters + statement + "\n" + shown);
        }
        return checks.named("INITIALIZE");
    }

    /** Start values of groups, tables and FILLER, and a VALUE in a redefinition, which is ignored. */
    private static Group values() {
        List<String> records = List.of(
                "01 R# VALUE \"AB\".\n    05 RA# PIC X(3).\n    05 RB# PIC 9(2).\n",
                "01 R# VALUE SPACE.\n    05 RA# PIC X(3).\n    05 RB# PIC 9(2).\n",
                "01 R# VALUE ZERO.\n    05 RA# PIC X(3).\n    05 RB# PIC S9(2).\n",
                "01 R# VALUE \"\".\n    05 RA# PIC X(3).\n    05 RB# PIC 9(2).\n",
                "01 R#.\n    05 RA# PIC X(3).\n    05 RB# PIC S9(2)V9.\n    05 FILLER PIC X(2).\n",
                "01 R#.\n    05 RT# PIC S9 OCCURS 3 VALUE -3.\n",
                "01 R#.\n    05 RT# PIC S9V9 OCCURS 2 VALUE -0.5.\n    05 RX# PIC X OCCURS 2.\n",
                "01 R#.\n    05 RU# OCCURS 2.\n        10 RC# PIC X OCCURS 2 VALUE \"c\".\n"
                        + "        10 RD# PIC 9 VALUE 4.\n",
                "01 R#.\n    05 FILLER PIC X(2) VALUE \"fi\".\n    05 RA# PIC X(2) VALUE \"aa\".\n"
                        + "    05 FILLER PIC 9(2) VALUE 3.\n",
                "01 R#.\n    05 RA# PIC X(2) VALUE \"aa\".\n01 RR# REDEFINES R# PIC X(5) VALUE \"QQQQQ\".\n",
                "01 R#.\n    05 RA# PIC 9(2) VALUE 4.\n    05 RS# REDEFINES RA#.\n"
                        + "        10 RS1# PIC X VALUE \"s\".\n        10 RS2# PIC X.\n",
                "01 R# PIC X(4).\n01 RR# REDEFINES R#.\n    05 RN# PIC 9(6) VALUE 12.\n");
        Checks checks = new Checks();
        for (String record : records) {
            checks.add(record, "DISPLAY \"[\" R# \"]\" NO ADVANCING.\n");
        }
        return checks.named("VALUE in groups and tables");
    }

    /** Parts of text in both directions at every distance, groups into their own items, and numbers that stop. */
    private static Group movesBetweenSharedBytes() {
        String text = "01 X# PIC X(12) VALUE \"ABCDEFGHIJKL\".\n";
        Checks checks = new Checks();
        for (int s = 1; s <= 8; s++) {
            for (int d = 1; d <= 8; d++) {
                String data = text + "01 S# PIC 99 VALUE " + s + ".\n01 D# PIC 99 VALUE " + d + ".\n";
                checks.add(data, "MOVE X#(S#:5) TO X#(D#:5).\nDISPLAY X# NO ADVANCING.\n");
                if (s % 2 == 1 && d % 2 == 1) {
                    checks.add(data, "MOVE X#(S#:3) TO X#(D#:6).\nDISPLAY X# NO ADVANCING.\n");
                    checks.add(data, "MOVE X#(S#:6) TO X#(D#:3).\nDISPLAY X# NO ADVANCING.\n");
                }
            }
        }
        String group = """
                01 G#.
                    05 GA# PIC X(3) VALUE "ABC".
                    05 GH#.
                        10 GB# PIC X(3) VALUE "DEF".
                        10 GC# PIC X(2) VALUE "GH".
                """;
        for (String statement : List.of("MOVE G# TO GH#.", "MOVE GH# TO G#.", "MOVE GA# TO G#(2:5).",
                "MOVE G#(2:6) TO GH#.", "MOVE GH# TO GB#.", "MOVE GC# TO GH#.")) {
            checks.add(group, statement + "\nDISPLAY G# NO ADVANCING.\n");
        }
        String numbers = """
                01 Z#.
                    05 ZX# PIC X(6) VALUE "123456".
                01 ZN# REDEFINES Z# PIC 9(4).
                01 ZS# REDEFINES Z# PIC S9(3).
                """;
        for (int s = 1; s <= 3; s++) {
            String data = numbers + "01 S# PIC 9 VALUE " + s + ".\n";
            checks.stops(data, "MOVE ZX#(S#:4) TO ZN#.\n", SHARED_BYTES);
            checks.stops(data, "MOVE ZN# TO ZX#(S#:2).\n", SHARED_BYTES);
            checks.stops(data, "MOVE ZS# TO ZX#(S#:4).\n", SHARED_BYTES);
            // Far enough apart, a number and text are moved as usual.
            checks.add(data, "MOVE ZN# TO ZX#(S# + 4:2).\nDISPLAY Z# NO ADVANCING.\n",
                    new Where(6, 0, 6).part(s + 4, 2));
            // An item moved to itself keeps its bytes, a number too.
            checks.add(data, "MOVE ZN# TO ZN#.\nMOVE ZS# TO ZS#.\nDISPLAY Z# NO ADVANCING.\n");
        }
        return checks.named("moves between parts that share bytes");
    }

    /**
     * MOVE of an element or a part to several receivers, and to one for comparison. GnuCOBOL copies such a sender before
     * its first receiver and gives each receiver the copy: a receiver that shares bytes with the sender changes nothing
     * for the next one, a sign is repaired in the copy only, and the copy moves into a number of the same picture as
     * into one of another picture. XE lies in the binary zeros behind X.
     */
    private static Group severalReceivers() {
        String data = """
                01 TG#.
                    05 T# PIC XX OCCURS 3.
                01 B# PIC X(6).
                01 SG#.
                    05 S# PIC S99 OCCURS 2.
                01 A# PIC S999.
                01 N# PIC 9(4).
                01 C# PIC X(4).
                01 X# PIC X.
                01 XR# REDEFINES X#.
                    05 XE# PIC 9 OCCURS 5.
                01 FG#.
                    05 F# PIC 9.
                    05 G# PIC 9.
                    05 H# PIC 99.
                01 K# PIC 9 VALUE 2.
                """;
        String fill = "MOVE \"AABBCC\" TO TG#.\nMOVE \"1:2:\" TO SG#.\n";
        String show = "DISPLAY TG# \"|\" B# \"|\" SG# \"|\" A# \"|\" N#\n\"|\" C# \"|\" XR# \"|\" FG# NO ADVANCING.\n";
        Checks checks = new Checks();
        for (String statement : List.of(
                "MOVE T#(2) TO TG#(2:3) B#.",
                "MOVE T#(K#) TO TG#(2:3) B#.",
                "MOVE T#(2) TO TG#(2:3).\nMOVE T#(2) TO B#.",
                "MOVE TG#(K#:2) TO TG#(1:3) B#.",
                "MOVE TG#(2:2) TO TG#(2:3) B#.",
                "MOVE TG#(3:2) TO TG#(1:2) TG#(2:3) B#.",
                "MOVE T#(3) TO T#(2) B# TG#(4:).",
                "MOVE S#(1) TO A# N#.",
                "MOVE S#(1) TO A#.",
                "MOVE S#(1) TO C# N#.",
                "MOVE S#(K#) TO N# C# A#.",
                "MOVE S#(K#) TO A#.\nMOVE S#(K#) TO N#.",
                "MOVE SG#(1:2) TO A# N#.",
                "MOVE XE#(2) TO F# G#.",
                "MOVE XE#(2) TO F# G# H#.",
                "MOVE XE#(3) TO F#.",
                "MOVE XE#(K#) TO XE#(K#) F#.",
                "MOVE XE#(K#) TO XE#(K#).",
                "MOVE XR#(2:1) TO F# G#.",
                "MOVE XR#(2:2) TO H# C#.",
                "MOVE \"1:3A\" TO XR#(2:4).\nMOVE XE#(K#) TO F# G#.",
                "MOVE \"1:3A\" TO XR#(2:4).\nMOVE XE#(4) TO F# G# XE#(4) H#.",
                "MOVE \"1 3A\" TO XR#(2:4).\nMOVE XE#(3) TO F# G# H# C#.")) {
            checks.add(data, fill + statement + "\n" + show);
        }
        return checks.named("several receivers of an element or a part");
    }

    /** Condition names of the elements of a table of 3 digits, between two more: 5 bytes in all. */
    private static Group conditionNames() {
        String record = """
                01 G#.
                    05 H# PIC 9 VALUE 1.
                    05 T# PIC 9 OCCURS 3.
                        88 ONE# VALUE 1.
                        88 BIG# VALUE 5 THRU 9.
                    05 E# PIC 9 VALUE 7.
                """;
        Checks checks = new Checks();
        for (int i = -2; i <= 5; i++) {
            String data = record + "01 I# PIC S9 VALUE " + i + ".\n";
            String fill = "MOVE \"201\" TO G#(2:3).\n";
            checks.add(data, fill + "IF ONE#(I#) DISPLAY \"1\" NO ADVANCING\nELSE DISPLAY \"-\" NO ADVANCING END-IF.\n"
                    + "IF BIG#(I#) DISPLAY \"B\" NO ADVANCING END-IF.\n", digit(i), digit(i));
            checks.add(data, fill + "IF NOT ONE#(I# + 1) DISPLAY \"n\" NO ADVANCING END-IF.\n", digit(i + 1));
            checks.add(data, fill + "SET BIG#(I#) TO TRUE.\nDISPLAY G# NO ADVANCING.\n", digit(i));
            checks.add(data, fill + "SET ONE#(I#) BIG#(I# - 1) TO TRUE.\nDISPLAY G# NO ADVANCING.\n",
                    digit(i), digit(i - 1));
            checks.add(data, fill + "EVALUATE TRUE WHEN ONE#(I#) DISPLAY \"1\" NO ADVANCING\n"
                    + "WHEN OTHER DISPLAY \"O\" NO ADVANCING END-EVALUATE.\n", digit(i));
        }
        return checks.named("condition names in tables");
    }

    private static Where digit(long subscript) {
        return new Where(5, 1, 1).subscript(subscript, 1);
    }

    // Running the checks

    private static void requireSameResults(Oracle oracle, List<Check> checks) throws Exception {
        List<List<Check>> programs = new ArrayList<>();
        for (int from = 0; from < checks.size(); from += CHECKS_PER_PROGRAM) {
            List<Check> part = new ArrayList<>();
            for (int i = from; i < Math.min(checks.size(), from + CHECKS_PER_PROGRAM); i++) {
                part.add(checks.get(i).numbered(i - from));
            }
            programs.add(part);
        }
        // Both sides run the program as the source model writes it, GnuCOBOL's with the bytes of each record shown.
        List<SourceProgram> sources = programs.stream()
                .map(part -> SourceProgram.read(source(part)).orElseThrow(
                        () -> new AssertionError("the source model cannot read\n" + new String(source(part),
                                StandardCharsets.ISO_8859_1))))
                .toList();
        List<BatchResult> references =
                oracle.compileAndRunAll(sources.stream().map(SourceProgram::sourceWithStorageShown).toList());
        List<String> differences = new ArrayList<>();
        for (int i = 0; i < programs.size(); i++) {
            BatchResult reference = references.get(i);
            ProgramResult expected = reference.run().orElseGet(() -> fail(reference.compilerMessages()));
            assertEquals(List.of(), reference.cCompilerWarnings());
            assertEquals(0, expected.exitCode());
            differences.addAll(differences(programs.get(i), expected.stdout(), ours(sources.get(i).source())));
        }
        if (!differences.isEmpty()) {
            fail(differences.size() + " of " + checks.size() + " checks differ. The first ones:\n"
                    + String.join("\n", differences.subList(0, Math.min(10, differences.size()))));
        }
    }

    private static void requireStops(List<Stop> stops) {
        for (Stop stop : stops) {
            Check check = stop.check().numbered(0);
            Program program = Frontend.compile(source(List.of(check)));
            RunStoppedException e = assertThrows(
                    RunStoppedException.class,
                    () -> Interpreter.run(program, new ByteArrayOutputStream(), MOST_STEPS),
                    () -> "no stop for " + check);
            assertTrue(e.getMessage().contains(stop.reason()), () -> e.getMessage() + "\nfor " + check);
        }
    }

    /** The output of cobol-parity, followed by the bytes of every record. */
    private static byte[] ours(byte[] source) throws Exception {
        Program program = Frontend.compile(source);
        ByteArrayOutputStream ours = new ByteArrayOutputStream();
        ours.write(Interpreter.observe(program, ours, RunObserver.NONE, MOST_STEPS).workingStorage());
        return ours.toByteArray();
    }

    private static List<String> differences(List<Check> checks, byte[] expected, byte[] actual) {
        List<String> reference = results(checks, expected);
        List<String> ours = results(checks, actual);
        List<String> differences = new ArrayList<>();
        if (expected.length != actual.length) {
            differences.add("GnuCOBOL wrote " + expected.length + " bytes and cobol-parity " + actual.length);
        }
        for (int i = 0; i < checks.size(); i++) {
            if (!reference.get(i).equals(ours.get(i))) {
                differences.add(checks.get(i).statements().lines().collect(Collectors.joining(" "))
                        + " with " + checks.get(i).data().lines().map(String::strip).collect(Collectors.joining(" "))
                        + ": GnuCOBOL " + reference.get(i) + ", cobol-parity " + ours.get(i));
            }
        }
        return differences;
    }

    /** An output is one line for each check, and then the records of one check after the other. */
    private static List<String> results(List<Check> checks, byte[] output) {
        String text = new String(output, StandardCharsets.ISO_8859_1);
        String[] lines = Arrays.copyOf(text.split("\n", checks.size() + 1), checks.size() + 1);
        String storage = lines[checks.size()] == null ? "" : lines[checks.size()];
        List<String> results = new ArrayList<>();
        int offset = 0;
        for (int i = 0; i < checks.size(); i++) {
            int end = offset + size(checks.get(i));
            results.add(lines[i] + " and ["
                    + storage.substring(Math.min(offset, storage.length()), Math.min(end, storage.length())) + "]");
            offset = end;
        }
        return results;
    }

    /** The bytes of all records of a check, each as large as its largest redefinition. */
    private static int size(Check check) {
        List<DataItem> items = Frontend.compile(program(check.data(), "STOP RUN.\n")).workingStorage();
        List<Integer> sizes = new ArrayList<>();
        for (DataItem item : items) {
            if (item.redefines()) {
                sizes.add(Math.max(sizes.removeLast(), item.type().length()));
            } else {
                sizes.add(item.type().length());
            }
        }
        return sizes.stream().mapToInt(Integer::intValue).sum();
    }

    /** All checks, each ending its line. */
    private static byte[] source(List<Check> checks) {
        StringBuilder data = new StringBuilder();
        StringBuilder statements = new StringBuilder();
        for (Check check : checks) {
            data.append(check.data());
            statements.append(check.statements()).append("DISPLAY \"|\".\n");
        }
        return program(data.toString(), statements.toString());
    }

    private static byte[] program(String data, String statements) {
        String source = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. RECORD-EDGES.\n"
                + "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n"
                + data.indent(7)
                + "       PROCEDURE DIVISION.\n"
                + statements.indent(11)
                + "           STOP RUN.\n";
        source.lines().filter(line -> line.length() > 72).findFirst().ifPresent(line -> {
            throw new IllegalArgumentException("a line of the program is too long: " + line);
        });
        return source.getBytes(StandardCharsets.ISO_8859_1);
    }
}
