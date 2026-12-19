package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Compute;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DivideWithRemainder;
import cobolparity.ir.Expression;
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
import cobolparity.runtime.Arithmetic;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the rules about arithmetic while a program runs. A rule counts when something would come out differently
 * without it: {@code result-cut}, for example, when rounding would give another digit.
 */
final class ArithmeticRules implements RunObserver {
    /** From here on GnuCOBOL reads a number in another way. */
    private static final int LONG_NUMBER = 20;

    private final Set<Rule> rules;
    /** The statements that stand in no phrase. Two statements can be equal, so this is about identity. */
    private final Set<Statement> outermost = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<String, Field> items = new HashMap<>();

    // About the statement that is being calculated
    private ArithmeticStatement statement;
    /** What a single operand held before the first receiver got its result. */
    private Optional<byte[]> operandAtFirst = Optional.empty();
    /** What the first receiver would hold if the statement had no phrase and took the shortcut. */
    private Optional<byte[]> throughShortcut = Optional.empty();
    /** Every number that was read for the statement, in order. */
    private final List<BigDecimal> numbersRead = new ArrayList<>();
    /** The same, but literals have only the decimal places that they are written with. */
    private final List<BigDecimal> numbersWritten = new ArrayList<>();
    /** The receiver as it was before it got its result. */
    private Optional<Field> receiverBefore = Optional.empty();
    private boolean divided;
    private boolean lastQuotientCut;
    private boolean earlierQuotientCut;
    private boolean quotientTooLarge;
    private int receiversStored;
    private int receiversKept;
    private Optional<BigDecimal> result = Optional.empty();

    ArithmeticRules(Program program, Set<Rule> rules) {
        this.rules = rules;
        outermost.addAll(program.statements());
    }

    private void addIf(boolean found, Rule rule) {
        if (found) {
            rules.add(rule);
        }
    }

    @Override
    public void started(DataItem item, Field field) {
        items.put(item.name(), field);
    }

    // Before a statement

    @Override
    public void beforeStatement(Statement next) {
        boolean nested = !outermost.contains(next);
        addIf(nested && next instanceof StopRun, Rule.SIZE_ERROR_STOP_RUN);
        if (!(next instanceof ArithmeticStatement arithmetic)) {
            return;
        }
        statement = arithmetic;
        operandAtFirst = Optional.empty();
        throughShortcut = Optional.empty();
        numbersRead.clear();
        numbersWritten.clear();
        divided = false;
        lastQuotientCut = false;
        earlierQuotientCut = false;
        quotientTooLarge = false;
        receiversStored = 0;
        receiversKept = 0;
        addIf(nested && hasPhrases(), Rule.SIZE_ERROR_NESTED);
        switch (arithmetic) {
            case Update update -> {
                rules.add(Rule.RECEIVER_AS_OPERAND);
                if (update.operand() instanceof DataReference item) {
                    operandAtFirst = Optional.of(items.get(item.name()).bytes());
                }
                if (hasPhrases()) {
                    throughShortcut = throughShortcut(update);
                }
            }
            case Compute compute -> addIf(needsOrder(compute.expression()), Rule.COMPUTE_ORDER);
            case DivideWithRemainder divide -> {}
        }
    }

    private boolean hasPhrases() {
        return !statement.phrases().equals(SizeErrorPhrases.NONE);
    }

    private Optional<byte[]> throughShortcut(Update update) {
        Receiver receiver = update.receivers().getFirst();
        Optional<Field> operand = switch (update.operand()) {
            case NumericLiteral literal -> Optional.of(Field.of(literal))
                    .filter(field -> Arithmetic.hasShortcut(Numbers.read(field)));
            case DataReference item -> Optional.of(copy(items.get(item.name())))
                    .filter(field -> Arithmetic.hasShortcut((NumericType) field.type()));
            case Negation negation -> Optional.empty();
            case Operation operation -> Optional.empty();
        };
        if (operand.isEmpty() || receiver.rounded()) {
            return Optional.empty();
        }
        Field copy = copy(items.get(receiver.item().name()));
        switch (update.operator()) {
            case ADD -> Arithmetic.addWhole(copy, operand.get());
            case SUBTRACT -> Arithmetic.subtractWhole(copy, operand.get());
            case MULTIPLY, DIVIDE -> {
                return Optional.empty();
            }
        }
        return Optional.of(copy.bytes());
    }

    /** Whether a product or quotient stands behind a plus or minus, where going from left to right is wrong. */
    private static boolean needsOrder(Expression expression) {
        Expression left = expression;
        while (left instanceof Operation operation) {
            if (isSum(operation) && operation.right() instanceof Operation right && !isSum(right)
                    || needsOrder(operation.right())) {
                return true;
            }
            left = operation.left();
        }
        return left instanceof Negation negation && needsOrder(negation.operand());
    }

    private static boolean isSum(Operation operation) {
        return operation.operator() == Operator.ADD || operation.operator() == Operator.SUBTRACT;
    }

    // Reading

    @Override
    public void beforeRead(Field field) {
        BigDecimal number = Numbers.read(copy(field));
        numbersRead.add(number);
        numbersWritten.add(number);
        byte[] digits = Bytes.withoutSign(field);
        addIf(Bytes.isSigned(field) && Bytes.canBeNoDigit(Bytes.last(field.bytes())), Rule.OPERAND_SIGN_REPAIR);
        if (Bytes.ascii(digits).matches("[0-9]*")) {
            return;
        }
        // What has a lower half of zero is skipped in front.
        int start = 0;
        while (start < digits.length - 1 && (digits[start] & 0x0F) == 0) {
            start++;
        }
        byte[] counted = Arrays.copyOfRange(digits, start, digits.length);
        boolean longNumber = counted.length >= LONG_NUMBER && !Bytes.ascii(counted).matches("[0-9]*");
        rules.add(longNumber ? Rule.OPERAND_BAD_BYTES_LONG : Rule.OPERAND_BAD_BYTES);
        addIf(statement instanceof Compute
                        && Arithmetic.hasShortcut((NumericType) field.type())
                        && readThroughShortcut(field).compareTo(Numbers.read(copy(field))) != 0,
                Rule.COMPUTE_BAD_BYTES);
    }

    @Override
    public void literalRead(NumericLiteral literal, BigDecimal number) {
        numbersRead.set(numbersRead.size() - 1, number);
    }

    private static BigDecimal readThroughShortcut(Field field) {
        byte[] zeros = "00000000000".getBytes(StandardCharsets.US_ASCII);
        Field sum = new Field(zeros, 0, new NumericType(zeros.length, 0, true));
        Arithmetic.addWhole(sum, copy(field));
        return Numbers.read(sum);
    }

    /** A field of its own with the same bytes, for trying something without changing the program's storage. */
    private static Field copy(Field field) {
        return new Field(field.bytes(), 0, field.type());
    }

    @Override
    public void beforeShortcut(Operator operator, Receiver receiver, Field field, Field operand) {
        addIf(!Bytes.ascii(Bytes.withoutSign(operand)).matches("[0-9]*"), Rule.OPERAND_BAD_BYTES_SHORTCUT);
        BigDecimal number = readThroughShortcut(operand);
        addIf(operator == Operator.SUBTRACT && number.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) == 0,
                Rule.SUBTRACT_LOWEST_INTEGER);
        if (number.signum() == 0) {
            Field calculated = copy(field);
            Arithmetic.store(Optional.of(Numbers.read(copy(field))), calculated, false, false);
            addIf(!Arrays.equals(calculated.bytes(), field.bytes()), Rule.ADD_ZERO);
        }
    }

    // Calculating and storing

    @Override
    public void divided(BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient) {
        addIf(quotient.isEmpty(), Rule.DIVISION_BY_ZERO);
        divided = true;
        earlierQuotientCut |= lastQuotientCut;
        lastQuotientCut = quotient.isPresent() && quotient.get().multiply(divisor).compareTo(dividend) != 0;
    }

    /** An expression worked out again from these numbers, with some places fewer in every quotient. */
    private static Optional<BigDecimal> again(Expression expression, Iterator<BigDecimal> numbers, int fewer) {
        return switch (expression) {
            case NumericLiteral literal -> Optional.of(numbers.next());
            case DataReference item -> Optional.of(numbers.next());
            case Negation negation -> again(negation.operand(), numbers, fewer).map(BigDecimal::negate);
            case Operation operation -> {
                Optional<BigDecimal> left = again(operation.left(), numbers, fewer);
                Optional<BigDecimal> right = again(operation.right(), numbers, fewer);
                if (left.isEmpty() || right.isEmpty()) {
                    yield Optional.empty();
                }
                BigDecimal a = left.get();
                BigDecimal b = right.get();
                yield switch (operation.operator()) {
                    case ADD -> Optional.of(a.add(b));
                    case SUBTRACT -> Optional.of(a.subtract(b));
                    case MULTIPLY -> Optional.of(a.multiply(b));
                    case DIVIDE -> Arithmetic.divide(a, b)
                            .map(exact -> exact.setScale(Math.max(0, exact.scale() - fewer), RoundingMode.DOWN));
                };
            }
        };
    }

    @Override
    public void beforeStore(Receiver receiver, Field field, Optional<BigDecimal> result) {
        this.result = result;
        receiverBefore = Optional.of(copy(field));
    }

    @Override
    public void afterStore(Receiver receiver, Field field, boolean sizeError) {
        throughShortcut.ifPresent(other ->
                addIf(!Arrays.equals(other, field.bytes()), Rule.SIZE_ERROR_WITHOUT_SHORTCUT));
        throughShortcut = Optional.empty();
        if (result.isEmpty()) {
            return;
        }
        if (divided && statement instanceof Compute compute) {
            Optional<BigDecimal> lessExact = again(compute.expression(), numbersRead.iterator(), 1);
            addIf(!Arrays.equals(stored(lessExact, receiver), field.bytes()), Rule.DIVISION_PLACES);
            Optional<BigDecimal> asWritten = again(compute.expression(), numbersWritten.iterator(), 0);
            addIf(!Arrays.equals(stored(asWritten, receiver), field.bytes()), Rule.LITERAL_KEEPS_PLACES);
        }
        NumericType type = (NumericType) field.type();
        BigDecimal cut = result.get().setScale(type.scale(), RoundingMode.DOWN);
        BigDecimal rounded = result.get().setScale(type.scale(), RoundingMode.HALF_UP);
        boolean roundingShows = cut.compareTo(rounded) != 0;
        addIf(roundingShows, receiver.rounded() ? Rule.RESULT_ROUNDED : Rule.RESULT_CUT);
        if (statement instanceof DivideWithRemainder divide) {
            if (receiver == divide.quotient()) {
                addIf(roundingShows && receiver.rounded(), Rule.REMAINDER_OF_ROUNDED);
                quotientTooLarge = sizeError;
            } else {
                addIf(result.get().signum() != 0, Rule.REMAINDER);
                addIf(quotientTooLarge, Rule.REMAINDER_OF_TOO_LARGE);
            }
        }
        if (sizeError && hasPhrases()) {
            rules.add(Rule.SIZE_ERROR_KEEPS_BYTES);
            receiversKept++;
            return;
        }
        receiversStored++;
        addIf(sizeError, Rule.RESULT_TOO_LARGE);
        if ((receiver.rounded() ? rounded : cut).signum() < 0) {
            byte[] stored = field.bytes();
            addIf(!type.signed(), Rule.RESULT_UNSIGNED);
            addIf(Bytes.isZero(stored, 0, stored.length - 1) && Bytes.last(stored) == 'p', Rule.RESULT_NEGATIVE_ZERO);
        }
    }

    /** What the receiver would hold if it had got this result. */
    private byte[] stored(Optional<BigDecimal> other, Receiver receiver) {
        Field field = copy(receiverBefore.orElseThrow());
        Arithmetic.store(other, field, receiver.rounded(), hasPhrases());
        return field.bytes();
    }

    @Override
    public void calculated(ArithmeticStatement done, boolean sizeError) {
        SizeErrorPhrases phrases = done.phrases();
        addIf(!(sizeError ? phrases.onSizeError() : phrases.notOnSizeError()).isEmpty(), Rule.SIZE_ERROR_PHRASES);
        addIf(receiversStored > 0 && receiversKept > 0, Rule.SIZE_ERROR_SEVERAL_RECEIVERS);
        switch (done) {
            case Update update when update.operand() instanceof DataReference item -> {
                // The last receiver changes it too late.
                boolean changedEarly = update.receivers().subList(0, update.receivers().size() - 1).stream()
                        .anyMatch(receiver -> receiver.item().equals(item));
                boolean changed = !Arrays.equals(operandAtFirst.orElseThrow(), items.get(item.name()).bytes());
                addIf(changedEarly && changed, Rule.OPERAND_READ_AGAIN);
            }
            case Compute compute -> {
                // The division at the top comes last, and what it loses goes into no other operation.
                boolean endsWithDivision =
                        compute.expression() instanceof Operation top && top.operator() == Operator.DIVIDE;
                addIf(result.isPresent() && (earlierQuotientCut || lastQuotientCut && !endsWithDivision),
                        Rule.COMPUTE_PRECISION);
                addIf(result.isEmpty() && !endsWithDivision, Rule.COMPUTE_SIZE_ERROR);
            }
            case ArithmeticStatement other -> {}
        }
    }
}
