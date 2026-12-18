package cobolparity.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Display;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operand;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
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

    @Test
    void outputIsFlushed() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Interpreter.run(new Program("TEST", List.of(display(true, "A"))), new BufferedOutputStream(out));
        assertTrue(out.size() > 0, "the output is still in the buffer");
    }
}
