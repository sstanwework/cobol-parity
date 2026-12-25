package cobolparity.oracle.generator;

import cobolparity.oracle.generator.Calculation.Listing;
import cobolparity.oracle.generator.ConditionReader.Compared;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The limits of the subset that one statement alone does not show. Like everything in the generator they are
 * written out here and not taken from the front end.
 *
 * <p>An instance belongs to one program. It knows which numeric items can hold a byte that GnuCOBOL refuses to
 * calculate with once an item has 20 digits, and keeps such items out of calculations and of comparisons that read
 * their number.
 */
final class Limits {
    private static final int LONGEST_READABLE = 19;
    /** GnuCOBOL's compiler works out operations on literals, and is right up to this number of digits. */
    private static final int CONSTANT_DIGITS = 18;
    private static final Formula ZERO = new Formula.Value(new Term.Figurative("ZERO"));
    private static final int MAX_REGISTERS = 31;
    /** The same for one side of a comparison. */
    private static final int MAX_REGISTERS_COMPARED = 30;

    private final Map<String, Picture> numbers = new HashMap<>();
    /** The item that a condition name belongs to. */
    private final Map<String, String> itemsOfNames = new HashMap<>();
    private final Map<String, SourceConditionName> names = new HashMap<>();
    /** The numeric items that can hold such a byte. */
    private final Set<String> withText = new HashSet<>();
    /** The long items whose number is read somewhere. */
    private final Set<String> calculated = new HashSet<>();
    /** Where each numeric item is moved to. */
    private final Map<String, Set<String>> moves = new HashMap<>();
    /** Where each item and each other reference lies. */
    private final Map<String, Place> places = new HashMap<>();

    /**
     * Where a reference lies, and what it is.
     *
     * @param record the name of the record, or of the item at level 01 or 77
     * @param offset where its first byte lies in the record, from 0
     * @param length how many bytes it takes
     * @param itemLength the length of the item, which a part can be longer than
     * @param group whether it is a group, which a MOVE does not convert
     * @param variableLength whether it is a part whose length comes from an item
     * @param longest for a part whose start is a literal and whose length comes from an item, the bytes from the
     *     start to the end of the item: GnuCOBOL's compiler takes that as the most the part can have. Otherwise -1.
     */
    record Place(String record, int offset, int length, int itemLength, boolean group, boolean variableLength,
            int longest) {
        boolean overlaps(Place other) {
            return record.equals(other.record) && length > 0 && other.length > 0
                    && offset < other.offset + other.length && other.offset < offset + length;
        }
    }

    /**
     * A reference to something in a record, or to a part. A number in a record can hold any bytes, because group moves,
     * parts and redefinitions write into the record without a look at them, and so can an item that a part belongs to.
     */
    void add(SourceItem reference, Place place) {
        places.put(reference.name(), place);
        add(reference);
        if (numbers.containsKey(reference.name())) {
            withText.add(reference.name());
        }
        if (numbers.containsKey(place.record())) {
            withText.add(place.record());
        }
    }

    void add(SourceItem item) {
        int length = item.picture().length();
        places.putIfAbsent(item.name(), new Place(item.name(), 0, length, length, false, false, -1));
        for (SourceConditionName name : item.conditionNames()) {
            itemsOfNames.put(name.name(), item.name());
            names.put(name.name(), name);
        }
        Picture picture = item.picture();
        if (picture.text()) {
            return;
        }
        numbers.put(item.name(), picture);
        if (item.value().orElse(null) instanceof Term.Text text) {
            String value = text.value();
            if (refused(value.substring(0, Math.min(value.length(), picture.length())))) {
                withText.add(item.name());
            }
        }
    }

    /** A letter, a point or anything else whose last four bits are not a digit. */
    private static boolean refused(String text) {
        return text.chars().anyMatch(c -> c % 16 > 9);
    }

    /** Whether the program stays in the subset with these statements. If so, they count from now on. */
    boolean allow(List<SourceStatement> statements) {
        List<Boolean> answers = new ArrayList<>();
        Statements.visit(statements, statement -> answers.add(switch (statement) {
            case SourceStatement.Move move -> allowMove(move.sender(), move.receivers());
            // Spaces and zeros: the lower half of each byte is a digit, so no number gets a byte it cannot read.
            case SourceStatement.Initialize initialize -> true;
            case SourceStatement.Arithmetic arithmetic ->
                allows(arithmetic.calculation()) && allowCalculation(CalculationGenerator.itemsRead(arithmetic));
            case SourceStatement.If choice -> allowCondition(choice.condition());
            case SourceStatement.Evaluate evaluate -> allow(evaluate);
            case SourceStatement.Set set -> set.settings().stream()
                    .allMatch(setting -> setting.names().stream().allMatch(name -> allowSet(name, setting.value())));
            case SourceStatement.Perform perform -> allow(perform.loop());
            case SourceStatement.InlinePerform perform -> allow(perform.loop());
            case SourceStatement.GoTo jump -> true;
            case SourceStatement.Exit exit -> true;
            case SourceStatement.Display display -> true;
            case SourceStatement.Continue nothing -> true;
            case SourceStatement.Stop stop -> true;
        }));
        return !answers.contains(false);
    }

    /** VARYING moves to an item and adds to it. */
    private boolean allow(SourceLoop loop) {
        boolean allowed = loop.conditions().stream().allMatch(this::allowCondition);
        if (loop instanceof SourceLoop.Varying varying) {
            for (SourceLoop.Level level : varying.levels()) {
                List<String> added = new ArrayList<>(List.of(level.item()));
                if (level.by() instanceof Term.Item by) {
                    added.add(by.name());
                }
                allowed = allowed && allowMove(level.from(), List.of(level.item())) && allowCalculation(added);
            }
        }
        return allowed;
    }

    private boolean allowSet(String name, boolean value) {
        SourceConditionName moved = names.get(name);
        return (value ? Optional.of(moved.values().getFirst().low()) : moved.whenFalse())
                .filter(term -> allowMove(term, List.of(itemsOfNames.get(name))))
                .isPresent();
    }

    private boolean allow(SourceStatement.Evaluate evaluate) {
        List<Compared> compared = new ArrayList<>();
        List<Selection> conditions = new ArrayList<>(evaluate.subjects());
        for (SourceStatement.When when : evaluate.whens()) {
            for (List<Selection> objects : when.alternatives()) {
                conditions.addAll(objects);
                for (int i = 0; i < objects.size(); i++) {
                    if (evaluate.subjects().get(i) instanceof Selection.Values subject
                            && objects.get(i) instanceof Selection.Values object) {
                        compared.addAll(compared(subject.low(), object));
                    }
                }
            }
        }
        return allowCompared(compared)
                && conditions.stream().allMatch(one ->
                        !(one instanceof Selection.Whole whole) || allowCondition(whole.condition()));
    }

    /** Whether the program stays in the subset with this MOVE. If so, the MOVE counts from now on. */
    boolean allowMove(Term sender, List<String> receivers) {
        for (String receiver : receivers) {
            Place to = places.get(receiver);
            boolean allowed = switch (sender) {
                // GnuCOBOL's result depends on the order in which it moves the digits.
                case Term.Item item -> !(numbers.containsKey(item.name()) || numbers.containsKey(receiver))
                        || !places.get(item.name()).overlaps(to) || isSame(item.name(), receiver);
                // GnuCOBOL moves the rest of a long part from memory behind the literal.
                case Term.Text text -> to.length() <= to.itemLength();
                case Term.Number number -> to.length() <= to.itemLength();
                case Term.Figurative constant -> true;
            };
            if (!allowed) {
                return false;
            }
        }
        List<String> targets = receivers.stream().filter(numbers::containsKey).toList();
        Set<String> reached = new HashSet<>();
        for (String target : targets) {
            boolean textArrives = switch (sender) {
                case Term.Text text -> numbers.get(target).scale() == 0 && refused(lastOf(text.value(), target));
                // A group is moved as it is, without a look at its bytes.
                case Term.Item item -> withText.contains(item.name()) || places.get(item.name()).group();
                case Term.Number number -> false;
                case Term.Figurative constant -> false;
            };
            if (textArrives) {
                reach(target, reached);
            }
        }
        if (reached.stream().anyMatch(calculated::contains)) {
            return false;
        }
        withText.addAll(reached);
        if (sender instanceof Term.Item item && numbers.containsKey(item.name())) {
            moves.computeIfAbsent(item.name(), name -> new HashSet<>()).addAll(targets);
        }
        return true;
    }

    /** Two numbers in the same bytes with the same picture: the engine copies nothing, as GnuCOBOL does. */
    private boolean isSame(String one, String other) {
        Place first = places.get(one);
        Place second = places.get(other);
        return numbers.containsKey(one) && numbers.containsKey(other) && first.record().equals(second.record())
                && first.offset() == second.offset() && numbers.get(one).sameTypeAs(numbers.get(other));
    }

    /** The characters of a text that a whole number keeps. */
    private String lastOf(String text, String number) {
        return text.substring(Math.max(0, text.length() - numbers.get(number).length()));
    }

    /** Adds an item and every item that gets its bytes, directly or through others, in whatever order. */
    private void reach(String item, Set<String> reached) {
        Deque<String> open = new ArrayDeque<>(List.of(item));
        while (!open.isEmpty()) {
            String next = open.pop();
            if (reached.add(next)) {
                open.addAll(moves.getOrDefault(next, Set.of()));
            }
        }
    }

    /** What an EVALUATE compares for one object. The lower end of a range stands in front of the subject. */
    static List<Compared> compared(Formula subject, Selection.Values object) {
        return object.high()
                .map(high -> List.of(new Compared(object.low(), subject), new Compared(subject, high)))
                .orElse(List.of(new Compared(subject, object.low())));
    }

    /** Whether the program stays in the subset with this condition. If so, it counts from now on. */
    boolean allowCondition(SourceCondition condition) {
        Optional<ConditionReader.Found> read = ConditionReader.read(condition);
        if (read.isEmpty()) {
            return false;
        }
        ConditionReader.Found found = read.get();
        List<Compared> compared = new ArrayList<>(found.compared());
        for (Formula side : found.signs()) {
            compared.add(new Compared(side, ZERO));
        }
        for (String name : found.names()) {
            Formula item = new Formula.Value(new Term.Item(itemsOfNames.get(name)));
            for (SourceConditionName.Range range : names.get(name).values()) {
                compared.add(new Compared(item, new Formula.Value(range.low())));
                range.high().ifPresent(high -> compared.add(new Compared(item, new Formula.Value(high))));
            }
        }
        return found.classes().stream().allMatch(side -> side instanceof Formula.Value(Term.Item item))
                && found.ignored().stream().noneMatch(side -> kind(side) == Kind.NOT_ALLOWED)
                && allowCompared(compared);
    }

    /** Whether the program stays in the subset with these comparisons. If so, they count from now on. */
    boolean allowCompared(List<Compared> compared) {
        List<String> read = new ArrayList<>();
        for (Compared pair : compared) {
            Kind left = kind(pair.left());
            Kind right = kind(pair.right());
            if (isVariablePart(pair.left()) && isNumericLiteral(pair.right())
                    || isVariablePart(pair.right()) && isNumericLiteral(pair.left())) {
                // GnuCOBOL compares them in another way than with a part of fixed length, and the front end refuses it.
                return false;
            }
            if (isLongerThanThePart(pair.right(), pair.left()) || isLongerThanThePart(pair.left(), pair.right())) {
                // GnuCOBOL's compiler settles = and NOT = with it, and the front end refuses that.
                return false;
            }
            boolean literals = left.literal && right.literal;
            boolean calculated = left == Kind.CALCULATED || right == Kind.CALCULATED;
            boolean text = left.text || right.text;
            if (left == Kind.NOT_ALLOWED || right == Kind.NOT_ALLOWED || literals || calculated && text
                    || left == Kind.NUMBER && isSmallestLong(pair.right())) {
                return false;
            }
            if (!text && !comparesBytes(pair)) {
                read.addAll(itemsIn(pair.left()));
                read.addAll(itemsIn(pair.right()));
            }
        }
        return allowCalculation(read);
    }

    private boolean isVariablePart(Formula side) {
        return side instanceof Formula.Value(Term.Item(String name)) && places.get(name).variableLength();
    }

    /**
     * Whether a text, without its spaces at the end, is longer than the compiler takes a part to be at most. The part
     * can reach behind its item when the program runs all the same. Parentheses keep the compiler from settling the
     * comparison in an IF, but not in an EVALUATE, so they do not count here.
     */
    private boolean isLongerThanThePart(Formula text, Formula part) {
        return withoutParentheses(part) instanceof Formula.Value(Term.Item(String name))
                && places.get(name).longest() >= 0
                && withoutParentheses(text) instanceof Formula.Value(Term.Text literal)
                && literal.value().replaceFirst(" +$", "").length() > places.get(name).longest();
    }

    private static Formula withoutParentheses(Formula side) {
        return side instanceof Formula.Grouped grouped ? withoutParentheses(grouped.inner()) : side;
    }

    private boolean isNumericLiteral(Formula side) {
        return kind(side) == Kind.NUMBER_LITERAL && !(side instanceof Formula.Value(Term.Figurative constant));
    }

    /**
     * Whether it is the smallest number of 64 bits. With that behind an item, GnuCOBOL generates C code that the C
     * compiler warns about. It does not for a short item, but other numbers are too long for those as well.
     */
    private static boolean isSmallestLong(Formula side) {
        return switch (side) {
            case Formula.Value(Term.Number number) ->
                new BigDecimal(number.written()).equals(BigDecimal.valueOf(Long.MIN_VALUE));
            case Formula.Grouped grouped -> isSmallestLong(grouped.inner());
            case Formula.Signed signed when signed.sign() == '+' -> isSmallestLong(signed.operand());
            default -> false;
        };
    }

    /** Whether both sides are items that look the same and have no sign. Then no number is read. */
    private boolean comparesBytes(Compared pair) {
        return pair.left() instanceof Formula.Value(Term.Item(String left))
                && pair.right() instanceof Formula.Value(Term.Item(String right))
                && !numbers.get(left).signed()
                && numbers.get(left).sameTypeAs(numbers.get(right));
    }

    /** What stands on one side of a comparison. */
    private enum Kind {
        NUMBER(false, false),
        TEXT(false, true),
        NUMBER_LITERAL(true, false),
        TEXT_LITERAL(true, true),
        CALCULATED(false, false),
        NOT_ALLOWED(false, false);

        private final boolean literal;
        private final boolean text;

        Kind(boolean literal, boolean text) {
            this.literal = literal;
            this.text = text;
        }
    }

    private Kind kind(Formula side) {
        return switch (side) {
            case Formula.Value(Term.Item(String name)) -> numbers.containsKey(name) ? Kind.NUMBER : Kind.TEXT;
            case Formula.Value(Term.Figurative constant) ->
                constant.isSpace() ? Kind.TEXT_LITERAL : Kind.NUMBER_LITERAL;
            case Formula.Value(Term.Text text) -> Kind.TEXT_LITERAL;
            case Formula.Value(Term.Number number) -> Kind.NUMBER_LITERAL;
            case Formula.Grouped grouped -> kind(grouped.inner());
            case Formula.Signed signed when signed.sign() == '+' -> kind(signed.operand());
            default -> {
                if (!allows(side, MAX_REGISTERS_COMPARED)) {
                    yield Kind.NOT_ALLOWED;
                }
                yield isFolded(side) ? Kind.NUMBER_LITERAL : Kind.CALCULATED;
            }
        };
    }

    /** Whether the compiler makes a literal of a formula, be it one that it does not go on calculating with. */
    private static boolean isFolded(Formula formula) {
        return formula instanceof Formula.Operation operation
                && constant(operation.left()).isPresent()
                && constant(operation.right()).isPresent()
                && constant(operation.operator(), constant(operation.left()).get(), constant(operation.right()).get())
                        .isPresent();
    }

    /** The items of a formula. An alphanumeric one can only be all there is. */
    private static List<String> itemsIn(Formula formula) {
        if (formula instanceof Formula.Value value) {
            return value.term() instanceof Term.Item item ? List.of(item.name()) : List.of();
        }
        return formula.parts().stream().flatMap(part -> itemsIn(part).stream()).toList();
    }

    /** Whether these items can be calculated with. If so, they count as such from now on. */
    boolean allowCalculation(Collection<String> items) {
        List<String> longOnes =
                items.stream().filter(item -> numbers.get(item).length() > LONGEST_READABLE).toList();
        if (longOnes.stream().anyMatch(withText::contains)) {
            return false;
        }
        calculated.addAll(longOnes);
        return true;
    }

    /** Whether GnuCOBOL can work out a calculation, and gets its constants right. */
    static boolean allows(Calculation calculation) {
        return switch (calculation) {
            case Calculation.Computed computed -> allows(computed.formula(), MAX_REGISTERS);
            // With a remainder there are two numbers, and neither is worked out beforehand.
            case Listing listing -> listing.remainder().isPresent() || allows(formula(listing), MAX_REGISTERS);
        };
    }

    /** What a listing works out, apart from receivers that are operands as well. */
    private static Formula formula(Listing listing) {
        if (listing.link().equals("FROM") && listing.other().isPresent()) {
            // One after the other.
            Formula difference = new Formula.Value(listing.other().get());
            for (Term operand : listing.operands()) {
                difference = new Formula.Operation('-', difference, new Formula.Value(operand));
            }
            return difference;
        }
        Formula operands = new Formula.Value(listing.operands().getFirst());
        for (Term operand : listing.operands().subList(1, listing.operands().size())) {
            operands = new Formula.Operation('+', operands, new Formula.Value(operand));
        }
        if (listing.other().isEmpty()) {
            return operands;
        }
        Formula other = new Formula.Value(listing.other().get());
        return switch (listing.link()) {
            case "TO" -> new Formula.Operation('+', other, operands);
            case "INTO" -> new Formula.Operation('/', other, operands);
            default -> new Formula.Operation(listing.verb().equals("DIVIDE") ? '/' : '*', operands, other);
        };
    }

    private static boolean allows(Formula formula, int maxRegisters) {
        try {
            constant(formula);
        } catch (TooLongException e) {
            return false;
        }
        return registers(formula) <= maxRegisters;
    }

    /** How many numbers have to be kept at the same time while a formula is worked out. */
    private static int registers(Formula formula) {
        return switch (formula) {
            case Formula.Value value -> 1;
            case Formula.Grouped grouped -> registers(grouped.inner());
            // A minus sign is a subtraction from zero, and a plus sign is nothing.
            case Formula.Signed signed ->
                    signed.sign() == '+' ? registers(signed.operand()) : 1 + registers(signed.operand());
            case Formula.Operation operation ->
                    Math.max(registers(operation.left()), 1 + registers(operation.right()));
        };
    }

    private static final class TooLongException extends RuntimeException {
        private static final long serialVersionUID = 1;
    }

    /** The number that the compiler makes of a formula, if it makes one that it goes on calculating with. */
    private static Optional<BigDecimal> constant(Formula formula) {
        return switch (formula) {
            case Formula.Value value -> value.term() instanceof Term.Number number
                    ? Optional.of(new BigDecimal(number.written()))
                    : Optional.empty();
            case Formula.Grouped grouped -> constant(grouped.inner());
            case Formula.Signed signed -> {
                Optional<BigDecimal> operand = constant(signed.operand());
                yield signed.sign() == '+' ? operand : Optional.empty();
            }
            case Formula.Operation operation -> {
                Optional<BigDecimal> left = constant(operation.left());
                Optional<BigDecimal> right = constant(operation.right());
                yield left.isEmpty() || right.isEmpty()
                        ? Optional.empty()
                        : constant(operation.operator(), left.get(), right.get())
                                // It does not if the number has fewer digits than decimal places, like .05.
                                .filter(result -> result.precision() >= result.scale());
            }
        };
    }

    private static Optional<BigDecimal> constant(char operator, BigDecimal left, BigDecimal right) {
        checked(left);
        checked(right);
        int scale = Math.max(left.scale(), right.scale());
        return switch (operator) {
            case '+' -> Optional.of(shortened(checked(left.setScale(scale)).add(checked(right.setScale(scale)))));
            case '-' -> Optional.of(shortened(checked(left.setScale(scale)).subtract(checked(right.setScale(scale)))));
            case '*' -> Optional.of(shortened(left.multiply(right)));
            default -> {
                if (right.signum() == 0 || left.signum() == 0 && scale > 0) {
                    yield Optional.empty();
                }
                // The result has the decimal places of the dividend, or there is none.
                BigInteger moved = left.unscaledValue().multiply(BigInteger.TEN.pow(right.scale()));
                BigInteger[] quotient = checked(new BigDecimal(moved)).unscaledValue()
                        .divideAndRemainder(right.unscaledValue());
                yield quotient[1].signum() != 0
                        ? Optional.empty()
                        : Optional.of(shortened(new BigDecimal(quotient[0], left.scale())));
            }
        };
    }

    private static BigDecimal checked(BigDecimal number) {
        if (number.unscaledValue().abs().toString().length() > CONSTANT_DIGITS) {
            throw new TooLongException();
        }
        return number;
    }

    /** Without zeros at the end of the decimal places. A zero keeps all of its places. */
    private static BigDecimal shortened(BigDecimal number) {
        checked(number);
        BigDecimal shorter = number;
        while (shorter.signum() != 0 && shorter.scale() > 0
                && shorter.unscaledValue().mod(BigInteger.TEN).signum() == 0) {
            shorter = shorter.setScale(shorter.scale() - 1);
        }
        return shorter;
    }
}
