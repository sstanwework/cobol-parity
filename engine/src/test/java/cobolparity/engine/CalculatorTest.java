package cobolparity.engine;

import static cobolparity.ir.SizeErrorPhrases.NONE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Compute;
import cobolparity.ir.Continue;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DivideWithRemainder;
import cobolparity.ir.Expression;
import cobolparity.ir.Move;
import cobolparity.ir.Negation;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Program;
import cobolparity.ir.Receiver;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Update;
import cobolparity.runtime.Field;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
        return new Update(operator, operand, receivers(items), NONE, 1);
    }

    @Test
    void aResultIsWorkedOutOnceForAllReceivers() throws IOException {
        assertEquals("011011011", after(new Compute(plus(A, B), receivers(A, B, C), NONE, 1)));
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
        assertEquals("002010100", after(new Update(Operator.ADD, number(5, 1), receivers, NONE, 1)));
        assertEquals("003002100", after(new Compute(number(25, 1), receivers, NONE, 1)));
    }

    @Test
    void theShortcutIsForSmallWholeNumbersWithoutRounding() throws IOException {
        List<String> values = List.of(" 1 ", "000", "000");
        // A space counts as -16 in both. The shortcut gives -1606, and the other way 10 - 16 in 64 bits without a sign.
        assertEquals(" 1 60v000", after(values, update(Operator.ADD, A, B)));
        List<Receiver> rounded = List.of(new Receiver(new DataReference("B"), true));
        assertEquals(" 1 610000", after(values, new Update(Operator.ADD, A, rounded, NONE, 1)));
    }

    @Test
    void addingZeroLeavesTheBytes() throws IOException {
        List<String> values = List.of("00p", "000", "100");
        assertEquals("00p000100", after(values, update(Operator.ADD, B, A)));
        assertEquals("00p000100", after(values, update(Operator.SUBTRACT, number(0, 0), A)));
        assertEquals("000000100", after(values, update(Operator.ADD, number(0, 1), A)));
    }

    private static Statement set(int number, String item) {
        return new Move(number(number, 0), List.of(new DataReference(item)), 1);
    }

    /** ADD 990 TO the items, then 777 to C on a size error, or 555 to C if there was none. */
    private static Statement add990(Expression... items) {
        SizeErrorPhrases phrases = new SizeErrorPhrases(List.of(set(777, "C")), List.of(set(555, "C")));
        return new Update(Operator.ADD, number(990, 0), receivers(items), phrases, 1);
    }

    @Test
    void oneSizeErrorPhraseRunsAfterAllReceivers() throws IOException {
        assertEquals("991010555", after(add990(A)));
        assertEquals("001010777", after(add990(B)));
        // B keeps its bytes and A gets its result, in either order.
        assertEquals("991010777", after(add990(A, B)));
        assertEquals("991010777", after(add990(B, A)));
        assertEquals("001010777", after(add990(B, B)));
    }

    @Test
    void onePhraseIsEnoughToKeepTheBytes() throws IOException {
        for (SizeErrorPhrases phrases : List.of(
                new SizeErrorPhrases(List.of(set(1, "A")), List.of()),
                new SizeErrorPhrases(List.of(), List.of(set(2, "A"))))) {
            assertEquals("001010100", after(new Compute(number(1000, 0), receivers(B), phrases, 1)));
        }
        assertEquals("001000100", after(new Compute(number(1000, 0), receivers(B), NONE, 1)));
    }

    /** GnuCOBOL keeps the 5 in ADD 9 TO A ON SIZE ERROR CONTINUE, although the phrase does nothing. */
    @Test
    void aPhraseThatDoesNothingKeepsTheBytesToo() throws IOException {
        SizeErrorPhrases nothing = new SizeErrorPhrases(List.of(new Continue(1)), List.of());
        assertEquals("001010100", after(new Compute(number(1000, 0), receivers(B), nothing, 1)));
        assertEquals("001010005", after(new Compute(number(1000, 0), receivers(B), nothing, 1), set(5, "C")));
    }

    @Test
    void stopRunInAPhraseEndsTheRun() throws IOException {
        SizeErrorPhrases inner =
                new SizeErrorPhrases(List.of(), List.of(set(5, "C"), new StopRun(1), set(6, "C")));
        SizeErrorPhrases outer = new SizeErrorPhrases(
                List.of(new Update(Operator.ADD, number(1, 0), receivers(B), inner, 1), set(7, "C")), List.of());
        assertEquals(
                "001011005",
                after(new Update(Operator.ADD, number(999, 0), receivers(A), outer, 1), set(8, "C")));
    }

    /** Without the phrase, adding 0 is left out and a space counts. */
    @Test
    void aSizeErrorPhraseRulesOutTheShortcut() throws IOException {
        SizeErrorPhrases phrases = new SizeErrorPhrases(List.of(new StopRun(1)), List.of());
        List<String> values = List.of(" 01", "00p", "000");
        assertEquals(" 0100p000", after(values, update(Operator.ADD, C, B)));
        assertEquals(" 01000000", after(values, new Update(Operator.ADD, C, receivers(B), phrases, 1)));
        assertEquals(" 0159y000", after(values, update(Operator.ADD, A, B)));
        assertEquals(" 01001000", after(values, new Update(Operator.ADD, A, receivers(B), phrases, 1)));
    }

    @Test
    void multiplyAndDivideReadTheOperandAgain() throws IOException {
        // The second receiver, B, is the operand itself.
        assertEquals("010100000", after(update(Operator.MULTIPLY, B, A, B, C)));
        assertEquals("000001100", after(update(Operator.DIVIDE, B, A, B, C)));
    }

    private static Statement divide(
            Expression dividend, Expression divisor, boolean rounded, SizeErrorPhrases phrases) {
        Receiver quotient = new Receiver(new DataReference("A"), rounded);
        return new DivideWithRemainder(dividend, divisor, quotient, new DataReference("B"), phrases, 1);
    }

    @Test
    void theRemainderBelongsToTheQuotientThatIsCut() throws IOException {
        assertEquals("005002100", after(divide(number(17, 0), number(3, 0), false, NONE)));
        assertEquals("006002100", after(divide(number(17, 0), number(3, 0), true, NONE)));
        // 6.6 - 2 * 2.5 is 1.6, which is cut as well.
        assertEquals("003001100", after(divide(number(66, 1), number(25, 1), true, NONE)));
    }

    @Test
    void aDivisionByZeroIsASizeErrorAndChangesNothing() throws IOException {
        SizeErrorPhrases phrases = new SizeErrorPhrases(List.of(set(777, "C")), List.of(set(555, "C")));
        assertEquals("001010100", after(divide(C, number(0, 0), false, NONE)));
        assertEquals("001010777", after(divide(C, number(0, 0), false, phrases)));
        assertEquals("001010100", after(update(Operator.DIVIDE, number(0, 0), A, B, C)));
    }

    /** 98765 / 10 does not fit into A, and the remainder of the whole quotient goes to B. */
    @Test
    void theRemainderIsStoredAfterAQuotientThatIsTooLarge() throws IOException {
        SizeErrorPhrases phrases = new SizeErrorPhrases(List.of(set(777, "C")), List.of(set(555, "C")));
        assertEquals("876005100", after(divide(number(98765, 0), number(10, 0), false, NONE)));
        assertEquals("001005777", after(divide(number(98765, 0), number(10, 0), false, phrases)));
    }

    @Test
    void aMinusSignCountsForTheNextOperandAlone() throws IOException {
        Expression negative = new Negation(B);
        Expression product = new Operation(Operator.MULTIPLY, negative, A);
        Expression difference = new Operation(Operator.SUBTRACT, plus(product, A), C);
        assertEquals("00110y100", after(new Compute(difference, receivers(B), NONE, 1)));
    }

    @Test
    void aDivisionByZeroAnywhereLeavesNoResult() throws IOException {
        Expression nothing = new Operation(Operator.DIVIDE, C, number(0, 0));
        for (Expression expression : List.of(
                nothing,
                plus(nothing, A),
                plus(A, nothing),
                new Negation(nothing),
                new Operation(Operator.DIVIDE, number(0, 0), nothing),
                new Operation(Operator.MULTIPLY, number(0, 0), nothing))) {
            assertEquals("001010100", after(new Compute(expression, receivers(A, B), NONE, 1)));
        }
    }

    @Test
    void aLongSumDoesNotNeedADeepStack() throws IOException {
        Expression sum = A;
        for (int i = 0; i < 100_000; i++) {
            sum = plus(sum, new NumericLiteral(NumericLiteral.Sign.NONE, "001", 2));
        }
        assertEquals("001011100", after(new Compute(plus(sum, B), receivers(B), NONE, 1)));
    }

    /** Notes what happens, with the bytes of the fields at that moment. */
    private static List<String> events(Statement statement) throws IOException {
        List<String> events = new ArrayList<>();
        RunObserver observer = new RunObserver() {
            private String bytes(Field field) {
                return new String(field.bytes(), StandardCharsets.ISO_8859_1);
            }

            private String value(Optional<BigDecimal> result) {
                return result.map(BigDecimal::toPlainString).orElse("nothing");
            }

            @Override
            public void beforeRead(Field field) {
                events.add("read " + bytes(field));
            }

            @Override
            public void literalRead(NumericLiteral literal, BigDecimal number) {
                if (number.scale() > literal.scale()) {
                    events.add("literal " + number);
                }
            }

            @Override
            public void beforeShortcut(Operator operator, Receiver receiver, Field field, Field operand) {
                events.add(operator + " " + bytes(operand) + " to " + receiver.item().name() + " " + bytes(field));
            }

            @Override
            public void divided(BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient) {
                events.add(dividend + " / " + divisor + " is "
                        + value(quotient.map(number -> number.setScale(2, RoundingMode.DOWN))));
            }

            @Override
            public void beforeStore(Receiver receiver, Field field, Optional<BigDecimal> result) {
                String rounded = result.map(number -> number.setScale(2, RoundingMode.DOWN)).toString();
                events.add(receiver.item().name() + " " + bytes(field) + " gets " + rounded);
            }

            @Override
            public void afterStore(Receiver receiver, Field field, boolean sizeError) {
                events.add(receiver.item().name() + " " + bytes(field) + (sizeError ? " size error" : ""));
            }

            @Override
            public void calculated(ArithmeticStatement done, boolean sizeError) {
                events.add("done" + (sizeError ? " with a size error" : ""));
            }
        };
        List<DataItem> items = List.of(item("A", "001"), item("B", "010"), item("C", "100"));
        Interpreter.observe(new Program("TEST", items, List.of(statement)), new ByteArrayOutputStream(), observer);
        return events;
    }

    @Test
    void anObserverSeesEachStepOfACalculation() throws IOException {
        assertEquals(
                List.of("ADD 001 to B 010", "ADD 001 to C 100", "done"), events(update(Operator.ADD, A, B, C)));
        assertEquals(
                List.of("read 010", "read 100", "read 3", "100 / 3 is 33.33", "B 010 gets Optional[43.33]", "B 043",
                        "done"),
                events(new Compute(
                        plus(B, new Operation(Operator.DIVIDE, C, number(3, 0))), receivers(B), NONE, 1)));
        assertEquals(
                List.of("read 100", "read 0", "100 / 0 is nothing", "A 001 gets Optional.empty", "A 001 size error",
                        "B 010 gets Optional.empty", "B 010 size error", "done with a size error"),
                events(new DivideWithRemainder(
                        C, number(0, 0), receivers(A).getFirst(), (DataReference) B, NONE, 1)));
    }

    private static Optional<BigDecimal> lastQuotient(Statement... statements) throws IOException {
        List<Optional<BigDecimal>> quotients = new ArrayList<>();
        RunObserver observer = new RunObserver() {
            @Override
            public void divided(BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient) {
                quotients.add(quotient);
            }
        };
        List<DataItem> items = List.of(item("A", "001"), item("B", "010"), item("C", "100"));
        Interpreter.observe(new Program("TEST", items, List.of(statements)), new ByteArrayOutputStream(), observer);
        return quotients.getLast();
    }

    private static Compute compute(Expression expression) {
        return new Compute(expression, receivers(A), NONE, 1);
    }

    /** 1.00 / 3 keeps 40 places. It is 38 once the 3 was added to a number with two or more. */
    @Test
    void aLiteralKeepsTheDecimalPlacesItWasAddedWith() throws IOException {
        Expression three = number(3, 0);
        Expression fine = new NumericLiteral(NumericLiteral.Sign.NONE, "100", 2);
        Statement division = compute(new Operation(Operator.DIVIDE, fine, three));
        assertEquals(40, lastQuotient(division).orElseThrow().scale());
        assertEquals(38, lastQuotient(compute(plus(fine, three)), division).orElseThrow().scale());
        assertEquals(38, lastQuotient(
                compute(new Operation(Operator.SUBTRACT, fine, three)), division).orElseThrow().scale());
        // Not on the left, not in a product, not behind nothing, and not if it is another literal.
        assertEquals(40, lastQuotient(compute(plus(three, fine)), division).orElseThrow().scale());
        assertEquals(40, lastQuotient(
                compute(new Operation(Operator.MULTIPLY, fine, three)), division).orElseThrow().scale());
        assertEquals(40, lastQuotient(
                compute(plus(new Operation(Operator.DIVIDE, fine, number(0, 0)), three)), division)
                .orElseThrow().scale());
        Expression other = new NumericLiteral(NumericLiteral.Sign.PLUS, "3", 0);
        assertEquals(40, lastQuotient(compute(plus(fine, other)), division).orElseThrow().scale());
        // A later addition of a number with fewer places takes nothing away.
        assertEquals(38, lastQuotient(
                compute(plus(fine, three)), compute(plus(A, three)), division).orElseThrow().scale());
    }
}
