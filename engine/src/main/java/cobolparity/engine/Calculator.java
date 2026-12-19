package cobolparity.engine;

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
import cobolparity.ir.Update;
import cobolparity.runtime.Arithmetic;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/** Carries out the arithmetic statements of one run. An empty result is that of a division by zero. */
final class Calculator {
    private final WorkingStorage storage;
    private final LiteralRegisters literals = new LiteralRegisters();
    private final RunObserver observer;

    Calculator(WorkingStorage storage, RunObserver observer) {
        this.storage = storage;
        this.observer = observer;
    }

    /**
     * Calculates and stores, from the left receiver to the right one.
     *
     * @return whether there was a size error in any receiver
     */
    boolean execute(ArithmeticStatement statement) {
        // With a phrase, a receiver keeps its bytes when the result is too large for it.
        boolean protect = !statement.phrases().equals(SizeErrorPhrases.NONE);
        boolean sizeError = switch (statement) {
            case Compute compute -> compute(compute, protect);
            case Update update -> update(update, protect);
            case DivideWithRemainder divide -> divide(divide, protect);
        };
        observer.calculated(statement, sizeError);
        return sizeError;
    }

    private boolean compute(Compute statement, boolean protect) {
        Optional<BigDecimal> result = evaluate(statement.expression());
        boolean sizeError = false;
        for (Receiver receiver : statement.receivers()) {
            sizeError |= store(result, receiver, protect);
        }
        return sizeError;
    }

    private boolean update(Update statement, boolean protect) {
        Expression operand = statement.operand();
        // A sum is worked out once. A single operand is read again for each receiver, and one of them can be the
        // operand itself.
        Optional<Optional<BigDecimal>> sum =
                operand instanceof Operation ? Optional.of(evaluate(operand)) : Optional.empty();
        boolean shortcut = !protect && takesShortcut(statement);
        boolean sizeError = false;
        for (Receiver receiver : statement.receivers()) {
            Field field = storage.field(receiver.item());
            if (shortcut && !receiver.rounded()) {
                observer.beforeShortcut(statement.operator(), receiver, field, field(operand));
                if (statement.operator() == Operator.ADD) {
                    Arithmetic.addWhole(field, field(operand));
                } else {
                    Arithmetic.subtractWhole(field, field(operand));
                }
            } else {
                Optional<BigDecimal> old = Optional.of(read(field));
                Optional<BigDecimal> result =
                        apply(statement.operator(), old, sum.orElseGet(() -> evaluate(operand)));
                sizeError |= store(result, receiver, protect);
            }
        }
        return sizeError;
    }

    /** Stores the quotient first. The remainder follows even if the quotient was too large for its receiver. */
    private boolean divide(DivideWithRemainder statement, boolean protect) {
        BigDecimal dividend = read(field(statement.dividend()));
        BigDecimal divisor = read(field(statement.divisor()));
        Optional<BigDecimal> quotient = divide(dividend, divisor);
        NumericType type = (NumericType) storage.field(statement.quotient().item()).type();
        Optional<BigDecimal> remainder = Arithmetic.remainder(dividend, divisor, quotient, type.scale());
        boolean quotientError = store(quotient, statement.quotient(), protect);
        boolean remainderError = store(remainder, new Receiver(statement.remainder(), false), protect);
        return quotientError || remainderError;
    }

    private boolean store(Optional<BigDecimal> result, Receiver receiver, boolean protect) {
        Field field = storage.field(receiver.item());
        observer.beforeStore(receiver, field, result);
        boolean sizeError = Arithmetic.store(result, field, receiver.rounded(), protect);
        observer.afterStore(receiver, field, sizeError);
        return sizeError;
    }

    private BigDecimal read(Field field) {
        observer.beforeRead(field);
        return Numbers.read(field);
    }

    private Optional<BigDecimal> divide(BigDecimal dividend, BigDecimal divisor) {
        Optional<BigDecimal> quotient = Arithmetic.divide(dividend, divisor);
        observer.divided(dividend, divisor, quotient);
        return quotient;
    }

    /** Whether GnuCOBOL has its shortcut for this operand. A SIZE ERROR phrase and ROUNDED rule it out as well. */
    private boolean takesShortcut(Update statement) {
        if (!List.of(Operator.ADD, Operator.SUBTRACT).contains(statement.operator())) {
            return false;
        }
        return switch (statement.operand()) {
            case NumericLiteral literal -> Arithmetic.hasShortcut(Numbers.read(Field.of(literal)));
            case DataReference item -> Arithmetic.hasShortcut((NumericType) storage.field(item).type());
            case Negation negation -> false;
            case Operation sum -> false;
        };
    }

    private Field field(Expression operand) {
        return switch (operand) {
            case NumericLiteral literal -> Field.of(literal);
            case DataReference item -> storage.field(item);
            case Negation negation -> throw new IllegalArgumentException("not a single operand: " + negation);
            case Operation operation -> throw new IllegalArgumentException("not a single operand: " + operation);
        };
    }

    /**
     * The value of an expression. A long sum is as deep as it is long, so only the right sides of operations
     * recurse.
     */
    private Optional<BigDecimal> evaluate(Expression expression) {
        Deque<Operation> waiting = new ArrayDeque<>();
        Expression first = expression;
        while (first instanceof Operation operation) {
            waiting.push(operation);
            first = operation.left();
        }
        Optional<BigDecimal> result = first instanceof Negation negation
                ? rightSide(negation.operand()).map(BigDecimal::negate)
                : Optional.of(read(field(first)));
        while (!waiting.isEmpty()) {
            Operation operation = waiting.pop();
            Optional<BigDecimal> right = rightSide(operation.right());
            if (isSum(operation) && operation.right() instanceof NumericLiteral literal) {
                result.ifPresent(left -> literals.linedUpWith(literal, left.scale()));
            }
            result = apply(operation.operator(), result, right);
        }
        return result;
    }

    /** The value of what stands behind an operator. A literal has a register there. */
    private Optional<BigDecimal> rightSide(Expression expression) {
        if (!(expression instanceof NumericLiteral literal)) {
            return evaluate(expression);
        }
        BigDecimal number = literals.withPlaces(literal, read(Field.of(literal)));
        observer.literalRead(literal, number);
        return Optional.of(number);
    }

    private static boolean isSum(Operation operation) {
        return operation.operator() == Operator.ADD || operation.operator() == Operator.SUBTRACT;
    }

    private Optional<BigDecimal> apply(
            Operator operator, Optional<BigDecimal> left, Optional<BigDecimal> right) {
        if (left.isEmpty() || right.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal a = left.get();
        BigDecimal b = right.get();
        return switch (operator) {
            case ADD -> Optional.of(a.add(b));
            case SUBTRACT -> Optional.of(a.subtract(b));
            case MULTIPLY -> Optional.of(a.multiply(b));
            case DIVIDE -> divide(a, b);
        };
    }
}
