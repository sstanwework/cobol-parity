package cobolparity.oracle.coverage;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Branch;
import cobolparity.ir.CharacterClass;
import cobolparity.ir.ClassCondition;
import cobolparity.ir.Condition;
import cobolparity.ir.DataReference;
import cobolparity.ir.Expression;
import cobolparity.ir.GroupType;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Statement;
import cobolparity.runtime.Comparison;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * How an IF or EVALUATE would be decided without one of the rules.
 *
 * @param rule the rule that is missing
 * @param decision decides a statement without it
 */
record DecisionWithoutRule(Rule rule, Function<Decision.Step, Decision> decision) {
    /** A rule can be here twice. It counts if either way makes a difference. */
    static final List<DecisionWithoutRule> ALL = List.of(
            new DecisionWithoutRule(Rule.COMPARE_NUMBERS, NumbersAsDigits::new),
            new DecisionWithoutRule(Rule.COMPARE_NUMBER_WITH_TEXT, NumberAsWritten::new),
            new DecisionWithoutRule(Rule.COMPARE_NUMBER_WITH_TEXT, SignLeftIn::new),
            new DecisionWithoutRule(Rule.COMPARE_TEXTS, FilledWithNul::new),
            new DecisionWithoutRule(Rule.COMPARE_EXPRESSION, DecimalsCut::new),
            new DecisionWithoutRule(Rule.COMPARE_EXPRESSION, ItemReadAlone::new),
            new DecisionWithoutRule(Rule.COMPARE_DIVISION_BY_ZERO, ZeroForNoResult::new),
            new DecisionWithoutRule(Rule.COMPARE_LITERAL_PLACES, LiteralsAsWritten::new),
            new DecisionWithoutRule(Rule.COMPARE_EQUAL_PICTURES, EqualPicturesAsNumbers::new),
            new DecisionWithoutRule(Rule.COMPARE_BAD_BYTES, BadDigitsAsZeros::new),
            new DecisionWithoutRule(Rule.COMPARE_BAD_BYTES, ReadAsInArithmetic::new),
            new DecisionWithoutRule(Rule.COMPARE_BAD_SIGN, LeftSideAsRightSide::new),
            new DecisionWithoutRule(Rule.CLASS_NUMERIC, step -> new OtherClass(step, true)),
            new DecisionWithoutRule(Rule.CLASS_ALPHABETIC, step -> new OtherClass(step, false)),
            new DecisionWithoutRule(Rule.CONDITION_SHORT_CIRCUIT, EveryPart::new),
            new DecisionWithoutRule(Rule.EVALUATE_FIRST_MATCH, LastMatch::new),
            new DecisionWithoutRule(Rule.EVALUATE_READS_AGAIN, SubjectsReadOnce::new));

    /** The most digits that a whole number can have to be compared as a 64-bit integer. */
    private static final int MAX_INTEGER_DIGITS = 18;

    private static boolean isNumeric(Field field) {
        return field.type() instanceof NumericType;
    }

    private static boolean isInteger(Field field) {
        return field.type() instanceof NumericType type && type.scale() == 0 && type.digits() <= MAX_INTEGER_DIGITS;
    }

    /** What a whole item is compared as beside another one. Each byte counts as its distance from the character 0. */
    private static long integer(Field field) {
        byte[] bytes = field.bytes();
        boolean negative = Bytes.isSigned(field) && Bytes.isNegativeDigit(Bytes.last(bytes));
        long number = 0;
        for (byte digit : negative ? Bytes.withoutSign(bytes) : bytes) {
            number = number * 10 + (digit - '0');
        }
        return negative ? -number : number;
    }

    /** Two unsigned items with the same digits and decimal places are compared as texts. */
    private static boolean haveEqualPictures(Field left, Field right) {
        return left.type().equals(right.type()) && isNumeric(left) && !Bytes.isSigned(left);
    }

    /** Gives a comparison another result, but only after it has read the items as it should. */
    private abstract static class OtherResult extends Decision {
        OtherResult(Step step) {
            super(step);
        }

        @Override
        final int fields(Field left, Field right) {
            Field first = State.copy(left);
            Field second = State.copy(right);
            return other(first, second, super.fields(left, right));
        }

        @Override
        final int fields(Field left, NumericLiteral right) {
            Field first = State.copy(left);
            return other(first, Field.of(right), super.fields(left, right));
        }

        @Override
        final int fields(NumericLiteral left, Field right) {
            Field second = State.copy(right);
            return other(Field.of(left), second, super.fields(left, right));
        }

        /** @param left the left side as it was before @param result what the comparison gives */
        abstract int other(Field left, Field right, int result);
    }

    private static final class NumbersAsDigits extends OtherResult {
        NumbersAsDigits(Step step) {
            super(step);
        }

        @Override
        int other(Field left, Field right, int result) {
            return isNumeric(left) && isNumeric(right) ? Comparison.compare(digits(left), digits(right)) : result;
        }

        private static Field digits(Field number) {
            return Field.of(new AlphanumericLiteral(Bytes.ascii(Bytes.withoutSign(number.bytes()))));
        }
    }

    private static final class NumberAsWritten extends OtherResult {
        NumberAsWritten(Step step) {
            super(step);
        }

        @Override
        int other(Field left, Field right, int result) {
            return isNumeric(left) == isNumeric(right) ? result : Comparison.compare(written(left), written(right));
        }

        private static Field written(Field field) {
            return isNumeric(field)
                    ? Field.of(new AlphanumericLiteral(Numbers.read(field).toPlainString()))
                    : field;
        }
    }

    /** Without the rule, a text that shares the last byte of the number beside it would hold the sign there. */
    private static final class SignLeftIn extends Decision {
        SignLeftIn(Step step) {
            super(step);
        }

        @Override
        int fields(Field left, Field right) {
            if (isNumeric(left) == isNumeric(right) || !left.overlaps(right)) {
                return super.fields(left, right);
            }
            // Copies share no bytes, so each is read as it was.
            Field first = State.copy(left);
            Field second = State.copy(right);
            super.fields(left, right);
            return Comparison.compare(first, second);
        }
    }

    private static final class FilledWithNul extends OtherResult {
        FilledWithNul(Step step) {
            super(step);
        }

        @Override
        int other(Field left, Field right, int result) {
            // Only filling up can make a difference, and a shorter array counts as less than a longer one.
            return isNumeric(left) || isNumeric(right) ? result : Arrays.compareUnsigned(left.bytes(), right.bytes());
        }
    }

    private static final class EqualPicturesAsNumbers extends OtherResult {
        EqualPicturesAsNumbers(Step step) {
            super(step);
        }

        @Override
        int other(Field left, Field right, int result) {
            if (!haveEqualPictures(left, right)) {
                return result;
            }
            return isInteger(left)
                    ? Long.compare(integer(left), integer(right))
                    : Numbers.read(left).compareTo(Numbers.read(right));
        }
    }

    private static final class BadDigitsAsZeros extends OtherResult {
        BadDigitsAsZeros(Step step) {
            super(step);
        }

        @Override
        int other(Field left, Field right, int result) {
            return isNumeric(left) && isNumeric(right) && !haveEqualPictures(left, right)
                    ? Numbers.read(withZeros(left)).compareTo(Numbers.read(withZeros(right)))
                    : result;
        }

        /** The last byte of a signed item is for another rule, so it stays. */
        private static Field withZeros(Field number) {
            byte[] bytes = number.bytes();
            for (int i = 0; i < bytes.length; i++) {
                if (!Bytes.isDigit(bytes[i]) && !(i == bytes.length - 1 && Bytes.isSigned(number))) {
                    bytes[i] = '0';
                }
            }
            return new Field(bytes, 0, number.type());
        }
    }

    private static final class ReadAsInArithmetic extends OtherResult {
        ReadAsInArithmetic(Step step) {
            super(step);
        }

        @Override
        int other(Field left, Field right, int result) {
            return isNumeric(left) && isNumeric(right) && !haveEqualPictures(left, right)
                            && !Bytes.hasBadSign(left) && !Bytes.hasBadSign(right)
                    ? Numbers.read(left).compareTo(Numbers.read(right))
                    : result;
        }
    }

    /** Reads a whole number on the left as it is read on the right. */
    /** A group beside a number, read as a whole number without a sign, each byte as its distance from 0. */
    private static final class GroupAsNumber extends OtherResult {
        GroupAsNumber(Step step) {
            super(step);
        }

        @Override
        int other(Field left, Field right, int result) {
            if (isGroup(left) && isNumeric(right)) {
                return Comparison.compare(asNumber(left), right);
            }
            if (isNumeric(left) && isGroup(right)) {
                return Comparison.compare(left, asNumber(right));
            }
            return result;
        }

        private static boolean isGroup(Field field) {
            return field.type() instanceof GroupType group && group.length() <= MAX_INTEGER_DIGITS;
        }

        private static Field asNumber(Field group) {
            return new Field(group.bytes(), 0, new NumericType(group.type().length(), 0, false));
        }
    }

    private static final class LeftSideAsRightSide extends Decision {
        LeftSideAsRightSide(Step step) {
            super(step);
        }

        @Override
        int fields(Field left, Field right) {
            return isInteger(left) && isInteger(right) && Bytes.hasBadSign(left)
                    ? -super.fields(right, left)
                    : super.fields(left, right);
        }

        @Override
        int fields(Field left, NumericLiteral right) {
            return isInteger(left) && right.scale() == 0 && Bytes.hasBadSign(left)
                    ? -super.fields(right, left)
                    : super.fields(left, right);
        }
    }

    /** Compares what an item with the decimal places of the other side would hold. */
    private static final class DecimalsCut extends Decision {
        DecimalsCut(Step step) {
            super(step);
        }

        @Override
        int calculated(Expression left, Expression right) {
            if (isCalculated(left) && isCalculated(right)) {
                return super.calculated(left, right);
            }
            Result first = value(left);
            Result second = value(right);
            if (!first.exists() || !second.exists()) {
                return comparable(first).compareTo(comparable(second));
            }
            return isCalculated(left)
                    ? cut(first, second).compareTo(second.number())
                    : first.number().compareTo(cut(second, first));
        }

        private static BigDecimal cut(Result result, Result other) {
            return result.number().setScale(other.number().scale(), RoundingMode.DOWN);
        }
    }

    /** Reads an item beside an expression as it is read beside a whole number. */
    private static final class ItemReadAlone extends Decision {
        ItemReadAlone(Step step) {
            super(step);
        }

        @Override
        int calculated(Expression left, Expression right) {
            return comparable(side(left)).compareTo(comparable(side(right)));
        }

        private Result side(Expression expression) {
            if (!(expression instanceof DataReference item)
                    || !isInteger(field(item))
                    || Bytes.hasBadSign(field(item))) {
                return value(expression);
            }
            return new Result(BigDecimal.valueOf(integer(field(item))), true);
        }
    }

    private static final class ZeroForNoResult extends Decision {
        ZeroForNoResult(Step step) {
            super(step);
        }

        @Override
        BigDecimal comparable(Result result) {
            return result.exists() ? super.comparable(result) : BigDecimal.ZERO;
        }
    }

    private static final class LiteralsAsWritten extends Decision {
        LiteralsAsWritten(Step step) {
            super(step);
        }

        @Override
        BigDecimal behindOperator(NumericLiteral literal) {
            return Numbers.read(Field.of(literal));
        }
    }

    /** Gives the other answer to every class condition of one kind. */
    private static final class OtherClass extends Decision {
        private final boolean numeric;

        OtherClass(Step step, boolean numeric) {
            super(step);
            this.numeric = numeric;
        }

        @Override
        boolean isInClass(ClassCondition test) {
            return super.isInClass(test) != (numeric == (test.characters() == CharacterClass.NUMERIC));
        }
    }

    private static final class EveryPart extends Decision {
        EveryPart(Step step) {
            super(step);
        }

        @Override
        boolean all(List<Condition> conditions) {
            return conditions.stream().map(this::holds).toList().stream().allMatch(holds -> holds);
        }

        @Override
        boolean any(List<Condition> conditions) {
            return conditions.stream().map(this::holds).toList().stream().anyMatch(holds -> holds);
        }
    }

    /** An IF has one branch only, so this is about EVALUATE. */
    private static final class LastMatch extends Decision {
        LastMatch(Step step) {
            super(step);
        }

        @Override
        List<Statement> choose() {
            List<Statement> found = super.choose();
            // Every branch is tried on its own, so that no literal and no sign is read that the engine has not read.
            for (Branch branch : step.choice().branches()) {
                if (branch.statements() != found && new Decision(step).holds(branch.condition())) {
                    found = branch.statements();
                }
            }
            return found;
        }
    }

    /** Every WHEN sees what the items held at first. Only an EVALUATE has more than one branch. */
    private static final class SubjectsReadOnce extends Decision {
        SubjectsReadOnce(Step step) {
            super(step);
        }

        @Override
        List<Statement> choose() {
            // What is repaired stays repaired.
            super.choose();
            for (Branch branch : step.choice().branches()) {
                if (new Decision(step).holds(branch.condition())) {
                    return branch.statements();
                }
            }
            return step.choice().otherwise();
        }
    }
}
