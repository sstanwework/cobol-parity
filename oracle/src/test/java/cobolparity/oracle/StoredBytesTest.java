package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.frontend.Frontend;
import cobolparity.ir.DataItem;
import cobolparity.ir.Program;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

/**
 * Items hold the same bytes as in GnuCOBOL, also where DISPLAY would not show a difference.
 *
 * <p>GnuCOBOL gets the program with two additions: a REDEFINES behind each record, and a DISPLAY of
 * all of them at the end. Both are outside the subset, so cobol-parity runs the program without them
 * and its storage is read directly.
 */
@Tag("oracle")
class StoredBytesTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    /**
     * @param items the items without their level number; the first word is the name
     * @param statements statements that can display, but do not stop the run
     */
    private record Case(String name, List<String> items, List<String> statements) {}

    private static final List<Case> CASES = List.of(
            new Case(
                    "items without a value",
                    List.of("A PIC X(3)", "B PIC 9(3)", "C PIC S9(3)V99"),
                    List.of("DISPLAY \"START\".")),
            new Case(
                    "the sign is in the last byte",
                    List.of("A PIC S9 VALUE -0", "B PIC S9 VALUE -1", "C PIC S9 VALUE -9", "D PIC S9V9 VALUE -2.3",
                            "E PIC S9(3) VALUE +4", "F PIC S9(3) VALUE 5"),
                    List.of("DISPLAY \"START\".")),
            new Case(
                    "text as the value of a numeric item",
                    List.of("A PIC 9(5) VALUE \"42\"", "B PIC S9(5) VALUE \"-42\"", "C PIC S9(3) VALUE \"ABCDE\""),
                    List.of("DISPLAY \"START\".")),
            new Case(
                    "DISPLAY repairs a last byte that can be no digit",
                    List.of("A PIC S9(3) VALUE \"12A\"", "B PIC S9(3) VALUE \"12A\"", "C PIC S9(3) VALUE \"12\"",
                            "D PIC 9(3) VALUE \"12A\""),
                    List.of("DISPLAY A C D.")),
            new Case(
                    "MOVE repairs its sender, except between equal pictures",
                    List.of("A PIC S9(3) VALUE \"12A\"", "B PIC S9(3) VALUE \"12A\"", "C PIC S9(3) VALUE \"12A\"",
                            "D PIC S9(3)", "E PIC S9(4)", "F PIC X(3)"),
                    List.of("MOVE A TO D.", "MOVE B TO E.", "MOVE C TO F.")),
            new Case(
                    "a negative zero from a literal keeps its sign only when the decimal places differ",
                    List.of("A PIC S9(3) VALUE 1", "B PIC S9(3) VALUE 1", "C PIC S9(3)V9 VALUE 1",
                            "D PIC S9(3)V9 VALUE 1", "E PIC S9 VALUE 1"),
                    List.of("MOVE -0 TO A.", "MOVE -0.0 TO B.", "MOVE -0 TO C.", "MOVE -0.0 TO D.",
                            "MOVE -10 TO E.")),
            new Case(
                    "a negative zero from an item",
                    List.of("A PIC S9(3) VALUE -100", "B PIC S9(2)", "C PIC S9(2)V9", "D PIC S9(3)", "E PIC 9(2)"),
                    List.of("MOVE A TO B C.", "MOVE C TO D.", "MOVE B TO E.")),
            everySenderToEveryReceiver());

    @TestFactory
    List<DynamicTest> storageMatchesGnuCobol() {
        Oracle oracle = Oracle.open();
        return CASES.stream()
                .map(testCase -> dynamicTest(testCase.name(), () -> requireSameBytes(oracle, testCase)))
                .toList();
    }

    /** Each sender, item or literal, moved to a receiver of its own for every picture it can go to. */
    private static Case everySenderToEveryReceiver() {
        List<String> numeric = List.of(
                "9", "9(3)", "9(6)", "9V9", "9(3)V99", "V99", "S9", "S9(3)", "S9(6)", "S9V9", "S9(3)V99", "SV99");
        List<String> any = new ArrayList<>(numeric);
        any.addAll(List.of("X", "X(3)", "X(6)"));

        List<String> items = new ArrayList<>();
        List<String> senders = new ArrayList<>();
        for (String value : List.of("123", " -7", "4.5", "1A3", "   ", "-00", "9-9", "12}")) {
            for (String picture : List.of("X(3)", "9(3)", "S9(3)")) {
                senders.add("S" + senders.size());
                items.add(senders.getLast() + " PIC " + picture + " VALUE \"" + value + "\"");
            }
            senders.add("\"" + value + "\"");
        }
        for (String value : List.of("-123", "-120", "-100", "0", "007")) {
            senders.add("S" + senders.size());
            items.add(senders.getLast() + " PIC S9(3) VALUE " + value);
            senders.add(value);
        }
        senders.add("ZERO");
        List<String> decimals = List.of("S9V99 VALUE -1.25", "S9(3)V9 VALUE -0.5", "9V99 VALUE 9.99");
        List<String> decimalSenders = new ArrayList<>(List.of("-1.25", "-0.5", "9.99", "-0.0", "-.05"));
        for (String decimal : decimals) {
            decimalSenders.add("D" + decimalSenders.size());
            items.add(decimalSenders.getLast() + " PIC " + decimal);
        }

        List<String> statements = new ArrayList<>();
        moveToOwnReceivers(senders, any, items, statements);
        // GnuCOBOL does not compile a number with decimal places to an alphanumeric item.
        moveToOwnReceivers(decimalSenders, numeric, items, statements);
        return new Case("every sender to every receiver", items, statements);
    }

    private static void moveToOwnReceivers(
            List<String> senders, List<String> pictures, List<String> items, List<String> statements) {
        for (String sender : senders) {
            for (String picture : pictures) {
                String receiver = "R" + items.size();
                items.add(receiver + " PIC " + picture);
                statements.add("MOVE " + sender + " TO " + receiver + ".");
            }
        }
    }

    private static void requireSameBytes(Oracle oracle, Case testCase) throws Exception {
        Program program = Frontend.compile(source(
                testCase.items().stream().map(item -> "01 " + item + ".").toList(), testCase.statements()));
        ByteArrayOutputStream ours = new ByteArrayOutputStream();
        byte[] storage = Interpreter.observe(program, ours, RunObserver.NONE).workingStorage();
        ours.write(storage);

        ProgramResult reference = oracle.compileAndRun(withStorageShown(testCase, program.workingStorage()));
        assertEquals(0, reference.exitCode());
        if (!Arrays.equals(reference.stdout(), ours.toByteArray())) {
            fail(testCase.name() + ": output followed by the bytes of "
                    + layout(program.workingStorage(), ours.size() - storage.length) + "\n"
                    + HexDiff.describe(reference.stdout(), ours.toByteArray()));
        }
    }

    /** The program for GnuCOBOL, which shows the bytes of every item when it is done. */
    private static byte[] withStorageShown(Case testCase, List<DataItem> items) {
        List<String> data = new ArrayList<>();
        List<String> statements = new ArrayList<>(testCase.statements());
        for (int i = 0; i < items.size(); i++) {
            String bytes = items.get(i).name() + "-BYTES";
            data.add("01 " + testCase.items().get(i) + ".");
            data.add("01 " + bytes + " REDEFINES " + items.get(i).name()
                    + " PIC X(" + items.get(i).type().length() + ").");
            statements.add("DISPLAY " + bytes + " NO ADVANCING.");
        }
        return source(data, statements);
    }

    /** Each record with the offset of its first byte in the output that is compared. */
    private static String layout(List<DataItem> items, int start) {
        StringBuilder text = new StringBuilder();
        int offset = start;
        for (StoredRecord record : records(items)) {
            text.append(text.isEmpty() ? "" : ", ").append(record.name()).append(" at ").append(offset);
            offset += record.size();
        }
        return text.toString();
    }

    /** An item at level 01 or 77, with the size of the largest of it and the items that redefine it. */
    private record StoredRecord(String name, int size) {}

    private static List<StoredRecord> records(List<DataItem> items) {
        List<StoredRecord> records = new ArrayList<>();
        for (DataItem item : items) {
            int size = item.type().length() * item.occurs().orElse(1);
            if (item.redefines()) {
                StoredRecord original = records.removeLast();
                records.add(new StoredRecord(original.name(), Math.max(original.size(), size)));
            } else {
                records.add(new StoredRecord(item.name(), size));
            }
        }
        return records;
    }

    /** Every accepted corpus program. Its source gets the two additions, whatever it looks like otherwise. */
    @TestFactory
    List<DynamicTest> storageOfCorpusProgramsMatchesGnuCobol() throws IOException {
        List<Path> files;
        try (Stream<Path> all = Files.walk(CORPUS)) {
            files = all.filter(file -> file.toString().endsWith(".cbl") && file.getParent().endsWith("accepted"))
                    .sorted()
                    .toList();
        }
        List<byte[]> sources = new ArrayList<>();
        for (Path file : files) {
            byte[] source = Files.readAllBytes(file);
            sources.add(withStorageShown(source, Frontend.compile(source).workingStorage()));
        }
        List<BatchResult> references = Oracle.open().compileAndRunAll(sources);
        List<DynamicTest> tests = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            BatchResult reference = references.get(i);
            tests.add(dynamicTest(CORPUS.relativize(file).toString().replace('\\', '/'),
                    () -> requireSameBytes(Files.readAllBytes(file), reference)));
        }
        return tests;
    }

    private static void requireSameBytes(byte[] source, BatchResult reference) throws IOException {
        ProgramResult expected = reference.run().orElseGet(() -> fail(reference.compilerMessages()));
        Program program = Frontend.compile(source);
        ByteArrayOutputStream ours = new ByteArrayOutputStream();
        byte[] storage = Interpreter.observe(program, ours, RunObserver.NONE).workingStorage();
        ours.write(storage);
        if (!Arrays.equals(expected.stdout(), ours.toByteArray())) {
            fail("output followed by the bytes of " + layout(program.workingStorage(), ours.size() - storage.length)
                    + "\n" + HexDiff.describe(expected.stdout(), ours.toByteArray()));
        }
    }

    /**
     * Adds a REDEFINES behind each record, with the same level number as GnuCOBOL wants it, and shows all of them in
     * front of each line that says STOP RUN and at the end. It comes behind the items that redefine the record, because
     * a REDEFINES must follow what it redefines. A program with items must have nothing else on a line that says STOP
     * RUN, and a line with two items at level 01 or 77 must have nothing else either.
     */
    private static byte[] withStorageShown(byte[] source, List<DataItem> items) {
        List<StoredRecord> records = records(items);
        List<String> lines = new ArrayList<>();
        StringBuilder display = new StringBuilder();
        String redefinition = "";
        int next = 0;
        int record = 0;
        boolean statements = false;
        int number = 0;
        for (String line : new String(source, StandardCharsets.ISO_8859_1).lines().toList()) {
            number++;
            int itemsHere = 0;
            while (next + itemsHere < items.size() && items.get(next + itemsHere).line() == number) {
                itemsHere++;
            }
            if (itemsHere > 0) {
                // Items that share a line get a line each.
                String[] descriptions = line.substring(7).strip().split("(?<=\\.) +", itemsHere);
                for (String description : descriptions) {
                    DataItem item = items.get(next);
                    if (!item.redefines()) {
                        lines.add(redefinition);
                        String level = description.split(" ")[0];
                        redefinition = "       " + level + " BYTES-OF-" + record + " REDEFINES\n       " + item.name()
                                + "\n           PIC X(" + records.get(record).size() + ").";
                        display.append("           DISPLAY BYTES-OF-").append(record).append(" NO ADVANCING\n");
                        record++;
                    }
                    lines.add("       " + description);
                    next++;
                }
                continue;
            }
            if (line.toUpperCase(Locale.ROOT).matches(".{7} *PROCEDURE +DIVISION *\\. *")) {
                lines.add(redefinition);
                statements = true;
            }
            if (statements && line.matches(".{7} *STOP RUN\\.?")) {
                lines.add(display.toString());
            }
            lines.add(line);
        }
        if (!display.isEmpty()) {
            // A section of its own, so that no PERFORM and no EXIT SECTION of the program changes its meaning.
            lines.add("       SHOW-STORAGE SECTION.");
            lines.add(display + "           .");
        }
        return (String.join("\n", lines) + "\n").getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] source(List<String> data, List<String> statements) {
        String source = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. STORED-BYTES.\n"
                + "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n"
                + String.join("\n", data).indent(7)
                + "       PROCEDURE DIVISION.\n"
                + String.join("\n", statements).indent(11);
        return source.getBytes(StandardCharsets.ISO_8859_1);
    }
}
