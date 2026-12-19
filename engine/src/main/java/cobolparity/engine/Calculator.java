package cobolparity.engine;

import cobolparity.ir.Compute;
import cobolparity.ir.DataReference;
import cobolparity.ir.Expression;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Receiver;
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

    Calculator(WorkingStorage storage) {
        this.storage = storage;
    }

    /** Works out one result and stores it in the receivers from left to right. */
    void compute(Compute statement) {
        Optional<BigDecimal> result = evaluate(statement.expression());
        for (Receiver receiver : statement.receivers()) {
            store(result, receiver);
        }
    }

    /** Changes the receivers from left to right. */
    void update(Update statement) {
        Expression operand = statement.operand();
        // A sum is worked out once. A single operand is read again for each receiver, and one of them can be the
        // operand itself.
        Optional<Optional<BigDecimal>> sum =
                operand instanceof Operation ? Optional.of(evaluate(operand)) : Optional.empty();
        boolean shortcut = takesShortcut(statement);
        for (Receiver receiver : statement.receivers()) {
            Field field = storage.field(receiver.item());
            if (shortcut && !receiver.rounded()) {
                if (statement.operator() == Operator.ADD) {
                    Arithmetic.addWhole(field, field(operand));
                } else {
                    Arithmetic.subtractWhole(field, field(operand));
                }
            } else {
                Optional<BigDecimal> old = Optional.of(Numbers.read(field));
                store(apply(statement.operator(), old, sum.orElseGet(() -> evaluate(operand))), receiver);
            }
        }
    }

    private void store(Optional<BigDecimal> result, Receiver receiver) {
        Arithmetic.store(result, storage.field(receiver.item()), receiver.rounded(), false);
    }

    /** Whether GnuCOBOL adds or subtracts the operand through its shortcut for small whole numbers. */
    private boolean takesShortcut(Update statement) {
        if (!List.of(Operator.ADD, Operator.SUBTRACT).contains(statement.operator())) {
            return false;
        }
        return switch (statement.operand()) {
            case NumericLiteral literal -> Arithmetic.hasShortcut(Numbers.read(Field.of(literal)));
            case DataReference item -> Arithmetic.hasShortcut((NumericType) storage.field(item).type());
            case Operation sum -> false;
        };
    }

    private Field field(Expression operand) {
        return switch (operand) {
            case NumericLiteral literal -> Field.of(literal);
            case DataReference item -> storage.field(item);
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
        Optional<BigDecimal> result = Optional.of(Numbers.read(field(first)));
        while (!waiting.isEmpty()) {
            Operation operation = waiting.pop();
            result = apply(operation.operator(), result, evaluate(operation.right()));
        }
        return result;
    }

    private static Optional<BigDecimal> apply(Operator operator, Optional<BigDecimal> left, Optional<BigDecimal> right) {
        if (left.isEmpty() || right.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal a = left.get();
        BigDecimal b = right.get();
        return switch (operator) {
            case ADD -> Optional.of(a.add(b));
            case SUBTRACT -> Optional.of(a.subtract(b));
            case MULTIPLY -> Optional.of(a.multiply(b));
            case DIVIDE -> Arithmetic.divide(a, b);
        };
    }
}
