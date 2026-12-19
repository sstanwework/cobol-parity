package cobolparity.oracle.generator;

import cobolparity.oracle.generator.Calculation.Listing;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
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
 * calculate with once an item has 20 digits, and keeps such items out of calculations.
 */
final class Limits {
    private static final int LONGEST_READABLE = 19;
    /** GnuCOBOL's compiler works out operations on literals, and is right up to this number of digits. */
    private static final int CONSTANT_DIGITS = 18;
    private static final int MAX_REGISTERS = 31;

    private final Map<String, Picture> numbers = new HashMap<>();
    /** The numeric items that can hold such a byte. */
    private final Set<String> withText = new HashSet<>();
    /** The long items that take part in a calculation somewhere. */
    private final Set<String> calculated = new HashSet<>();
    /** Where each numeric item is moved to. */
    private final Map<String, Set<String>> moves = new HashMap<>();

    void add(SourceItem item) {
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

    /** Whether the program stays in the subset with this MOVE. If so, the MOVE counts from now on. */
    boolean allowMove(Term sender, List<String> receivers) {
        List<String> targets = receivers.stream().filter(numbers::containsKey).toList();
        Set<String> reached = new HashSet<>();
        for (String target : targets) {
            boolean textArrives = switch (sender) {
                case Term.Text text -> numbers.get(target).scale() == 0 && refused(lastOf(text.value(), target));
                case Term.Item item -> withText.contains(item.name());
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
            case Calculation.Computed computed -> allows(computed.formula());
            // With a remainder there are two numbers, and neither is worked out beforehand.
            case Listing listing -> listing.remainder().isPresent() || allows(formula(listing));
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

    private static boolean allows(Formula formula) {
        try {
            constant(formula);
        } catch (TooLongException e) {
            return false;
        }
        return registers(formula) <= MAX_REGISTERS;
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
