package cobolparity.engine;

import cobolparity.ir.AllOf;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.AnyOf;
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
import cobolparity.ir.Relation;
import cobolparity.runtime.CharacterClasses;
import cobolparity.runtime.Comparison;
import cobolparity.runtime.Field;
import java.util.Arrays;

/** Answers the conditions of one run. Asking can change storage, because reading a number can repair its sign. */
final class Conditions {
    private final WorkingStorage storage;
    private final Calculator calculator;

    Conditions(WorkingStorage storage, Calculator calculator) {
        this.storage = storage;
        this.calculator = calculator;
    }

    /** Whether the condition is true now. What stands behind the part that decides it is not looked at. */
    boolean holds(Condition condition) {
        return switch (condition) {
            case Relation relation -> holds(relation);
            case ClassCondition test -> CharacterClasses.contains(test.characters(), storage.field(test.item()));
            case Not not -> !holds(not.condition());
            case AllOf all -> all.conditions().stream().allMatch(this::holds);
            case AnyOf any -> any.conditions().stream().anyMatch(this::holds);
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

    /** If one side has to be calculated, the other one is read as if it had to be calculated too. */
    private int compare(Comparand left, Comparand right) {
        if (isCalculated(left) || isCalculated(right)) {
            return calculator.compare((Expression) left, (Expression) right);
        }
        if (left instanceof NumericLiteral literal) {
            return Comparison.compare(literal, field(right));
        }
        if (right instanceof NumericLiteral literal) {
            return Comparison.compare(field(left), literal);
        }
        if (left instanceof FigurativeConstant constant) {
            Field other = field(right);
            return Comparison.compare(filled(constant, other), other);
        }
        if (right instanceof FigurativeConstant constant) {
            Field other = field(left);
            return Comparison.compare(other, filled(constant, other));
        }
        return Comparison.compare(field(left), field(right));
    }

    /** A text as long as the other side, with nothing but the constant's character. */
    private static Field filled(FigurativeConstant constant, Field other) {
        byte[] text = new byte[other.type().length()];
        Arrays.fill(text, (byte) (constant == FigurativeConstant.ZERO ? '0' : ' '));
        return new Field(text, 0, new AlphanumericType(text.length));
    }

    private static boolean isCalculated(Comparand side) {
        return side instanceof Operation || side instanceof Negation;
    }

    private Field field(Comparand side) {
        return switch (side) {
            case AlphanumericLiteral literal -> Field.of(literal);
            case DataReference item -> storage.field(item);
            case Expression other -> throw new IllegalArgumentException("neither an item nor a text: " + other);
            case FigurativeConstant other -> throw new IllegalArgumentException("not beside an item: " + other);
        };
    }
}
