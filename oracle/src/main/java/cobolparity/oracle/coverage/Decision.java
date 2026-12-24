package cobolparity.oracle.coverage;

import cobolparity.ir.AllOf;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AnyOf;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.ClassCondition;
import cobolparity.ir.Comparand;
import cobolparity.ir.Condition;
import cobolparity.ir.Constant;
import cobolparity.ir.DataReference;
import cobolparity.ir.Expression;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.Negation;
import cobolparity.ir.Not;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Relation;
import cobolparity.ir.Statement;
import cobolparity.runtime.Arithmetic;
import cobolparity.runtime.CharacterClasses;
import cobolparity.runtime.Comparison;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the branch of an IF or EVALUATE as the engine does, with a copy of the items. A subclass does one thing in
 * another way, which shows what would run without a rule.
 */
class Decision {
    /**
     * A statement that the engine has decided.
     *
     * @param before what the items held before
     * @param literals the values of the literals behind operators, in the order in which they were read. They can have
     *     more decimal places than is written, because of statements that ran before
     */
    record Step(Choice choice, State before, List<LiteralRead> literals) {
        Step {
            literals = List.copyOf(literals);
        }
    }

    /** A literal and the value that it had when it was read. */
    record LiteralRead(NumericLiteral literal, BigDecimal number) {}

    /**
     * What a side of a comparison gives.
     *
     * @param number the result. If there is none, the left side of the operation that should have given it
     * @param exists false after a division by zero, and for everything calculated from that
     */
    record Result(BigDecimal number, boolean exists) {
        Result negated() {
            return new Result(exists ? number.negate() : BigDecimal.ZERO, exists);
        }
    }

    /** GnuCOBOL marks a missing result with this scale, and compares it all the same. */
    private static final int NO_RESULT = -32768;

    final Step step;
    /** What the items hold by now. */
    final State state;
    private final Map<NumericLiteral, Deque<BigDecimal>> literals = new IdentityHashMap<>();
    private List<Statement> chosen = List.of();

    Decision(Step step) {
        this.step = step;
        this.state = step.before().copy();
        for (LiteralRead read : step.literals()) {
            literals.computeIfAbsent(read.literal(), key -> new ArrayDeque<>()).add(read.number());
        }
    }

    final Decision run() {
        chosen = choose();
        return this;
    }

    /** The statements that run now. */
    final List<Statement> chosen() {
        return chosen;
    }

    final boolean holds(Condition condition) {
        return switch (condition) {
            case Relation relation -> holds(relation);
            case ClassCondition test -> isInClass(test);
            case Not not -> !holds(not.condition());
            case AllOf all -> all(all.conditions());
            case AnyOf any -> any(any.conditions());
            case Constant constant -> constant.value();
        };
    }

    private boolean holds(Relation relation) {
        int result = compare(relation.left(), relation.right());
        return switch (relation.operator()) {
            case EQUAL -> result == 0;
            case NOT_EQUAL -> result != 0;
            case LESS -> result < 0;
            case LESS_OR_EQUAL -> result <= 0;
            case GREATER -> result > 0;
            case GREATER_OR_EQUAL -> result >= 0;
        };
    }

    private int compare(Comparand left, Comparand right) {
        if (isCalculated(left) || isCalculated(right)) {
            return calculated((Expression) left, (Expression) right);
        }
        if (left instanceof NumericLiteral literal) {
            return fields(literal, field(right));
        }
        if (right instanceof NumericLiteral literal) {
            return fields(field(left), literal);
        }
        if (left instanceof FigurativeConstant constant) {
            Field other = field(right);
            return fields(filled(constant, other), other);
        }
        if (right instanceof FigurativeConstant constant) {
            Field other = field(left);
            return fields(other, filled(constant, other));
        }
        return fields(field(left), field(right));
    }

    /** A text as long as the other side, with nothing but the constant's character, as the engine makes it. */
    private static Field filled(FigurativeConstant constant, Field other) {
        byte[] text = Otherwise.filled(other.type(), constant == FigurativeConstant.ZERO ? '0' : ' ');
        return new Field(text, 0, new AlphanumericType(text.length));
    }

    static boolean isCalculated(Comparand side) {
        return side instanceof Operation || side instanceof Negation;
    }

    final Field field(Comparand side) {
        return switch (side) {
            case AlphanumericLiteral literal -> Field.of(literal);
            case NumericLiteral literal -> Field.of(literal);
            case DataReference item -> state.field(item);
            case Operation operation -> throw new IllegalArgumentException("not a single operand: " + operation);
            case Negation negation -> throw new IllegalArgumentException("not a single operand: " + negation);
            case FigurativeConstant constant -> throw new IllegalArgumentException("not beside an item: " + constant);
        };
    }

    final Result value(Expression expression) {
        return switch (expression) {
            case Operation operation -> apply(
                    operation.operator(), value(operation.left()), rightSide(operation.right()));
            case Negation negation -> rightSide(negation.operand()).negated();
            case NumericLiteral literal -> new Result(Numbers.read(Field.of(literal)), true);
            case DataReference item -> new Result(Numbers.read(field(item)), true);
        };
    }

    private Result rightSide(Expression expression) {
        return expression instanceof NumericLiteral literal
                ? new Result(behindOperator(literal), true)
                : value(expression);
    }

    private Result apply(Operator operator, Result left, Result right) {
        BigDecimal a = left.number();
        BigDecimal b = right.number();
        if (!left.exists() || !right.exists()) {
            return new Result(a, false);
        }
        return switch (operator) {
            case ADD -> new Result(a.add(b), true);
            case SUBTRACT -> new Result(a.subtract(b), true);
            case MULTIPLY -> new Result(a.multiply(b), true);
            case DIVIDE -> {
                Optional<BigDecimal> quotient = Arithmetic.divide(a, b);
                yield new Result(quotient.orElse(a), quotient.isPresent());
            }
        };
    }

    // What follows is what a subclass can do in another way.

    List<Statement> choose() {
        for (Branch branch : step.choice().branches()) {
            if (holds(branch.condition())) {
                return branch.statements();
            }
        }
        return step.choice().otherwise();
    }

    boolean all(List<Condition> conditions) {
        return conditions.stream().allMatch(this::holds);
    }

    boolean any(List<Condition> conditions) {
        return conditions.stream().anyMatch(this::holds);
    }

    boolean isInClass(ClassCondition test) {
        return CharacterClasses.contains(test.characters(), field(test.item()));
    }

    /** Compares two sides, at least one of which has to be calculated. */
    int calculated(Expression left, Expression right) {
        Result first = value(left);
        return comparable(first).compareTo(comparable(value(right)));
    }

    /** The number that a comparison sees. */
    BigDecimal comparable(Result result) {
        return result.exists() ? result.number() : new BigDecimal(result.number().unscaledValue(), NO_RESULT);
    }

    /** A literal behind an operator. One that the engine has not read has the places that are written. */
    BigDecimal behindOperator(NumericLiteral literal) {
        Deque<BigDecimal> numbers = literals.getOrDefault(literal, new ArrayDeque<>());
        return numbers.isEmpty() ? Numbers.read(Field.of(literal)) : numbers.remove();
    }

    /** Compares two items, or an item with an alphanumeric literal. */
    int fields(Field left, Field right) {
        return Comparison.compare(left, right);
    }

    int fields(Field left, NumericLiteral right) {
        return Comparison.compare(left, right);
    }

    int fields(NumericLiteral left, Field right) {
        return Comparison.compare(left, right);
    }
}
