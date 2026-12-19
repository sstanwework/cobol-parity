package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operand;
import cobolparity.ir.Program;
import cobolparity.ir.Sender;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.runtime.Field;
import cobolparity.runtime.Move;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Finds the rules that show while a program runs. Call {@link #finished} after the run. */
final class RunRules implements RunObserver {
    /** Text that MOVE reads as a number from its first to its last character. */
    private static final Pattern NUMBER = Pattern.compile(" *[+-]?[0-9 ,]*(\\.[0-9 ,]*)?");

    private static final String KEPT_IN_FRACTION = "0123456789+-,/B";

    private final Set<Rule> rules;
    private final Map<String, Field> items = new HashMap<>();
    /** Items whose last value did not fit. */
    private final Set<String> cut = new HashSet<>();
    /** What the sender of the MOVE, or the displayed operand, held before. */
    private byte[] before;
    /** The statement that runs, or that ran last. */
    private Statement current;
    private boolean lineOpen;

    RunRules(Set<Rule> rules) {
        this.rules = rules;
    }

    private void addIf(boolean found, Rule rule) {
        if (found) {
            rules.add(rule);
        }
    }

    // Statements as a whole

    @Override
    public void beforeStatement(Statement statement) {
        current = statement;
        switch (statement) {
            case Display display -> {
                lineOpen = !display.advancing();
                rules.add(lineOpen ? Rule.OUTPUT_NO_ADVANCING : Rule.OUTPUT_LINE);
            }
            case cobolparity.ir.Move move -> addIf(move.receivers().size() > 1, Rule.MOVE_SEVERAL);
            case ArithmeticStatement arithmetic -> {}
            case StopRun stop -> {}
        }
    }

    void finished(Program program) {
        addIf(lineOpen, Rule.OUTPUT_OPEN_LINE);
        if (!(current instanceof StopRun)) {
            rules.add(Rule.END_NO_STOP_RUN);
            return;
        }
        rules.add(Rule.END_STOP_RUN);
        // Two statements can be equal, so this asks for the very one that ran.
        List<Statement> behindIt = program.statements().stream().dropWhile(other -> other != current).skip(1).toList();
        addIf(!behindIt.isEmpty(), Rule.END_AFTER_STOP_RUN);
    }

    // Start values

    @Override
    public void started(DataItem item, Field field) {
        items.put(item.name(), field);
        noteStoredSign(field);
        if (item.value().isEmpty()) {
            rules.add(Rule.VALUE_NONE);
            return;
        }
        switch (item.value().get()) {
            case AlphanumericLiteral text -> addIf(
                    text.value().length() != item.type().length(),
                    item.type() instanceof NumericType ? Rule.VALUE_TEXT_IN_NUMBER : Rule.VALUE_TEXT);
            case NumericLiteral number -> {
                if (item.type() instanceof NumericType type) {
                    boolean lost = digitsLost(Field.of(number).bytes(), number.digits().length(), number.scale(), type);
                    addIf(lost, Rule.VALUE_NUMBER);
                    addIf(lost && number.sign() == NumericLiteral.Sign.MINUS, Rule.VALUE_SIGN);
                } else {
                    rules.add(Rule.VALUE_NUMBER_IN_TEXT);
                }
            }
            case FigurativeConstant constant ->
                    addIf(item.type() instanceof AlphanumericType, Rule.VALUE_FIGURATIVE);
        }
    }

    private void noteStoredSign(Field field) {
        addIf(isSigned(field) && isNegativeDigit(last(field.bytes())), Rule.STORED_SIGN);
    }

    // MOVE

    @Override
    public void beforeMove(Sender sender, DataReference receiver) {
        before = sender instanceof DataReference item ? items.get(item.name()).bytes() : null;
    }

    @Override
    public void afterMove(Sender sender, DataReference receiver) {
        Field to = items.get(receiver.name());
        noteStoredSign(to);
        boolean valueCut = false;
        switch (sender) {
            case DataReference item -> valueCut = itemMoved(item, receiver, to);
            case AlphanumericLiteral text -> textMoved(text, to);
            case NumericLiteral number -> numberMoved(number, to);
            case FigurativeConstant constant -> rules.add(Rule.MOVE_FIGURATIVE);
        }
        if (valueCut) {
            cut.add(receiver.name());
        } else {
            cut.remove(receiver.name());
        }
    }

    /** Returns whether something of the sender was lost. */
    private boolean itemMoved(DataReference sender, DataReference receiver, Field to) {
        Field from = items.get(sender.name());
        boolean itself = sender.name().equals(receiver.name());
        addIf(itself, Rule.MOVE_TO_ITSELF);
        addIf(cut.contains(sender.name()) && to.type().length() > from.type().length(), Rule.MOVE_CHAIN);
        addIf(!itself && last(before) != last(from.bytes()), Rule.STORED_SIGN_REPAIR);
        if (from.type() instanceof NumericType fromType) {
            if (to.type() instanceof NumericType toType) {
                return numberToNumber(fromType, to, toType);
            }
            boolean negative = fromType.signed() && isNegativeDigit(last(before));
            rules.add(negative ? Rule.MOVE_SIGNED_TO_TEXT : Rule.MOVE_NUMBER_TO_TEXT);
            return to.type().length() < before.length;
        }
        if (to.type() instanceof NumericType) {
            textToNumber(ascii(before), to);
            return false;
        }
        addIf(before.length != to.type().length(), Rule.MOVE_TEXT_TO_TEXT);
        return !ascii(before).stripTrailing().equals(ascii(to.bytes()).stripTrailing());
    }

    private boolean numberToNumber(NumericType from, Field to, NumericType toType) {
        boolean negative = from.signed() && isNegativeDigit(last(before));
        byte[] digits = before.clone();
        if (negative) {
            digits[digits.length - 1] -= 0x40;
        }
        boolean bad = !ascii(digits).matches("[0-9]+");
        if (from.equals(toType)) {
            addIf(bad, Rule.MOVE_EQUAL_PICTURES);
            return false;
        }
        int wholeFrom = from.digits() - from.scale();
        int wholeTo = toType.digits() - toType.scale();
        boolean highLost = !isZero(digits, 0, wholeFrom - wholeTo);
        boolean decimalsLost = !isZero(digits, wholeFrom + toType.scale(), digits.length);
        addIf(highLost && !bad, Rule.MOVE_HIGH_DIGITS_LOST);
        // A cut-off 5 or more is what rounding would show.
        addIf(decimalsLost && !bad && digits[wholeFrom + toType.scale()] >= '5', Rule.MOVE_DECIMALS_CUT);
        byte[] after = to.bytes();
        if (negative && toType.signed()) {
            rules.add(Rule.MOVE_SIGN_ALONG);
            addIf(isZero(after, 0, after.length - 1) && last(after) == 'p' && !isZero(digits, 0, digits.length),
                    Rule.MOVE_NEGATIVE_TO_ZERO);
            addIf(!isNegativeDigit(last(after)), Rule.MOVE_SIGN_BIT);
        }
        addIf(negative && !toType.signed(), Rule.MOVE_SIGN_DROPPED);
        addIf(from.signed() && canBeNoDigit(last(before)), Rule.MOVE_BAD_SIGN);
        for (int i = Math.max(0, wholeFrom - wholeTo); i < Math.min(digits.length, wholeFrom + toType.scale()); i++) {
            boolean signPlace = from.signed() && i == digits.length - 1;
            addIf(!isDigit(digits[i]) && !signPlace, Rule.MOVE_BAD_DIGIT);
        }
        return highLost || decimalsLost;
    }

    private void textToNumber(String text, Field to) {
        boolean readable = NUMBER.matcher(text).matches();
        boolean zero = ascii(to.bytes()).matches("0+");
        boolean hasDigit = text.matches(".*[1-9].*");
        if (readable) {
            addIf(hasDigit, text.matches("[0-9]+") ? Rule.MOVE_DIGITS_IN_TEXT : Rule.MOVE_SPELLED_NUMBER);
        } else {
            addIf(zero && hasDigit, Rule.MOVE_NO_NUMBER);
            addIf(!zero, Rule.MOVE_UNTIL_FULL);
        }
    }

    private void textMoved(AlphanumericLiteral text, Field to) {
        if (!(to.type() instanceof NumericType type)) {
            rules.add(Rule.LITERAL_TEXT_TO_TEXT);
            return;
        }
        if (text.value().isBlank()) {
            rules.add(Rule.LITERAL_BLANK);
            return;
        }
        boolean digitsOnly = text.value().matches("[0-9]+");
        addIf(!digitsOnly, type.scale() == 0 ? Rule.LITERAL_TEXT_TO_WHOLE : Rule.LITERAL_TEXT_TO_DECIMAL);
        Field asItem = new Field(new byte[type.length()], 0, type);
        Move.move(Field.of(text), asItem);
        addIf(!Arrays.equals(asItem.bytes(), to.bytes()), Rule.LITERAL_OR_ITEM);
    }

    private void numberMoved(NumericLiteral number, Field to) {
        if (!(to.type() instanceof NumericType type)) {
            rules.add(Rule.LITERAL_NUMBER_TO_TEXT);
            return;
        }
        rules.add(Rule.LITERAL_NUMBER);
        byte[] after = to.bytes();
        boolean zero = isZero(after, 0, after.length - 1) && (last(after) == '0' || last(after) == 'p');
        addIf(zero && type.signed() && number.sign() == NumericLiteral.Sign.MINUS, Rule.STORED_NEGATIVE_ZERO);
    }

    // DISPLAY

    @Override
    public void beforeDisplay(Operand operand, Field field) {
        before = field.bytes();
    }

    @Override
    public void afterDisplay(Operand operand, Field field, byte[] shown) {
        switch (operand) {
            case AlphanumericLiteral text -> {}
            case NumericLiteral number -> {
                rules.add(Rule.DISPLAY_NUMBER_LITERAL);
                addIf(number.sign() == NumericLiteral.Sign.MINUS && number.digits().matches("0+"),
                        Rule.DISPLAY_NEGATIVE_ZERO);
            }
            case DataReference item -> {
                addIf(last(before) != last(field.bytes()), Rule.STORED_SIGN_REPAIR);
                switch (field.type()) {
                    case AlphanumericType type -> addIf(last(before) == ' ', Rule.DISPLAY_TEXT);
                    case NumericType type -> numberDisplayed(type);
                }
            }
        }
    }

    private void numberDisplayed(NumericType type) {
        rules.add(type.signed() ? Rule.DISPLAY_SIGNED : Rule.DISPLAY_UNSIGNED);
        addIf(type.scale() > 0, Rule.DISPLAY_POINT);
        addIf(type.signed() && canBeNoDigit(last(before)), Rule.DISPLAY_BAD_SIGN);
        int point = type.digits() - type.scale();
        for (int i = 0; i < before.length; i++) {
            boolean signPlace = type.signed() && i == before.length - 1 && before[i] != ' ';
            if (isDigit(before[i]) || signPlace) {
                continue;
            }
            addIf(i < point, Rule.DISPLAY_BAD_BYTE);
            addIf(i >= point && KEPT_IN_FRACTION.indexOf(before[i]) < 0, Rule.DISPLAY_BAD_FRACTION);
        }
        addIf(type.signed() && ascii(before).matches("[^1-9]*[^0-9][^1-9]*p"), Rule.DISPLAY_BAD_ZERO);
    }

    // Bytes

    /** Whether lining up at the decimal point loses a digit that is not zero. */
    private static boolean digitsLost(byte[] bytes, int digits, int scale, NumericType to) {
        byte[] plain = bytes.clone();
        if (isNegativeDigit(last(plain))) {
            plain[digits - 1] -= 0x40;
        }
        int whole = digits - scale;
        return !isZero(plain, 0, whole - (to.digits() - to.scale())) || !isZero(plain, whole + to.scale(), digits);
    }

    /** Whether there is nothing but the digit zero from {@code from} up to {@code to}. */
    private static boolean isZero(byte[] bytes, int from, int to) {
        for (int i = Math.max(0, from); i < Math.min(to, bytes.length); i++) {
            if (bytes[i] != '0') {
                return false;
            }
        }
        return true;
    }

    private static boolean isSigned(Field field) {
        return field.type() instanceof NumericType type && type.signed();
    }

    private static boolean isDigit(byte b) {
        return b >= '0' && b <= '9';
    }

    private static boolean isNegativeDigit(byte b) {
        return b >= 'p' && b <= 'y';
    }

    /** Whether the last byte of a signed item counts as 0 because it can be no digit. */
    private static boolean canBeNoDigit(byte b) {
        return !isDigit(b) && !isNegativeDigit(b) && b != ' ';
    }

    private static byte last(byte[] bytes) {
        return bytes[bytes.length - 1];
    }

    private static String ascii(byte[] bytes) {
        return new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
    }
}
