package cobolparity.oracle.fuzz;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A reference as a program writes it, taken apart: {@code X OF G(I + 1 2)(3:L)} is the name {@code X}, the
 * qualifier {@code OF G}, the subscripts {@code I + 1} and {@code 2}, and the part {@code 3:L}. Subscripts, starts
 * and lengths can name items themselves.
 *
 * @param name the name of the item or condition name
 * @param qualifiers each with the word in front of it, as in {@code OF G}, the innermost first
 * @param subscripts as written, the outermost table first
 * @param part start and length as written, with the colon between them
 */
record Reference(String name, List<String> qualifiers, List<String> subscripts, Optional<String> part) {
    private static final Pattern WORD = Pattern.compile("[0-9A-Za-z][0-9A-Za-z-]*");

    Reference {
        qualifiers = List.copyOf(qualifiers);
        subscripts = List.copyOf(subscripts);
    }

    /** Takes a reference apart. What it cannot take apart stays together as the name. */
    static Reference read(String written) {
        int at = endOfWord(written, 0);
        String name = written.substring(0, at);
        List<String> qualifiers = new ArrayList<>();
        while (written.startsWith(" OF ", at) || written.startsWith(" IN ", at)) {
            int end = endOfWord(written, at + 4);
            qualifiers.add(written.substring(at + 1, end));
            at = end;
        }
        List<String> subscripts = List.of();
        Optional<String> part = Optional.empty();
        for (int round = 0; round < 2 && at < written.length() && written.charAt(at) == '('; round++) {
            int end = closing(written, at);
            if (end < 0) {
                return whole(written);
            }
            String inside = written.substring(at + 1, end);
            if (hasColon(inside)) {
                part = Optional.of(inside);
            } else if (round == 0) {
                subscripts = subscripts(inside);
            } else {
                return whole(written);
            }
            at = end + 1;
        }
        return at == written.length() ? new Reference(name, qualifiers, subscripts, part) : whole(written);
    }

    private static Reference whole(String written) {
        return new Reference(written, List.of(), List.of(), Optional.empty());
    }

    private static int endOfWord(String written, int from) {
        int at = from;
        while (at < written.length() && written.charAt(at) != ' ' && written.charAt(at) != '(') {
            at++;
        }
        return at;
    }

    /** Where the parenthesis that opens at {@code open} closes, or -1. */
    private static int closing(String written, int open) {
        int depth = 0;
        for (int i = open; i < written.length(); i++) {
            depth += written.charAt(i) == '(' ? 1 : written.charAt(i) == ')' ? -1 : 0;
            if (depth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static boolean hasColon(String inside) {
        int depth = 0;
        for (char c : inside.toCharArray()) {
            depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            if (c == ':' && depth == 0) {
                return true;
            }
        }
        return false;
    }

    /** The subscripts between the parentheses. A sign with spaces around it joins the words on both sides. */
    private static List<String> subscripts(String inside) {
        List<String> words = new ArrayList<>();
        int depth = 0;
        StringBuilder current = new StringBuilder();
        for (char c : inside.toCharArray()) {
            depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            if (c == ' ' && depth == 0) {
                if (!current.isEmpty()) {
                    words.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (!current.isEmpty()) {
            words.add(current.toString());
        }
        List<String> subscripts = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            boolean sign = (word.equals("+") || word.equals("-")) && !subscripts.isEmpty() && i + 1 < words.size();
            if (sign) {
                subscripts.set(subscripts.size() - 1, subscripts.getLast() + " " + word + " " + words.get(++i));
            } else {
                subscripts.add(word);
            }
        }
        return subscripts;
    }

    String written() {
        StringBuilder written = new StringBuilder(name);
        qualifiers.forEach(qualifier -> written.append(' ').append(qualifier));
        if (!subscripts.isEmpty()) {
            written.append('(').append(String.join(" ", subscripts)).append(')');
        }
        part.ifPresent(inside -> written.append('(').append(inside).append(')'));
        return written.toString();
    }

    /** The names of the qualifiers, without OF and IN. */
    List<String> qualifierNames() {
        return qualifiers.stream().map(qualifier -> qualifier.substring(3)).toList();
    }

    Reference withQualifiers(List<String> qualifiers) {
        return new Reference(name, qualifiers, subscripts, part);
    }

    Reference withSubscripts(List<String> subscripts) {
        return new Reference(name, qualifiers, subscripts, part);
    }

    /**
     * Whether a reference can name one of the items or condition names, also in a subscript or part. Each of them is
     * written with every group around it as a qualifier, as {@link ItemTree#qualifiedNames} writes it, and a
     * reference can name it if it has its name, and qualifiers among those groups in their order. So {@code B OF C}
     * cannot name an item {@code B} at level 01. A reference that cannot be taken apart mentions every name that is a
     * word in it.
     */
    static boolean mentions(String written, List<String> names) {
        return mentions(read(written), names.stream().map(Reference::read).toList());
    }

    private static boolean mentions(Reference reference, List<Reference> gone) {
        if (reference.name().contains(" ") || reference.name().contains("(")) {
            Matcher word = WORD.matcher(reference.name());
            while (word.find()) {
                String found = word.group();
                if (gone.stream().anyMatch(name -> name.name().equalsIgnoreCase(found))) {
                    return true;
                }
            }
            return false;
        }
        for (Reference name : gone) {
            if (name.name().equalsIgnoreCase(reference.name())
                    && among(reference.qualifierNames(), name.qualifierNames())) {
                return true;
            }
        }
        // A literal never has the name of an item: a name has a letter in it.
        return reference.inside().stream().anyMatch(expression -> mentions(read(operand(expression)), gone));
    }

    /** The subscripts, then start and length, as written. A length that is left out is empty. */
    private List<String> inside() {
        List<String> inside = new ArrayList<>(subscripts);
        part.ifPresent(both -> {
            int colon = colon(both);
            inside.add(both.substring(0, colon));
            inside.add(both.substring(Math.min(colon + 1, both.length())));
        });
        return inside;
    }

    /**
     * How much stands between the parentheses of a reference: each subscript, start and length, one more for an item
     * there, with what stands between its own parentheses, and one for a literal that one of them adds or subtracts.
     */
    static int termsInside(String written) {
        int terms = 0;
        for (String expression : read(written).inside()) {
            String operand = operand(expression);
            if (!expression.isEmpty()) {
                terms += 1 + (operand.length() < expression.length() ? 1 : 0);
            }
            if (isItem(operand)) {
                terms += 1 + termsInside(operand);
            }
        }
        return terms;
    }

    private static boolean isItem(String operand) {
        return operand.chars().anyMatch(Character::isLetter);
    }

    /**
     * The reference with less between its parentheses, each in another way: without its part, with a part without its
     * length, with 1 in the place of a subscript, start or length that is not a literal, and without the literal that
     * one of them adds or subtracts.
     */
    static List<String> plainer(String written) {
        Reference reference = read(written);
        List<String> plainer = new ArrayList<>();
        if (reference.part().isEmpty() && reference.subscripts().isEmpty()) {
            return plainer;
        }
        reference.part().ifPresent(both -> {
            plainer.add(new Reference(reference.name(), reference.qualifiers(), reference.subscripts(), Optional.empty())
                    .written());
            int colon = colon(both);
            if (colon + 1 < both.length()) {
                plainer.add(reference.withPart(both.substring(0, colon + 1)).written());
            }
        });
        List<String> inside = reference.inside();
        for (int i = 0; i < inside.size(); i++) {
            String expression = inside.get(i);
            String operand = operand(expression);
            if (isItem(operand)) {
                plainer.add(reference.withInside(i, "1").written());
            }
            if (operand.length() < expression.length()) {
                plainer.add(reference.withInside(i, operand).written());
            }
        }
        return plainer;
    }

    private Reference withPart(String inside) {
        return new Reference(name, qualifiers, subscripts, Optional.of(inside));
    }

    /** The reference with another subscript, start or length, counted as {@link #inside} lists them. */
    private Reference withInside(int index, String expression) {
        if (index < subscripts.size()) {
            List<String> others = new ArrayList<>(subscripts);
            others.set(index, expression);
            return withSubscripts(others);
        }
        List<String> both = inside().subList(subscripts.size(), subscripts.size() + 2);
        return index == subscripts.size()
                ? withPart(expression + ":" + both.get(1))
                : withPart(both.get(0) + ":" + expression);
    }

    /** Whether each qualifier is one of the groups, each one further out than the one before. */
    private static boolean among(List<String> qualifiers, List<String> groups) {
        int at = 0;
        for (String qualifier : qualifiers) {
            while (at < groups.size() && !groups.get(at).equalsIgnoreCase(qualifier)) {
                at++;
            }
            if (at == groups.size()) {
                return false;
            }
            at++;
        }
        return true;
    }

    /** Where the colon between start and length is. */
    private static int colon(String part) {
        int depth = 0;
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            if (c == ':' && depth == 0) {
                return i;
            }
        }
        return part.length();
    }

    /** A subscript, start or length without the literal that it adds or subtracts. */
    private static String operand(String expression) {
        int depth = 0;
        for (int i = 0; i < expression.length(); i++) {
            char c = expression.charAt(i);
            depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            if (depth == 0 && (expression.startsWith(" + ", i) || expression.startsWith(" - ", i))) {
                return expression.substring(0, i);
            }
        }
        return expression;
    }

    /** The reference with each name changed, also in its qualifiers, subscripts and part. */
    static String renamed(String written, UnaryOperator<String> rename) {
        return WORD.matcher(written).replaceAll(word -> Matcher.quoteReplacement(rename.apply(word.group())));
    }
}
