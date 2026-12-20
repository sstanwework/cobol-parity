package cobolparity.oracle.coverage;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Compute;
import cobolparity.ir.DataReference;
import cobolparity.ir.DivideWithRemainder;
import cobolparity.ir.Expression;
import cobolparity.ir.Negation;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Receiver;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.Update;
import cobolparity.runtime.Arithmetic;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/**
 * Carries out an arithmetic statement as the engine does, with a copy of the items. A subclass does one thing in
 * another way, which shows what would come out without a rule.
 *
 * <p>An empty result is that of a division by zero.
 */
class Calculation {
    /**
     * A statement that the engine has carried out.
     *
     * @param before what the items held before
     * @param literals the values of the literals behind operators, in the order in which they were read. They can have
     *     more decimal places than is written, because of statements that ran before
     */
    record Step(ArithmeticStatement statement, State before, List<BigDecimal> literals) {
        Step {
            literals = List.copyOf(literals);
        }
    }

    /** The lowest number that the shortcut for small whole numbers can read. It cannot turn it around. */
    static final BigDecimal LOWEST = BigDecimal.valueOf(Integer.MIN_VALUE);

    final Step step;
    /** What the items hold by now. */
    final State state;
    private final Iterator<BigDecimal> literals;
    private boolean sizeError;

    Calculation(Step step) {
        this.step = step;
        this.state = step.before().copy();
        this.literals = step.literals().iterator();
    }

    final Calculation run() {
        sizeError = switch (step.statement()) {
            case Compute compute -> compute(compute);
            case Update update -> update(update);
            case DivideWithRemainder divide -> divide(divide);
        };
        finish();
        return this;
    }

    /** Whether the statement ended with a size error. */
    final boolean sizeError() {
        return sizeError;
    }

    /** The statements of the phrase that applies now. */
    final List<Statement> phrase() {
        SizeErrorPhrases phrases = step.statement().phrases();
        return sizeError ? phrases.onSizeError() : phrases.notOnSizeError();
    }

    final boolean hasPhrases() {
        return !step.statement().phrases().equals(SizeErrorPhrases.NONE);
    }

    private boolean compute(Compute statement) {
        Optional<BigDecimal> result = result(statement.expression());
        boolean error = false;
        for (Receiver receiver : statement.receivers()) {
            error |= store(result, receiver);
        }
        return error;
    }

    private boolean update(Update statement) {
        Expression operand = statement.operand();
        Optional<BigDecimal> sum = operand instanceof Operation ? value(operand) : Optional.empty();
        boolean error = false;
        for (Receiver receiver : statement.receivers()) {
            if (takesShortcut(statement, receiver)) {
                error |= addWhole(statement.operator(), receiver, whole(field(operand)));
            } else {
                BigDecimal old = read(state.field(receiver.item()));
                BigDecimal number = sum.orElseGet(() -> read(field(operand)));
                error |= store(updated(statement.operator(), old, number), receiver);
            }
        }
        return error;
    }

    private boolean divide(DivideWithRemainder statement) {
        BigDecimal dividend = read(field(statement.dividend()));
        BigDecimal divisor = read(field(statement.divisor()));
        Optional<BigDecimal> quotient = divide(dividend, divisor);
        Optional<BigDecimal> remainder = remainder(statement, dividend, divisor, quotient);
        boolean error = store(quotient, statement.quotient());
        return storeRemainder(remainder, new Receiver(statement.remainder(), false), error) || error;
    }

    final Optional<BigDecimal> value(Expression expression) {
        return switch (expression) {
            case NumericLiteral literal -> Optional.of(first(literal));
            case DataReference item -> Optional.of(read(field(item)));
            case Negation negation -> rightSide(negation.operand()).map(BigDecimal::negate);
            case Operation operation -> {
                Optional<BigDecimal> left = value(operation.left());
                Optional<BigDecimal> right = rightSide(operation.right());
                yield left.isEmpty() || right.isEmpty()
                        ? Optional.empty()
                        : apply(operation.operator(), left.get(), right.get());
            }
        };
    }

    final Optional<BigDecimal> rightSide(Expression expression) {
        return expression instanceof NumericLiteral literal ? Optional.of(behindOperator(literal)) : value(expression);
    }

    private Optional<BigDecimal> apply(Operator operator, BigDecimal a, BigDecimal b) {
        return switch (operator) {
            case ADD -> Optional.of(a.add(b));
            case SUBTRACT -> Optional.of(a.subtract(b));
            case MULTIPLY -> Optional.of(a.multiply(b));
            case DIVIDE -> divide(a, b);
        };
    }

    // What follows is what a subclass can do in another way.

    /** What COMPUTE and GIVING store. */
    Optional<BigDecimal> result(Expression expression) {
        return value(expression);
    }

    /** A single operand. */
    Field field(Expression operand) {
        return switch (operand) {
            case NumericLiteral literal -> Field.of(literal);
            case DataReference item -> state.field(item);
            case Negation negation -> throw new IllegalArgumentException("not a single operand: " + negation);
            case Operation operation -> throw new IllegalArgumentException("not a single operand: " + operation);
        };
    }

    /** Reads a number in the way of most statements. This can repair the sign of an item. */
    BigDecimal read(Field field) {
        return Numbers.read(field);
    }

    /** Reads a number in the way of the shortcut for small whole numbers. */
    BigDecimal whole(Field field) {
        byte[] zeros = "00000000000".getBytes(StandardCharsets.US_ASCII);
        Field sum = new Field(zeros, 0, new NumericType(zeros.length, 0, true));
        Arithmetic.addWhole(sum, field);
        return Numbers.read(sum);
    }

    /** A literal that an expression starts with. */
    BigDecimal first(NumericLiteral literal) {
        return read(Field.of(literal));
    }

    /** The next literal behind an operator. */
    BigDecimal behindOperator(NumericLiteral literal) {
        return literals.next();
    }

    boolean takesShortcut(Update statement, Receiver receiver) {
        return !hasPhrases() && isForShortcut(statement, receiver);
    }

    /** Whether the shortcut can do this, apart from SIZE ERROR phrases. */
    final boolean isForShortcut(Update statement, Receiver receiver) {
        return (statement.operator() == Operator.ADD || statement.operator() == Operator.SUBTRACT)
                && !receiver.rounded()
                && switch (statement.operand()) {
                    case NumericLiteral literal -> Arithmetic.hasShortcut(Numbers.read(Field.of(literal)));
                    case DataReference item -> Arithmetic.hasShortcut((NumericType) state.field(item).type());
                    case Negation negation -> false;
                    case Operation operation -> false;
                };
    }

    /** Adds or subtracts through the shortcut. Returns whether there was a size error. */
    boolean addWhole(Operator operator, Receiver receiver, BigDecimal number) {
        if (number.signum() == 0) {
            return false;
        }
        boolean turned = operator == Operator.SUBTRACT && number.compareTo(LOWEST) != 0;
        BigDecimal old = read(state.field(receiver.item()));
        return store(updated(Operator.ADD, old, turned ? number.negate() : number), receiver);
    }

    /** The new value of a receiver that is an operand as well. */
    Optional<BigDecimal> updated(Operator operator, BigDecimal old, BigDecimal operand) {
        return apply(operator, old, operand);
    }

    Optional<BigDecimal> divide(BigDecimal dividend, BigDecimal divisor) {
        return Arithmetic.divide(dividend, divisor);
    }

    Optional<BigDecimal> remainder(
            DivideWithRemainder statement, BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient) {
        int places = ((NumericType) state.field(statement.quotient().item()).type()).scale();
        return Arithmetic.remainder(dividend, divisor, quotient, places);
    }

    boolean storeRemainder(Optional<BigDecimal> remainder, Receiver receiver, boolean quotientError) {
        return store(remainder, receiver);
    }

    /** Returns whether there was a size error. */
    boolean store(Optional<BigDecimal> result, Receiver receiver) {
        return Arithmetic.store(result, state.field(receiver.item()), rounds(receiver), protects());
    }

    boolean rounds(Receiver receiver) {
        return receiver.rounded();
    }

    /** Whether a receiver keeps its bytes when the result has too many digits. */
    boolean protects() {
        return hasPhrases();
    }

    /** Called after everything is stored. */
    void finish() {}
}
