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
import cobolparity.ir.Update;
import cobolparity.runtime.Arithmetic;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * How an arithmetic statement would be carried out without one of the rules.
 *
 * @param rule the rule that is missing
 * @param calculation carries out a statement without it
 */
record WithoutRule(Rule rule, Function<Calculation.Step, Calculation> calculation) {
    /** A rule can be here twice. It counts if either way makes a difference. */
    static final List<WithoutRule> ALL = List.of(
            new WithoutRule(Rule.STORED_SIGN, NoSign::new),
            new WithoutRule(Rule.RECEIVER_AS_OPERAND, OperandAlone::new),
            new WithoutRule(Rule.GIVING, OldValueAdded::new),
            new WithoutRule(Rule.RESULT_CUT, Rounded::new),
            new WithoutRule(Rule.RESULT_ROUNDED, NotRounded::new),
            new WithoutRule(Rule.RESULT_TOO_LARGE, NotStoredWhenTooLarge::new),
            new WithoutRule(Rule.RESULT_NEGATIVE_ZERO, PlainZero::new),
            new WithoutRule(Rule.RESULT_UNSIGNED, NegativeNotStored::new),
            new WithoutRule(Rule.OPERAND_READ_AGAIN, OperandReadOnce::new),
            new WithoutRule(Rule.ADD_ZERO, ZeroAdded::new),
            new WithoutRule(Rule.SUBTRACT_LOWEST_INTEGER, LowestSubtracted::new),
            new WithoutRule(Rule.DIVISION_PLACES, OnePlaceFewer::new),
            new WithoutRule(Rule.DIVISION_BY_ZERO, ZeroForNoResult::new),
            new WithoutRule(Rule.REMAINDER, NoRemainder::new),
            new WithoutRule(Rule.REMAINDER_OF_ROUNDED, RemainderOfStoredQuotient::new),
            new WithoutRule(Rule.REMAINDER_OF_TOO_LARGE, RemainderNotStored::new),
            new WithoutRule(Rule.REMAINDER_NOT_ROUNDED, RemainderRounded::new),
            new WithoutRule(Rule.COMPUTE_ORDER, LeftToRight::new),
            new WithoutRule(Rule.COMPUTE_PRECISION, NothingLost::new),
            new WithoutRule(Rule.COMPUTE_CONSTANTS, ZerosWithoutPlaces::new),
            new WithoutRule(Rule.LITERAL_KEEPS_PLACES, LiteralsAsWritten::new),
            new WithoutRule(Rule.COMPUTE_SIZE_ERROR, ZeroForNoResult::new),
            new WithoutRule(Rule.COMPUTE_BAD_BYTES, ReadThroughShortcut::new),
            new WithoutRule(Rule.SIZE_ERROR_KEEPS_BYTES, AlwaysStored::new),
            new WithoutRule(Rule.SIZE_ERROR_SEVERAL_RECEIVERS, AllOrNone::new),
            new WithoutRule(Rule.SIZE_ERROR_WITHOUT_SHORTCUT, ShortcutInSpiteOfPhrase::new),
            new WithoutRule(Rule.OPERAND_BAD_BYTES, step -> new OtherDigits(step, false, true)),
            new WithoutRule(Rule.OPERAND_BAD_BYTES, step -> new OtherDigits(step, false, false)),
            new WithoutRule(Rule.OPERAND_BAD_BYTES_LONG, step -> new OtherDigits(step, true, true)),
            new WithoutRule(Rule.OPERAND_BAD_BYTES_LONG, step -> new OtherDigits(step, true, false)),
            new WithoutRule(Rule.OPERAND_BAD_BYTES_SHORTCUT, ShortcutReadsAsOthersDo::new),
            new WithoutRule(Rule.BINARY_ZEROS_IN_CALCULATIONS, ZeroInFrontAsOtherBytes::new));

    /** The receivers in the order in which they are stored. */
    static List<Receiver> receivers(ArithmeticStatement statement) {
        return switch (statement) {
            case Compute compute -> compute.receivers();
            case Update update -> update.receivers();
            case DivideWithRemainder divide ->
                    List.of(divide.quotient(), new Receiver(divide.remainder(), false));
        };
    }

    /** Changes what a receiver has got. */
    private abstract static class Afterwards extends Calculation {
        Afterwards(Step step) {
            super(step);
        }

        @Override
        final boolean store(Optional<BigDecimal> result, Receiver receiver) {
            boolean error = super.store(result, receiver);
            if (result.isPresent() && !(error && protects())) {
                DataReference name = receiver.item();
                state.set(name, changed(state.bytes(name), (NumericType) state.field(receiver.item()).type()));
            }
            return error;
        }

        abstract byte[] changed(byte[] stored, NumericType type);
    }

    private static final class NoSign extends Afterwards {
        NoSign(Step step) {
            super(step);
        }

        @Override
        byte[] changed(byte[] stored, NumericType type) {
            return type.signed() ? Bytes.withoutSign(stored) : stored;
        }
    }

    private static final class PlainZero extends Afterwards {
        PlainZero(Step step) {
            super(step);
        }

        @Override
        byte[] changed(byte[] stored, NumericType type) {
            byte[] plain = Bytes.withoutSign(stored);
            return type.signed() && Bytes.isZero(plain, 0, plain.length) ? plain : stored;
        }
    }

    private static final class OperandAlone extends Calculation {
        OperandAlone(Step step) {
            super(step);
        }

        @Override
        boolean takesShortcut(Update statement, Receiver receiver) {
            return false;
        }

        @Override
        Optional<BigDecimal> updated(Operator operator, BigDecimal old, BigDecimal operand) {
            return Optional.of(operand);
        }
    }

    /** For statements with GIVING only. */
    private static final class OldValueAdded extends Calculation {
        OldValueAdded(Step step) {
            super(step);
        }

        @Override
        boolean store(Optional<BigDecimal> result, Receiver receiver) {
            BigDecimal old = read(State.copy(state.field(receiver.item())));
            return super.store(result.map(old::add), receiver);
        }
    }

    private static final class Rounded extends Calculation {
        Rounded(Step step) {
            super(step);
        }

        @Override
        boolean rounds(Receiver receiver) {
            return true;
        }
    }

    private static final class NotRounded extends Calculation {
        NotRounded(Step step) {
            super(step);
        }

        @Override
        boolean rounds(Receiver receiver) {
            return false;
        }
    }

    private static final class NotStoredWhenTooLarge extends Calculation {
        NotStoredWhenTooLarge(Step step) {
            super(step);
        }

        @Override
        boolean protects() {
            return true;
        }
    }

    private static final class AlwaysStored extends Calculation {
        AlwaysStored(Step step) {
            super(step);
        }

        @Override
        boolean protects() {
            return false;
        }
    }

    private static final class NegativeNotStored extends Calculation {
        NegativeNotStored(Step step) {
            super(step);
        }

        @Override
        boolean store(Optional<BigDecimal> result, Receiver receiver) {
            NumericType type = (NumericType) state.field(receiver.item()).type();
            RoundingMode mode = rounds(receiver) ? RoundingMode.HALF_UP : RoundingMode.DOWN;
            boolean negative = result.isPresent() && result.get().setScale(type.scale(), mode).signum() < 0;
            return !(negative && !type.signed()) && super.store(result, receiver);
        }
    }

    private static final class OperandReadOnce extends Calculation {
        OperandReadOnce(Step step) {
            super(step);
        }

        @Override
        Field field(Expression operand) {
            Field now = super.field(operand);
            if (!(step.statement() instanceof Update && operand instanceof DataReference item)) {
                return now;
            }
            // It is read all the same, because that can repair its sign.
            read(now);
            return State.copy(step.before().field(item));
        }
    }

    private static final class ZeroAdded extends Calculation {
        ZeroAdded(Step step) {
            super(step);
        }

        @Override
        boolean addWhole(Operator operator, Receiver receiver, BigDecimal number) {
            return number.signum() == 0
                    ? store(Optional.of(read(state.field(receiver.item()))), receiver)
                    : super.addWhole(operator, receiver, number);
        }
    }

    private static final class LowestSubtracted extends Calculation {
        LowestSubtracted(Step step) {
            super(step);
        }

        @Override
        boolean addWhole(Operator operator, Receiver receiver, BigDecimal number) {
            return operator == Operator.SUBTRACT && number.compareTo(LOWEST) == 0
                    ? store(Optional.of(read(state.field(receiver.item())).subtract(number)), receiver)
                    : super.addWhole(operator, receiver, number);
        }
    }

    private static final class OnePlaceFewer extends Calculation {
        OnePlaceFewer(Step step) {
            super(step);
        }

        @Override
        Optional<BigDecimal> divide(BigDecimal dividend, BigDecimal divisor) {
            return super.divide(dividend, divisor)
                    .map(quotient -> quotient.setScale(Math.max(0, quotient.scale() - 1), RoundingMode.DOWN));
        }
    }

    private static final class ZeroForNoResult extends Calculation {
        ZeroForNoResult(Step step) {
            super(step);
        }

        @Override
        Optional<BigDecimal> divide(BigDecimal dividend, BigDecimal divisor) {
            return Optional.of(super.divide(dividend, divisor).orElse(BigDecimal.ZERO));
        }
    }

    private static final class NoRemainder extends Calculation {
        NoRemainder(Step step) {
            super(step);
        }

        @Override
        Optional<BigDecimal> remainder(
                DivideWithRemainder statement, BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient) {
            return quotient.map(exact -> BigDecimal.ZERO);
        }
    }

    private static final class RemainderOfStoredQuotient extends Calculation {
        RemainderOfStoredQuotient(Step step) {
            super(step);
        }

        @Override
        Optional<BigDecimal> remainder(
                DivideWithRemainder statement, BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient) {
            int places = ((NumericType) state.field(statement.quotient().item()).type()).scale();
            RoundingMode mode = rounds(statement.quotient()) ? RoundingMode.HALF_UP : RoundingMode.DOWN;
            return quotient.map(exact -> dividend.subtract(exact.setScale(places, mode).multiply(divisor)));
        }
    }

    private static final class RemainderNotStored extends Calculation {
        RemainderNotStored(Step step) {
            super(step);
        }

        @Override
        boolean storeRemainder(Optional<BigDecimal> remainder, Receiver receiver, boolean quotientError) {
            return !quotientError && super.storeRemainder(remainder, receiver, quotientError);
        }
    }

    /** For statements with ROUNDED behind the remainder only. */
    private static final class RemainderRounded extends Calculation {
        RemainderRounded(Step step) {
            super(step);
        }

        @Override
        boolean storeRemainder(Optional<BigDecimal> remainder, Receiver receiver, boolean quotientError) {
            return super.storeRemainder(remainder, new Receiver(receiver.item(), true), quotientError);
        }
    }

    /** For formulas in which a product or quotient stands behind a plus or minus without parentheses. */
    private static final class LeftToRight extends Calculation {
        LeftToRight(Step step) {
            super(step);
        }

        @Override
        Optional<BigDecimal> result(Expression expression) {
            return value(inOrder(expression));
        }

        /** Other literals stand behind an operator now, so the numbers that were read do not fit. */
        @Override
        BigDecimal behindOperator(NumericLiteral literal) {
            return Numbers.read(Field.of(literal));
        }

        /** Turns {@code A + (B * C)} into {@code (A + B) * C}. */
        private static Expression inOrder(Expression expression) {
            if (!(expression instanceof Operation operation)) {
                return expression;
            }
            return isSum(operation) && operation.right() instanceof Operation right && !isSum(right)
                    ? new Operation(
                            right.operator(),
                            inOrder(new Operation(operation.operator(), operation.left(), right.left())),
                            right.right())
                    : new Operation(operation.operator(), inOrder(operation.left()), operation.right());
        }

        private static boolean isSum(Operation operation) {
            return operation.operator() == Operator.ADD || operation.operator() == Operator.SUBTRACT;
        }
    }

    /** Divisions inside of a formula give an exact result. */
    private static final class NothingLost extends Calculation {
        /** Enough to tell a number from one that fits into a receiver. */
        private static final int PLACES = 200;

        NothingLost(Step step) {
            super(step);
        }

        @Override
        Optional<BigDecimal> result(Expression expression) {
            if (!(expression instanceof Operation last && last.operator() == Operator.DIVIDE)) {
                return exact(expression).map(result -> result.cutTo(PLACES));
            }
            // The last division of all keeps its places. What it loses goes into no other operation.
            Optional<BigDecimal> quotient = new Calculation(step).value(expression);
            return exact(expression).flatMap(result -> quotient.map(cut -> result.cutTo(cut.scale())));
        }

        private Optional<Fraction> exact(Expression expression) {
            return switch (expression) {
                case Negation negation -> exactRightSide(negation.operand()).map(Fraction::negated);
                case Operation operation -> {
                    Optional<Fraction> left = exact(operation.left());
                    Optional<Fraction> right = exactRightSide(operation.right());
                    yield left.isEmpty() || right.isEmpty()
                            ? Optional.empty()
                            : apply(operation.operator(), left.get(), right.get());
                }
                case Expression number -> value(number).map(Fraction::of);
            };
        }

        private Optional<Fraction> exactRightSide(Expression expression) {
            return expression instanceof NumericLiteral ? rightSide(expression).map(Fraction::of) : exact(expression);
        }

        private static Optional<Fraction> apply(Operator operator, Fraction a, Fraction b) {
            return switch (operator) {
                case ADD -> Optional.of(a.plus(b));
                case SUBTRACT -> Optional.of(a.plus(b.negated()));
                case MULTIPLY -> Optional.of(a.times(b));
                case DIVIDE -> a.dividedBy(b);
            };
        }
    }

    /** For statements with a number that the compiler has worked out only. */
    private static final class ZerosWithoutPlaces extends Calculation {
        ZerosWithoutPlaces(Step step) {
            super(step);
        }

        @Override
        BigDecimal first(NumericLiteral literal) {
            return withoutPlaces(super.first(literal));
        }

        @Override
        BigDecimal behindOperator(NumericLiteral literal) {
            return withoutPlaces(super.behindOperator(literal));
        }

        private static BigDecimal withoutPlaces(BigDecimal number) {
            return number.signum() == 0 ? BigDecimal.ZERO : number;
        }
    }

    private static final class LiteralsAsWritten extends Calculation {
        LiteralsAsWritten(Step step) {
            super(step);
        }

        @Override
        BigDecimal behindOperator(NumericLiteral literal) {
            return Numbers.read(Field.of(literal));
        }
    }

    private static final class ReadThroughShortcut extends Calculation {
        ReadThroughShortcut(Step step) {
            super(step);
        }

        @Override
        BigDecimal read(Field field) {
            boolean small = Arithmetic.hasShortcut((NumericType) field.type());
            return step.statement() instanceof Compute && small ? whole(field) : super.read(field);
        }
    }

    private static final class AllOrNone extends Calculation {
        AllOrNone(Step step) {
            super(step);
        }

        @Override
        void finish() {
            if (sizeError() && hasPhrases()) {
                for (Receiver receiver : receivers(step.statement())) {
                    DataReference name = receiver.item();
                    state.set(name, step.before().bytes(name));
                }
            }
        }
    }

    private static final class ShortcutInSpiteOfPhrase extends Calculation {
        ShortcutInSpiteOfPhrase(Step step) {
            super(step);
        }

        @Override
        boolean takesShortcut(Update statement, Receiver receiver) {
            return isForShortcut(statement, receiver);
        }
    }

    /** Reads bytes that are not digits in another way, in numbers that are long or in those that are not. */
    private static final class OtherDigits extends Calculation {
        /** From here on GnuCOBOL reads a number in another way. */
        private static final int LONG_NUMBER = 20;

        private final boolean inLongNumbers;
        /** Otherwise every byte counts as its distance from the character 0, also those in front. */
        private final boolean asZeros;

        OtherDigits(Step step, boolean inLongNumbers, boolean asZeros) {
            super(step);
            this.inLongNumbers = inLongNumbers;
            this.asZeros = asZeros;
        }

        @Override
        BigDecimal read(Field field) {
            byte[] stored = field.bytes();
            BigDecimal number = super.read(field);
            boolean signed = Bytes.isSigned(field);
            byte[] digits = signed ? Bytes.withoutSign(stored) : stored;
            if (signed && Bytes.canBeNoDigit(Bytes.last(stored))) {
                digits[digits.length - 1] = '0';
            }
            // What has a lower half of zero is skipped in front.
            int start = 0;
            while (start < digits.length - 1 && (digits[start] & 0x0F) == 0) {
                start++;
            }
            boolean isLong = digits.length - start >= LONG_NUMBER;
            if (Bytes.ascii(digits).matches("[0-9]*") || isLong != inLongNumbers) {
                return number;
            }
            BigInteger value = BigInteger.ZERO;
            for (byte b : digits) {
                int digit = Bytes.isDigit(b) || !asZeros ? b - '0' : 0;
                value = value.multiply(BigInteger.TEN).add(BigInteger.valueOf(digit));
            }
            boolean negative = signed && Bytes.isNegativeDigit(Bytes.last(stored));
            return new BigDecimal(negative ? value.negate() : value, number.scale());
        }
    }

    /** Without the rule, a binary zero in front would count as its distance from the character 0, as other bytes do. */
    private static final class ZeroInFrontAsOtherBytes extends Calculation {
        ZeroInFrontAsOtherBytes(Step step) {
            super(step);
        }

        @Override
        BigDecimal read(Field field) {
            byte[] stored = field.bytes();
            BigDecimal number = super.read(field);
            if (stored.length == 0 || stored[0] != 0) {
                return number;
            }
            boolean signed = Bytes.isSigned(field);
            byte[] digits = signed ? Bytes.withoutSign(stored) : stored;
            if (signed && Bytes.canBeNoDigit(Bytes.last(stored))) {
                digits[digits.length - 1] = '0';
            }
            BigInteger value = BigInteger.ZERO;
            for (byte b : digits) {
                value = value.multiply(BigInteger.TEN).add(BigInteger.valueOf(b - '0'));
            }
            boolean negative = signed && Bytes.isNegativeDigit(Bytes.last(stored));
            return new BigDecimal(negative ? value.negate() : value, number.scale());
        }
    }

    private static final class ShortcutReadsAsOthersDo extends Calculation {
        ShortcutReadsAsOthersDo(Step step) {
            super(step);
        }

        @Override
        BigDecimal whole(Field field) {
            return read(field);
        }
    }
}
