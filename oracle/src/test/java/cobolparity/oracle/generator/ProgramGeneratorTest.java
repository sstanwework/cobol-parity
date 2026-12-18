package cobolparity.oracle.generator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import cobolparity.engine.Interpreter;
import cobolparity.frontend.Frontend;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Program;
import cobolparity.ir.Sender;
import cobolparity.ir.Statement;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;

class ProgramGeneratorTest {
    private static final int SIZE = ProgramGenerator.DEFAULT_SIZE;

    /** Calls {@code check} for the programs of the seeds 1 to {@code count}. A failure names its seed. */
    private static void forSeeds(int count, BiConsumer<Long, SourceProgram> check) {
        for (long seed = 1; seed <= count; seed++) {
            try {
                check.accept(seed, ProgramGenerator.generate(seed, SIZE));
            } catch (RuntimeException | AssertionError e) {
                fail("seed " + seed + ", generator version " + ProgramGenerator.VERSION + ": " + e.getMessage(), e);
            }
        }
    }

    private static String hash(long seed, int size) {
        try {
            byte[] source = ProgramGenerator.generate(seed, size).source();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source)).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A seed gives the same bytes on every machine. If this fails, the generator produces other programs than
     * before. If that is intended, raise {@link ProgramGenerator#VERSION} and update the hashes in the same
     * commit.
     */
    @Test
    void theSourceOfAFewSeedsIsPinned() {
        assertEquals(1, ProgramGenerator.VERSION);
        assertEquals("e5e7555e377a2136", hash(1, SIZE));
        assertEquals("c9b5b166c84c1c91", hash(2, SIZE));
        assertEquals("bf1b2a902334ed89", hash(3, SIZE));
        assertEquals("266455039c0e815e", hash(20_000, SIZE));
        assertEquals("88acc2654e0999bb", hash(Long.MAX_VALUE, SIZE));
        assertEquals("d9949451a4d966e5", hash(-1, SIZE));
        assertEquals("2119abb6d0ee330e", hash(7, 5));
        assertEquals("f517fcd05b0d32d6", hash(7, 300));
    }

    @Test
    void theSameSeedGivesTheSameProgram() {
        forSeeds(300, (seed, program) -> {
            assertEquals(program, ProgramGenerator.generate(seed, SIZE));
            assertArrayEquals(program.source(), ProgramGenerator.generate(seed, SIZE).source());
        });
    }

    @Test
    void theFrontEndAcceptsEveryProgramAndItRuns() {
        forSeeds(5000, (seed, program) -> {
            try {
                assertEquals(0, Interpreter.run(Frontend.compile(program.source()), OutputStream.nullOutputStream()));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @Test
    void theSourceIsPrintableAsciiWithLineFeeds() {
        forSeeds(500, (seed, program) -> {
            for (byte[] source : List.of(program.source(), program.sourceWithStorageShown())) {
                assertEquals('\n', source[source.length - 1]);
                for (byte b : source) {
                    assertTrue(b == '\n' || b >= ' ' && b <= '~', "byte " + b);
                }
            }
        });
    }

    /** What a program does, without line numbers and without the spelling of its name. */
    private static String meaning(SourceProgram program) {
        Program compiled = Frontend.compile(program.source());
        return (compiled.workingStorage() + " " + compiled.statements()).replaceAll("line=\\d+", "")
                + compiled.programId().toUpperCase(Locale.ROOT);
    }

    @Test
    void theLayoutDoesNotChangeTheMeaning() {
        forSeeds(1000, (seed, program) -> assertEquals(meaning(program.withPlainLayout()), meaning(program)));
    }

    @Test
    void aBiggerSizeGivesMoreStatements() {
        for (long seed = 1; seed <= 200; seed++) {
            SourceProgram small = ProgramGenerator.generate(seed, 3);
            // The displays of all items and STOP RUN come on top.
            assertTrue(small.statements().size() <= 3 + small.items().size() + 1, "seed " + seed);
            assertTrue(small.items().size() <= 3, "seed " + seed);
        }
    }

    // Variety

    private static String kind(DataType type) {
        return switch (type) {
            case AlphanumericType text -> "X";
            case NumericType number -> (number.signed() ? "S9" : "9") + (number.scale() > 0 ? "V9" : "");
        };
    }

    private static String sizeRelation(int from, int to) {
        return from < to ? " shorter" : from > to ? " longer" : " equal";
    }

    /** Sender, receiver, and how their sizes compare. */
    private static String pairing(Sender sender, DataType to, Map<String, DataType> types) {
        return switch (sender) {
            case DataReference item -> {
                DataType from = types.get(item.name());
                yield kind(from) + sizeRelation(from.length(), to.length());
            }
            case AlphanumericLiteral text -> "text" + sizeRelation(text.value().length(), to.length());
            case NumericLiteral number -> (number.scale() > 0 ? "decimal" : "integer")
                    + (number.sign() == NumericLiteral.Sign.NONE ? "" : number.sign() == NumericLiteral.Sign.PLUS ? "+" : "-")
                    + sizeRelation(number.digits().length(), to.length());
            case FigurativeConstant constant -> constant.toString();
        } + " to " + kind(to);
    }

    @Test
    void everyPairingThatGnuCobolCompilesTurnsUpInEverySizeRelation() {
        Set<String> expected = new TreeSet<>(Set.of("SPACE to X"));
        List<String> numeric = List.of("9", "9V9", "S9", "S9V9");
        for (String relation : List.of(" shorter", " equal", " longer")) {
            for (String sender : List.of("X", "9", "S9", "text", "integer", "integer+", "integer-")) {
                expected.add(sender + relation + " to X");
            }
            for (String to : numeric) {
                for (String sender : List.of("X", "9", "9V9", "S9", "S9V9", "text", "integer", "integer+", "integer-",
                        "decimal", "decimal+", "decimal-")) {
                    expected.add(sender + relation + " to " + to);
                }
            }
        }
        List.of("X", "9", "9V9", "S9", "S9V9").forEach(to -> expected.add("ZERO to " + to));
        Set<String> found = new TreeSet<>();
        forSeeds(2000, (seed, program) -> {
            Program compiled = Frontend.compile(program.source());
            Map<String, DataType> types = new HashMap<>();
            for (DataItem item : compiled.workingStorage()) {
                types.put(item.name(), item.type());
            }
            for (Statement statement : compiled.statements()) {
                if (statement instanceof Move move) {
                    move.receivers().forEach(
                            receiver -> found.add(pairing(move.sender(), types.get(receiver.name()), types)));
                }
            }
        });
        Set<String> missing = new TreeSet<>(expected);
        missing.removeAll(found);
        assertEquals(Set.of(), missing);
        Set<String> unexpected = new TreeSet<>(found);
        unexpected.removeAll(expected);
        assertEquals(Set.of(), unexpected);
    }

    @Test
    void everyWayToWriteAnItemTurnsUp() {
        Set<String> found = new TreeSet<>();
        forSeeds(1000, (seed, program) -> {
            for (SourceItem item : program.items()) {
                SourceItem.Wording wording = item.wording();
                found.add("level " + item.level());
                found.add("order " + wording.order());
                found.add(wording.picture());
                found.add(wording.value());
                found.add("usage " + wording.usage());
                found.add(item.picture().form() + (item.picture().text() ? " X" : " 9"));
                if (item.picture().idlePoint()) {
                    found.add("V at the end");
                }
                if (item.picture().whole() == 0) {
                    found.add("V in front");
                }
            }
            found.add("empty " + program.emptyData());
        });
        assertEquals(3 + 6 + 4 + 2 + 4 + 2 * Picture.FORMS.size() + 2 + 3, found.size(), found::toString);
    }

    // The printer

    private static String statement(Term operand, Look look) {
        SourceProgram program = new SourceProgram(
                "TEST",
                SourceProgram.EmptyData.NOTHING,
                List.of(),
                List.of(new SourceStatement.Display(List.of(operand), "", true, List.of(Look.PLAIN, look))),
                List.of(),
                List.of(),
                List.of());
        String source = new String(program.source(), StandardCharsets.US_ASCII);
        return source.substring(source.indexOf("           DISPLAY"));
    }

    private static Look literalLook(int column, int continuationColumn, boolean dropsSpaces) {
        return new Look(column, 0, Look.Letters.UPPER, true, continuationColumn, dropsSpaces, List.of(), "", "");
    }

    /** The statement when its literal starts in {@code column}. */
    private static String display(int column, String firstLine, String continuation) {
        return "           DISPLAY\n" + " ".repeat(column - 1) + firstLine + "\n      -    " + continuation + ".\n";
    }

    @Test
    void aLiteralBreaksAtColumn72() {
        assertEquals(
                display(69, "\"ABC", "\"DEF\""),
                statement(new Term.Text("ABCDEF", '"'), literalLook(69, 12, false)));
    }

    @Test
    void aDoubledDelimiterIsNotTornApart() {
        // Its halves would stand in column 72 and on the next line, so the literal starts one column later.
        assertEquals(
                display(70, "\"AB", "\"\"\"C\""),
                statement(new Term.Text("AB\"C", '"'), literalLook(69, 12, false)));
    }

    @Test
    void spacesAtTheBreakCanBeLeftOut() {
        Term.Text text = new Term.Text("A     B", '"');
        assertEquals(display(68, "\"A   ", "\"  B\""), statement(text, literalLook(68, 12, false)));
        assertEquals(display(68, "\"A", "\"  B\""), statement(text, literalLook(68, 12, true)));
    }

    @Test
    void aWordThatDoesNotFitGoesToTheNextLine() {
        Look farRight = new Look(0, 50, Look.Letters.UPPER, false, 12, false, List.of(), "", "");
        assertEquals(
                "           DISPLAY\n           \"ABCDEF\".\n", statement(new Term.Text("ABCDEF", '"'), farRight));
    }
}
