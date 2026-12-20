package cobolparity.engine;

import static cobolparity.ir.RelationalOperator.EQUAL;
import static cobolparity.ir.RelationalOperator.GREATER;
import static cobolparity.ir.RelationalOperator.GREATER_OR_EQUAL;
import static cobolparity.ir.RelationalOperator.LESS;
import static cobolparity.ir.RelationalOperator.LESS_OR_EQUAL;
import static cobolparity.ir.RelationalOperator.NOT_EQUAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.ir.AllOf;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.AnyOf;
import cobolparity.ir.Branch;
import cobolparity.ir.CharacterClass;
import cobolparity.ir.Choice;
import cobolparity.ir.ClassCondition;
import cobolparity.ir.Comparand;
import cobolparity.ir.Compute;
import cobolparity.ir.Condition;
import cobolparity.ir.Constant;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.Display;
import cobolparity.ir.Expression;
import cobolparity.ir.Negation;
import cobolparity.ir.Not;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Program;
import cobolparity.ir.Receiver;
import cobolparity.ir.Relation;
import cobolparity.ir.RelationalOperator;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Which statements of a {@link Choice} run, and what asking leaves in storage. */
class ConditionsTest {
    private static final DataReference A = new DataReference("A");
    private static final DataReference B = new DataReference("B");
    private static final DataReference ZERO = new DataReference("Z");
    private static final DataReference X = new DataReference("X");

    private static final Condition TRUE = new Constant(true);
    private static final Condition FALSE = new Constant(false);

    private static DataItem item(String name, DataType type, String value) {
        return new DataItem(name, type, Optional.of(new AlphanumericLiteral(value)), 1);
    }

    private record Run(String output, String storage) {}

    /** Runs statements with A, B and Z, all of PIC S9(3), and X of PIC X(3). Z holds 000 and X holds 5 and spaces. */
    private static Run run(String a, String b, Statement... statements) throws IOException {
        NumericType number = new NumericType(3, 0, true);
        List<DataItem> items = List.of(
                item("A", number, a), item("B", number, b), item("Z", number, "000"),
                item("X", new AlphanumericType(3), "5"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FinishedRun run =
                Interpreter.observe(new Program("TEST", items, List.of(statements)), out, RunObserver.NONE);
        String storage = new String(run.workingStorage(), StandardCharsets.ISO_8859_1);
        return new Run(out.toString(StandardCharsets.ISO_8859_1), storage.substring(0, 6));
    }

    private static Statement show(String text) {
        return new Display(List.of(new AlphanumericLiteral(text)), false, 1);
    }

    private static Branch branch(Condition condition, String text) {
        return new Branch(condition, List.of(show(text)));
    }

    private static Choice choice(String otherwise, Branch... branches) {
        return new Choice(List.of(branches), List.of(show(otherwise)), 1);
    }

    private static Run ask(String a, String b, Condition condition) throws IOException {
        return run(a, b, choice("no", branch(condition, "yes")));
    }

    private static boolean holds(String a, String b, Condition condition) throws IOException {
        return ask(a, b, condition).output().equals("yes");
    }

    private static Condition relation(Comparand left, RelationalOperator operator, Comparand right) {
        return new Relation(left, operator, right);
    }

    private static NumericLiteral number(int digits, int scale) {
        return new NumericLiteral(NumericLiteral.Sign.NONE, Integer.toString(digits), scale);
    }

    private static Expression operation(Expression left, Operator operator, Expression right) {
        return new Operation(operator, left, right);
    }

    // Branches

    @Test
    void theFirstBranchThatAppliesRuns() throws IOException {
        Choice choice = choice("rest", branch(relation(A, EQUAL, number(1, 0)), "one"),
                branch(relation(A, LESS, number(5, 0)), "small"), branch(relation(A, LESS, number(9, 0)), "medium"));
        assertEquals("one", run("001", "000", choice).output());
        assertEquals("small", run("002", "000", choice).output());
        assertEquals("medium", run("005", "000", choice).output());
        assertEquals("rest", run("009", "000", choice).output());
    }

    @Test
    void theRunGoesOnBehindTheChoice() throws IOException {
        Choice withoutRest = new Choice(List.of(branch(FALSE, "never")), List.of(), 1);
        assertEquals("next", run("000", "000", withoutRest, show("next")).output());
        Choice empty = new Choice(List.of(new Branch(TRUE, List.of())), List.of(show("never")), 1);
        assertEquals("next", run("000", "000", empty, show("next")).output());
    }

    @Test
    void stopRunInABranchEndsTheRun() throws IOException {
        Choice stops = new Choice(List.of(new Branch(TRUE, List.of(show("last"), new StopRun(1)))), List.of(), 1);
        assertEquals("last", run("000", "000", stops, show("never")).output());
    }

    // Conditions

    @Test
    void everyOperator() throws IOException {
        for (RelationalOperator operator : RelationalOperator.values()) {
            List<RelationalOperator> less = List.of(LESS, LESS_OR_EQUAL, NOT_EQUAL);
            List<RelationalOperator> same = List.of(EQUAL, LESS_OR_EQUAL, GREATER_OR_EQUAL);
            List<RelationalOperator> greater = List.of(GREATER, GREATER_OR_EQUAL, NOT_EQUAL);
            assertEquals(less.contains(operator), holds("001", "002", relation(A, operator, B)), "1 " + operator);
            assertEquals(same.contains(operator), holds("002", "002", relation(A, operator, B)), "2 " + operator);
            assertEquals(greater.contains(operator), holds("003", "002", relation(A, operator, B)), "3 " + operator);
        }
    }

    @Test
    void andOrAndNot() throws IOException {
        for (Condition first : List.of(TRUE, FALSE)) {
            assertEquals(first == FALSE, holds("000", "000", new Not(first)));
            for (Condition second : List.of(TRUE, FALSE)) {
                boolean both = first == TRUE && second == TRUE;
                boolean one = first == TRUE || second == TRUE;
                assertEquals(both, holds("000", "000", new AllOf(List.of(first, second))));
                assertEquals(one, holds("000", "000", new AnyOf(List.of(first, second))));
            }
        }
    }

    @Test
    void classConditionsLookAtTheCharacters() throws IOException {
        assertTrue(holds("12q", "000", new ClassCondition(A, CharacterClass.NUMERIC)));
        assertFalse(holds("000", "000", new ClassCondition(X, CharacterClass.NUMERIC)));
    }

    @Test
    void aNumberBesideATextIsItsDigits() throws IOException {
        assertFalse(holds("005", "000", relation(A, EQUAL, X)));
        assertTrue(holds("005", "000", relation(A, EQUAL, new AlphanumericLiteral("005"))));
        assertTrue(holds("005", "000", relation(new AlphanumericLiteral("5"), EQUAL, X)));
    }

    /** Reading the item behind a literal or behind another item repairs its sign. */
    @Test
    void whatIsNotNeededIsNotRead() throws IOException {
        Condition repairsA = relation(number(120, 0), EQUAL, A);
        assertEquals(new Run("yes", "120000"), ask("12A", "000", repairsA));
        assertEquals(new Run("yes", "12A000"), ask("12A", "000", new AnyOf(List.of(TRUE, repairsA))));
        assertEquals(new Run("no", "12A000"), ask("12A", "000", new AllOf(List.of(FALSE, repairsA))));
        Choice second = choice("rest", branch(TRUE, "first"), branch(repairsA, "second"));
        assertEquals(new Run("first", "12A000"), run("12A", "000", second));
    }

    // Expressions

    /** As a whole item before a whole literal, {@code 12A} would keep its last byte. */
    @Test
    void besideAnExpressionAnItemIsReadAsInArithmetic() throws IOException {
        Expression hundred = operation(number(40, 0), Operator.MULTIPLY, number(3, 0));
        assertEquals(new Run("yes", "120000"), ask("12A", "000", relation(A, EQUAL, hundred)));
        assertEquals(new Run("yes", "12A000"), ask("12A", "000", relation(A, EQUAL, number(120, 0))));
        assertTrue(holds("005", "00u", relation(A, EQUAL, new Negation(B))));
    }

    /**
     * A literal has the same register in a condition as in COMPUTE. Added to a number with three decimal places, the 3
     * gets three of its own, and a division by it keeps three fewer: 38 instead of 41.
     */
    @Test
    void aLiteralInAConditionKeepsItsDecimalPlacesForLaterStatements() throws IOException {
        NumericLiteral one = new NumericLiteral(NumericLiteral.Sign.NONE, "1000", 3);
        Expression third = operation(one, Operator.DIVIDE, number(3, 0));
        // This moves the 41 decimal places in front of the point. A receiver gets the last three digits.
        for (int i = 0; i < 41; i++) {
            third = operation(third, Operator.MULTIPLY, number(10, 0));
        }
        Statement lastPlaces = new Compute(third, List.of(new Receiver(B, false)), SizeErrorPhrases.NONE, 1);
        Choice adds = choice("no", branch(relation(operation(one, Operator.ADD, number(3, 0)), GREATER, A), "yes"));
        assertEquals("001333", run("001", "000", lastPlaces).storage());
        assertEquals("001000", run("001", "000", adds, lastPlaces).storage());
    }

    private static Expression byZero(Expression dividend) {
        return operation(dividend, Operator.DIVIDE, ZERO);
    }

    @Test
    void aDivisionByZeroIsLargerThanEveryNumber() throws IOException {
        assertTrue(holds("001", "999", relation(byZero(A), GREATER, B)));
        assertTrue(holds("001", "999", relation(B, LESS, byZero(A))));
        assertTrue(holds("00q", "99y", relation(byZero(A), LESS, B)));
        assertTrue(holds("001", "002", relation(byZero(A), LESS, byZero(B))));
        assertTrue(holds("001", "001", relation(byZero(A), EQUAL, byZero(B))));
        assertTrue(holds("000", "000", relation(byZero(A), EQUAL, B)));
        assertFalse(holds("000", "001", relation(byZero(A), EQUAL, B)));
    }

    /** 1.5 and 15 have the same digits. */
    @Test
    void aDivisionByZeroHasTheDigitsOfItsDividend() throws IOException {
        Expression small = operation(number(5, 1), Operator.ADD, A);
        assertTrue(holds("001", "015", relation(byZero(small), EQUAL, byZero(B))));
    }

    @Test
    void whatIsCalculatedFromItHasTheDigitsOfTheLeftSide() throws IOException {
        Expression right = operation(B, Operator.ADD, byZero(A));
        assertTrue(holds("001", "007", relation(right, EQUAL, byZero(B))));
        Expression left = operation(byZero(A), Operator.MULTIPLY, B);
        assertTrue(holds("001", "007", relation(left, EQUAL, byZero(A))));
        assertTrue(holds("001", "000", relation(new Negation(byZero(A)), EQUAL, B)));
    }
}
