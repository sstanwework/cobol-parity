package cobolparity.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.Display;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.InitialValue;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operand;
import cobolparity.ir.Program;
import cobolparity.ir.Sender;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.runtime.Field;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Output and exit code. docs/semantics-notes.md records what GnuCOBOL does in each case. */
class InterpreterTest {

    private static Statement display(boolean advancing, String... literals) {
        List<Operand> operands = Stream.of(literals).<Operand>map(AlphanumericLiteral::new).toList();
        return new Display(operands, advancing, 1);
    }

    private static void assertOutput(String expected, Statement... statements) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int exitCode = Interpreter.run(new Program("TEST", List.of(statements)), out);
        assertArrayEquals(expected.getBytes(StandardCharsets.ISO_8859_1), out.toByteArray());
        assertEquals(0, exitCode);
    }

    @Test
    void displayEndsItsLineWithOneLineFeed() throws IOException {
        assertOutput("A\n", display(true, "A"), new StopRun(2));
    }

    @Test
    void operandsAreWrittenWithNothingBetweenThem() throws IOException {
        assertOutput("AB C\n", display(true, "A", "B ", "C"), new StopRun(2));
    }

    @Test
    void noAdvancingLeavesTheLineOpen() throws IOException {
        assertOutput("AB\n", display(false, "A"), display(true, "B"), new StopRun(2));
    }

    @Test
    void aLineLeftOpenAtTheEndStaysOpen() throws IOException {
        assertOutput("A\nB", display(true, "A"), display(false, "B"), new StopRun(2));
    }

    @Test
    void nothingRunsAfterStopRun() throws IOException {
        assertOutput("A\n", display(true, "A"), new StopRun(2), display(true, "B"));
    }

    @Test
    void theEndOfTheProgramEndsTheRun() throws IOException {
        assertOutput("A\n", display(true, "A"));
    }

    @Test
    void stopRunAloneWritesNothing() throws IOException {
        assertOutput("", new StopRun(1));
    }

    @Test
    void everyCharIsWrittenAsOneByte() throws IOException {
        StringBuilder all = new StringBuilder();
        for (char c = 0; c < 256; c++) {
            all.append(c);
        }
        assertOutput(all + "\n", display(true, all.toString()));
    }

    @Test
    void aNumericLiteralIsWrittenWithItsSignAndPoint() throws IOException {
        Operand number = new NumericLiteral(NumericLiteral.Sign.MINUS, "0150", 2);
        assertOutput("A-01.50\n", new Display(List.of(new AlphanumericLiteral("A"), number), true, 1));
    }

    private static void assertItems(String expected, DataItem... items) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Operand> all = Stream.of(items).<Operand>map(item -> new DataReference(item.name())).toList();
        Interpreter.run(new Program("TEST", List.of(items), List.of(new Display(all, true, 1))), out);
        assertEquals(expected + "\n", out.toString(StandardCharsets.ISO_8859_1));
    }

    private static DataItem item(String name, DataType type, InitialValue value) {
        return new DataItem(name, type, Optional.ofNullable(value), 1);
    }

    @Test
    void itemsWithoutValueStartAsSpacesOrZero() throws IOException {
        assertItems(
                "  000+0.0",
                item("A", new AlphanumericType(2), null),
                item("B", new NumericType(3, 0, false), null),
                item("C", new NumericType(2, 1, true), null));
    }

    @Test
    void eachItemStartsWithItsValue() throws IOException {
        assertItems(
                "AB 00   -012ab12 ",
                item("A", new AlphanumericType(3), new AlphanumericLiteral("AB")),
                item("B", new AlphanumericType(2), FigurativeConstant.ZERO),
                item("C", new AlphanumericType(3), FigurativeConstant.SPACE),
                item("D", new NumericType(3, 0, true), new NumericLiteral(NumericLiteral.Sign.MINUS, "12", 0)),
                item("E", new NumericType(2, 0, false), new AlphanumericLiteral("abc")),
                item("F", new AlphanumericType(3), new NumericLiteral(NumericLiteral.Sign.NONE, "12", 0)));
    }

    @Test
    void aRedefinitionSharesTheBytesOfItsRecordAndGetsNoStartValue() throws IOException {
        DataItem original = item("A", new AlphanumericType(2), new AlphanumericLiteral("AB"));
        DataItem larger = new DataItem(
                1, "B", new AlphanumericType(4), OptionalInt.empty(), true,
                Optional.of(new AlphanumericLiteral("XYZW")), List.of(), 0, 2);
        DataItem next = item("C", new NumericType(1, 0, false), null);
        List<Operand> shown = List.of(new DataReference("B"), new DataReference("C"));
        Program program = new Program("TEST", List.of(original, larger, next), List.of(new Display(shown, true, 3)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FinishedRun run = Interpreter.observe(program, out, RunObserver.NONE);
        assertEquals("AB\0\0" + "0\n", out.toString(StandardCharsets.ISO_8859_1));
        assertEquals("AB\0\0" + "0", new String(run.workingStorage(), StandardCharsets.ISO_8859_1));
    }

    private static Move move(Sender sender, String... receivers) {
        return new Move(sender, Stream.of(receivers).map(DataReference::new).toList(), 1);
    }

    /** Runs the moves on A, PIC X(4), and N, PIC S9(3), then displays both. */
    private static void assertMoved(String expected, Move... moves) throws IOException {
        List<DataItem> items = List.of(
                item("A", new AlphanumericType(4), new AlphanumericLiteral("12A")),
                item("N", new NumericType(3, 0, true), null));
        List<Statement> statements = new ArrayList<>(List.of(moves));
        statements.add(new Display(List.of(new DataReference("A"), new DataReference("N")), true, 1));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Interpreter.run(new Program("TEST", items, statements), out);
        assertEquals(expected + "\n", out.toString(StandardCharsets.ISO_8859_1));
    }

    @Test
    void everyKindOfSenderIsMoved() throws IOException {
        assertMoved("12A +012", move(new DataReference("A"), "N"));
        assertMoved("12A +120", move(new AlphanumericLiteral("12A"), "N"));
        assertMoved("5   -005", move(new NumericLiteral(NumericLiteral.Sign.MINUS, "5", 0), "A", "N"));
        assertMoved("0000+000", move(FigurativeConstant.ZERO, "A", "N"));
        assertMoved("    +000", move(FigurativeConstant.SPACE, "A"));
    }

    @Test
    void receiversAreStoredFromLeftToRight() throws IOException {
        // N becomes 012 first, and A, which is also the sender, keeps its bytes.
        assertMoved("12A +012", move(new DataReference("A"), "N", "A"));
        // The second MOVE sees what the first one stored.
        assertMoved("012 +012", move(new DataReference("A"), "N"), move(new DataReference("N"), "A"));
    }

    /** N, PIC S9(2), starts as "1A", and 12 is moved to it after it has been displayed. */
    @Test
    void anObserverSeesEveryStepAndTheStorageAtThatMoment() throws IOException {
        List<String> events = new ArrayList<>();
        RunObserver observer = new RunObserver() {
            private Field n;

            private void note(String event) {
                events.add(event + " " + new String(n.bytes(), StandardCharsets.ISO_8859_1));
            }

            @Override
            public void started(DataItem item, Field field) {
                n = field;
                note("started");
            }

            @Override
            public void beforeStatement(Statement statement) {
                note(statement.getClass().getSimpleName() + " with");
            }

            @Override
            public void beforeMove(Sender sender, DataReference receiver) {
                note("before MOVE");
            }

            @Override
            public void afterMove(Sender sender, DataReference receiver) {
                note("after MOVE");
            }

            @Override
            public void beforeDisplay(Operand operand, Field field) {
                note("before DISPLAY");
            }

            @Override
            public void afterDisplay(Operand operand, Field field, byte[] shown) {
                note("shown as " + new String(shown, StandardCharsets.ISO_8859_1) + " and now");
            }
        };
        Program program = new Program(
                "TEST",
                List.of(item("N", new NumericType(2, 0, true), new AlphanumericLiteral("1A"))),
                List.of(
                        new Display(List.of(new DataReference("N")), true, 1),
                        move(new NumericLiteral(NumericLiteral.Sign.MINUS, "12", 0), "N")));
        FinishedRun run = Interpreter.observe(program, new ByteArrayOutputStream(), observer);
        assertEquals(
                List.of("started 1A", "Display with 1A", "before DISPLAY 1A", "shown as +10 and now 10", "Move with 10",
                        "before MOVE 10", "after MOVE 1r"),
                events);
        assertEquals(0, run.exitCode());
        assertEquals("1r", new String(run.workingStorage(), StandardCharsets.ISO_8859_1));
    }

    @Test
    void aReferenceToAnItemThatDoesNotExistIsAnError() {
        Display display = new Display(List.of(new DataReference("NOWHERE")), true, 1);
        assertThrows(
                IllegalArgumentException.class,
                () -> Interpreter.run(new Program("TEST", List.of(display)), new ByteArrayOutputStream()));
    }

    @Test
    void aRunIsStoppedWhenItTakesMoreStepsThanAllowed() throws IOException {
        Program program = new Program("TEST", List.of(
                new Display(List.of(new AlphanumericLiteral("A")), true, 7),
                new Display(List.of(new AlphanumericLiteral("B")), true, 8),
                new Display(List.of(new AlphanumericLiteral("C")), true, 9)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertEquals(0, Interpreter.run(program, out, 3));
        assertEquals("A\nB\nC\n", out.toString(StandardCharsets.US_ASCII));

        ByteArrayOutputStream stopped = new ByteArrayOutputStream();
        RunStoppedException e = assertThrows(
                RunStoppedException.class, () -> Interpreter.run(program, new BufferedOutputStream(stopped), 2));
        assertEquals("stopped at line 8 after 2 steps, because the program may never end", e.getMessage());
        assertEquals("A\nB\n", stopped.toString(StandardCharsets.US_ASCII));
    }

    @Test
    void outputIsFlushed() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Interpreter.run(new Program("TEST", List.of(display(true, "A"))), new BufferedOutputStream(out));
        assertTrue(out.size() > 0, "the output is still in the buffer");
    }
}
