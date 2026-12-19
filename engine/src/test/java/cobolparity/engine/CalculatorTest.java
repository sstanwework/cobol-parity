package cobolparity.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Compute;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Expression;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Program;
import cobolparity.ir.Receiver;
import cobolparity.ir.Statement;
import cobolparity.ir.Update;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Arithmetic statements on three items of PIC S9(3): the order of reading and storing. */
class CalculatorTest {
    private static final Expression A = new DataReference("A");
    private static final Expression B = new DataReference("B");
    private static final Expression C = new DataReference("C");

    private static DataItem item(String name, String value) {
        return new DataItem(name, new NumericType(3, 0, true), Optional.of(new AlphanumericLiteral(value)), 1);
    }

    /** The bytes of A, B and C after the statements. They start as 001, 010 and 100. */
    private static String after(Statement... statements) throws IOException {
        return after(List.of("001", "010", "100"), statements);
    }

    private static String after(List<String> values, Statement... statements) throws IOException {
        List<DataItem> items = List.of(item("A", values.get(0)), item("B", values.get(1)), item("C", values.get(2)));
        FinishedRun run = Interpreter.observe(
                new Program("TEST", items, List.of(statements)), new ByteArrayOutputStream(), new RunObserver() {});
        return new String(run.workingStorage(), StandardCharsets.ISO_8859_1);
    }

    private static NumericLiteral number(int digits, int scale) {
        return new NumericLiteral(NumericLiteral.Sign.NONE, Integer.toString(digits), scale);
    }

    private static Expression plus(Expression left, Expression right) {
        return new Operation(Operator.ADD, left, right);
    }

    private static List<Receiver> receivers(Expression... items) {
        return Stream.of(items).map(item -> new Receiver((DataReference) item, false)).toList();
    }

    private static Update update(Operator operator, Expression operand, Expression... items) {
        return new Update(operator, operand, receivers(items), 1);
    }

    @Test
    void aResultIsWorkedOutOnceForAllReceivers() throws IOException {
        assertEquals("011011011", after(new Compute(plus(A, B), receivers(A, B, C), 1)));
    }

    @Test
    void aSingleOperandIsReadAgainForEachReceiver() throws IOException {
        assertEquals("002012102", after(update(Operator.ADD, A, A, B, C)));
        assertEquals("000010100", after(update(Operator.SUBTRACT, A, A, B, C)));
    }

    @Test
    void aSumIsWorkedOutOnce() throws IOException {
        assertEquals("012021111", after(update(Operator.ADD, plus(A, B), A, B, C)));
    }

    @Test
    void eachReceiverHasItsOwnRounded() throws IOException {
        List<Receiver> receivers = List.of(
                new Receiver(new DataReference("A"), true), new Receiver(new DataReference("B"), false));
        assertEquals("002010100", after(new Update(Operator.ADD, number(5, 1), receivers, 1)));
        assertEquals("003002100", after(new Compute(number(25, 1), receivers, 1)));
    }

    @Test
    void theShortcutIsForSmallWholeNumbersWithoutRounding() throws IOException {
        List<String> values = List.of(" 1 ", "000", "000");
        // A space counts as -16 in both. The shortcut gives -1606, and the other way 10 - 16 in 64 bits without a sign.
        assertEquals(" 1 60v000", after(values, update(Operator.ADD, A, B)));
        assertEquals(
                " 1 610000",
                after(values, new Update(Operator.ADD, A, List.of(new Receiver(new DataReference("B"), true)), 1)));
    }

    @Test
    void addingZeroLeavesTheBytes() throws IOException {
        List<String> values = List.of("00p", "000", "100");
        assertEquals("00p000100", after(values, update(Operator.ADD, B, A)));
        assertEquals("00p000100", after(values, update(Operator.SUBTRACT, number(0, 0), A)));
        assertEquals("000000100", after(values, update(Operator.ADD, number(0, 1), A)));
    }

    @Test
    void aLongSumDoesNotNeedADeepStack() throws IOException {
        Expression sum = A;
        for (int i = 0; i < 100_000; i++) {
            sum = plus(sum, new NumericLiteral(NumericLiteral.Sign.NONE, "001", 2));
        }
        assertEquals("001011100", after(new Compute(plus(sum, B), receivers(B), 1)));
    }
}
