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

/** Does the arithmetic of one run. An empty result is that of a division by zero. */
final class Calculator {
    private final WorkingStorage storage;
    private final LiteralRegisters literals;
    private final RunObserver observer;

    Calculator(WorkingStorage storage, LiteralRegisters literals, RunObserver observer) {
        this.storage = storage;
        this.literals = literals;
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
        return switch (statement) {
            case Compute compute -> compute(compute, protect);
            case Update update -> update(update, protect);
            case DivideWithRemainder divide -> divide(divide, protect);
        };
    }

    /** The result is worked out once. Each receiver is found when the ones in front of it have been stored. */
    private boolean compute(Compute statement, boolean protect) {
        Optional<BigDecimal> result = evaluate(statement.expression()).result();
        boolean sizeError = false;
        for (Receiver receiver : statement.receivers()) {
            sizeError |= store(result, receiver, storage.field(receiver.item()), protect);
        }
        return sizeError;
    }

    private boolean update(Update statement, boolean protect) {
        Expression operand = statement.operand();
        // A sum is worked out once. A single operand is found and read again for each receiver, and one of them can be
        // the operand itself.
        Optional<Value> sum = operand instanceof Operation ? Optional.of(evaluate(operand)) : Optional.empty();
        boolean shortcut = !protect && takesShortcut(statement);
        boolean sizeError = false;
        for (Receiver receiver : statement.receivers()) {
            Field field = storage.field(receiver.item());
            if (shortcut && !receiver.rounded()) {
                Field number = field(operand);
                observer.beforeShortcut(statement.operator(), receiver, field, number);
                if (statement.operator() == Operator.ADD) {
                    Arithmetic.addWhole(field, number);
                } else {
                    Arithmetic.subtractWhole(field, number);
                }
            } else {
                Value old = Value.of(read(field));
                Value result = apply(statement.operator(), old, sum.orElseGet(() -> evaluate(operand)));
                sizeError |= store(result.result(), receiver, field, protect);
            }
        }
        return sizeError;
    }

    /** Stores the quotient first. The remainder follows even if the quotient was too large for its receiver. */
    private boolean divide(DivideWithRemainder statement, boolean protect) {
        BigDecimal dividend = read(field(statement.dividend()));
        BigDecimal divisor = read(field(statement.divisor()));
        Optional<BigDecimal> quotient = divide(dividend, divisor);
        NumericType type = (NumericType) storage.typeOf(statement.quotient().item());
        Optional<BigDecimal> remainder = Arithmetic.remainder(dividend, divisor, quotient, type.scale());
        boolean quotientError =
                store(quotient, statement.quotient(), storage.field(statement.quotient().item()), protect);
        Receiver remainderReceiver = new Receiver(statement.remainder(), false);
        boolean remainderError = store(remainder, remainderReceiver, storage.field(statement.remainder()), protect);
        return quotientError || remainderError;
    }

    /** @param field where the receiver is now */
    private boolean store(Optional<BigDecimal> result, Receiver receiver, Field field, boolean protect) {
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
            case DataReference item -> Arithmetic.hasShortcut((NumericType) storage.typeOf(item));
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
     * Compares two expressions. The result is negative, zero or positive, as the left one is less than, equal to or
     * greater than the right one.
     */
    int compare(Expression left, Expression right) {
        BigDecimal first = evaluate(left).comparable();
        return first.compareTo(evaluate(right).comparable());
    }

    /**
     * The value of an expression. A long sum is as deep as it is long, so only the right sides of operations
     * recurse.
     */
    private Value evaluate(Expression expression) {
        Deque<Operation> waiting = new ArrayDeque<>();
        Expression first = expression;
        while (first instanceof Operation operation) {
            waiting.push(operation);
            first = operation.left();
        }
        Value result = first instanceof Negation negation
                ? rightSide(negation.operand()).negated()
                : Value.of(read(field(first)));
        while (!waiting.isEmpty()) {
            Operation operation = waiting.pop();
            Value right = rightSide(operation.right());
            if (isSum(operation) && operation.right() instanceof NumericLiteral literal && result.exists()) {
                literals.linedUpWith(literal, result.number().scale());
            }
            result = apply(operation.operator(), result, right);
        }
        return result;
    }

    /** The value of what stands behind an operator. A literal has a register there. */
    private Value rightSide(Expression expression) {
        if (!(expression instanceof NumericLiteral literal)) {
            return evaluate(expression);
        }
        BigDecimal number = literals.withPlaces(literal, read(Field.of(literal)));
        observer.literalRead(literal, number);
        return Value.of(number);
    }

    private static boolean isSum(Operation operation) {
        return operation.operator() == Operator.ADD || operation.operator() == Operator.SUBTRACT;
    }

    private Value apply(Operator operator, Value left, Value right) {
        if (!left.exists() || !right.exists()) {
            return Value.none(left.number());
        }
        BigDecimal a = left.number();
        BigDecimal b = right.number();
        return switch (operator) {
            case ADD -> Value.of(a.add(b));
            case SUBTRACT -> Value.of(a.subtract(b));
            case MULTIPLY -> Value.of(a.multiply(b));
            case DIVIDE -> divide(a, b).map(Value::of).orElse(Value.none(a));
        };
    }

    /**
     * What an expression gives.
     *
     * @param number the result. If there is none, the left side of the operation that should have given it
     * @param exists false after a division by zero, and for everything calculated from that
     */
    private record Value(BigDecimal number, boolean exists) {
        /** GnuCOBOL marks a missing result with this scale. It never checks for that when it compares. */
        private static final int NO_RESULT = -32768;

        static Value of(BigDecimal number) {
            return new Value(number, true);
        }

        static Value none(BigDecimal left) {
            return new Value(left, false);
        }

        /** Zero minus the value. */
        Value negated() {
            return exists ? of(number.negate()) : none(BigDecimal.ZERO);
        }

        Optional<BigDecimal> result() {
            return exists ? Optional.of(number) : Optional.empty();
        }

        /** The number that a comparison sees. A missing result has the digits of {@code number} and a huge size. */
        BigDecimal comparable() {
            return exists ? number : new BigDecimal(number.unscaledValue(), NO_RESULT);
        }
    }
}
