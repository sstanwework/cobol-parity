package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Display;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.Stop;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Makes a program of the supported subset from a seed. Every program is meant to be accepted by the front
 * end and by GnuCOBOL. The rules for that are written out here and not taken from the front end, so a
 * mistake on either side shows.
 */
public final class ProgramGenerator {
    /**
     * Changes whenever the same seed and size give another program than before. A test pins the hashes of a
     * few programs, and they are updated together with this number.
     */
    public static final int VERSION = 5;

    /** The size used when none is given. */
    public static final int DEFAULT_SIZE = 60;

    private static final int MAX_DIGITS = NumberChoices.MAX_DIGITS;
    private static final int MAX_LITERAL = 8191;
    private static final int MAX_NAME = 63;
    /** How deep statements in SIZE ERROR phrases can be nested. */
    private static final int MAX_DEPTH = 100;

    private static final String DIGITS = "0123456789";
    private static final String SPECIAL = "+-.,/ \"'()<>=;:*$&%#@!?{}[]|~^_`\\";
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    /** Characters that mean something in the last byte of a number, after its point, or when displayed. */
    private static final String MEANINGFUL = "0123456789pqrstuvwxyPQY+-,./B ";

    private static final List<String> STEMS =
            List.of("WS-AMOUNT", "TOTAL", "CUSTOMER-NAME", "X", "F", "REC", "OLD-BALANCE", "K9", "LINE-TEXT");
    /** Words GnuCOBOL knows but does not reserve. */
    private static final List<String> FREE_WORDS = List.of("CONSOLE", "PRINTER", "MAX");

    private final Choices choices;
    private final int size;
    private final String programName;
    private final Layout layout;
    private final NumberChoices literals;
    private final Limits limits = new Limits();
    private final List<SourceItem> items = new ArrayList<>();
    /** Those of the items that are numeric. */
    private final List<SourceItem> numbers = new ArrayList<>();
    private final CalculationGenerator calculations;
    private final Set<String> names = new HashSet<>();
    /** The item a statement used last. Using it again makes statements depend on each other. */
    private SourceItem recent;
    /** How many more statements the program can get, counting those in SIZE ERROR phrases. */
    private int remaining;

    private ProgramGenerator(long seed, int size) {
        this.choices = new Choices(seed);
        this.size = size;
        this.programName = "GENERATED-" + Long.toUnsignedString(seed);
        this.layout = new Layout(choices.split());
        this.literals = new NumberChoices(choices);
        this.calculations = new CalculationGenerator(choices, literals, limits, numbers);
    }

    /**
     * @param seed any number
     * @param size the largest number of statements. The number of items grows with it
     */
    public static SourceProgram generate(long seed, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size " + size);
        }
        return new ProgramGenerator(seed, size).program();
    }

    private SourceProgram program() {
        int itemCount = choices.oneIn(25) ? 0 : choices.between(1, 2 + size / 3);
        for (int i = 0; i < itemCount; i++) {
            SourceItem item = item(i);
            items.add(item);
            limits.add(item);
            if (!item.picture().text()) {
                numbers.add(item);
            }
        }
        List<SourceStatement> statements = new ArrayList<>();
        remaining = choices.between(1, size);
        while (remaining > 0) {
            statements.add(statement(0, 0));
        }
        if (!items.isEmpty() && choices.oneIn(3)) {
            for (SourceItem item : items) {
                statements.add(display(List.of(new Term.Item(item.name())), "", 0));
            }
        }
        if (!choices.oneIn(4)) {
            statements.add(stop(0));
        }
        return new SourceProgram(
                programName,
                choices.pick(List.of(EmptyData.values())),
                items,
                statements,
                layout.looks(16),
                layout.looks(3),
                layout.wholeLines());
    }

    // Items

    private SourceItem item(int index) {
        Picture picture = picture();
        Optional<Term> value = choices.oneIn(5) ? Optional.empty() : Optional.of(value(picture));
        SourceItem.Wording wording = new SourceItem.Wording(
                choices.oneIn(3) ? choices.below(6) : 0,
                choices.pick(List.of("PIC", "PIC", "PIC", "PICTURE", "PIC IS", "PICTURE IS")),
                choices.pick(List.of("VALUE", "VALUE", "VALUE IS")),
                choices.pick(List.of("", "", "", "DISPLAY", "USAGE DISPLAY", "USAGE IS DISPLAY")));
        String level = choices.pick(List.of("01", "01", "1", "77"));
        return new SourceItem(level, name(index), picture, value, List.of(), wording, layout.looks(12));
    }

    private String name(int index) {
        String name = switch (choices.below(12)) {
            case 0 -> index + "-ITEM";
            case 1 -> index + "E" + index;
            case 2 -> "A--" + index;
            case 3 -> choices.pick(FREE_WORDS);
            case 4 -> programName;
            case 5 -> longName(index);
            default -> choices.pick(STEMS) + "-" + index;
        };
        return names.add(name) ? name : unusedName(index);
    }

    private String unusedName(int index) {
        String name = "ITEM-" + index;
        names.add(name);
        return name;
    }

    private static String longName(int index) {
        String end = "-" + index;
        return "LONGEST-NAME-".repeat(5).substring(0, MAX_NAME - end.length() - 1) + "X" + end;
    }

    private Picture picture() {
        // An equal picture sends a MOVE down a path of its own.
        if (!items.isEmpty() && choices.oneIn(5)) {
            return choices.pick(items).picture();
        }
        Picture.Form form = choices.oneIn(2) ? Picture.Form.COUNTED : choices.pick(Picture.FORMS);
        if (choices.oneIn(3)) {
            int length = switch (choices.below(30)) {
                case 0 -> choices.between(1000, 5000);
                case 1, 2, 3 -> choices.between(11, 200);
                default -> choices.between(1, 10);
            };
            return new Picture(true, length, 0, false, false, form);
        }
        int digits = switch (choices.below(16)) {
            case 0 -> MAX_DIGITS;
            case 1, 2 -> choices.between(10, MAX_DIGITS);
            // Adding an item of nine digits works differently from adding one of ten.
            case 3 -> choices.between(9, 10);
            default -> choices.between(1, 8);
        };
        int scale = choices.oneIn(2) ? 0 : choices.between(1, digits);
        boolean idlePoint = scale == 0 && choices.oneIn(6);
        return new Picture(false, digits - scale, scale, !choices.oneIn(3), idlePoint, form);
    }

    // Literals and figurative constants

    /** A VALUE that GnuCOBOL compiles for an item with this picture. */
    private Term value(Picture picture) {
        int kind = choices.below(10);
        if (kind == 0) {
            return figurative(picture.text());
        }
        if (kind < (picture.text() ? 8 : 3)) {
            return valueText(picture.length());
        }
        if (picture.signed() && kind < 6) {
            return new Term.Text(storedNumber(picture.length()), '"');
        }
        return literals.near(picture, picture.text() || picture.signed(), !picture.text());
    }

    /**
     * A text for an item. GnuCOBOL writes a text of one repeated character past the end of an item that is
     * shorter, so such a text is cut to fit.
     */
    private Term.Text valueText(int length) {
        Term.Text text = text(length);
        String value = text.value();
        if (value.length() > length && value.chars().distinct().count() == 1) {
            return new Term.Text(value.substring(0, length), text.quote());
        }
        return text;
    }

    private Term.Figurative figurative(boolean spaceAllowed) {
        boolean space = spaceAllowed && choices.oneIn(2);
        return new Term.Figurative(
                choices.pick(space ? List.of("SPACE", "SPACES") : List.of("ZERO", "ZEROS", "ZEROES")));
    }

    /** A literal whose length has something to do with {@code near}, the length of the item it is for. */
    private Term.Text text(int near) {
        int length = switch (choices.below(200)) {
            case 0 -> MAX_LITERAL;
            case 1, 2, 3 -> choices.between(200, 1000);
            default -> switch (choices.below(8)) {
                case 0 -> 0;
                case 1 -> Math.min(near, 100);
                case 2 -> Math.min(near, 100) + choices.between(1, 4);
                case 3 -> choices.between(30, 130);
                default -> choices.between(1, 12);
            };
        };
        String content = switch (choices.below(11)) {
            case 0 -> literals.digits(length);
            case 1 -> " ".repeat(length);
            case 2 -> String.valueOf(choices.pick(choices.oneIn(2) ? "0 9-A" : MEANINGFUL)).repeat(length);
            case 3, 4 -> spelledNumber();
            case 5 -> characters(length, DIGITS + DIGITS + MEANINGFUL);
            case 6 -> characters(length, LETTERS + "        ");
            case 7 -> words(length);
            case 8, 9 -> storedNumber(Math.clamp(near, 1, MAX_DIGITS));
            default -> characters(length, LETTERS + DIGITS + SPECIAL);
        };
        return new Term.Text(content, choices.oneIn(3) ? '\'' : '"');
    }

    private String characters(int length, String from) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append(choices.pick(from));
        }
        return text.toString();
    }

    /** Short words with long gaps, so that a line often breaks inside a gap. */
    private String words(int length) {
        StringBuilder text = new StringBuilder();
        while (text.length() < length) {
            text.append(characters(choices.between(1, 5), LETTERS)).repeat(' ', choices.between(1, 15));
        }
        return text.substring(0, length);
    }

    /** What a negative item holds in storage, or what it would hold if some bytes were no digits. */
    private String storedNumber(int length) {
        String from = choices.pick(List.of("0", "0 ", DIGITS + " ", DIGITS + MEANINGFUL, MEANINGFUL));
        return characters(length - 1, from) + choices.pick("pppqrstuvwxy");
    }

    /** A number as a person would write it into a text, sometimes with a mistake in it. */
    private String spelledNumber() {
        StringBuilder text = new StringBuilder(" ".repeat(choices.below(3)));
        text.append(choices.pick(List.of("", "", "+", "-", "-"))).append(literals.digits(choices.below(6)));
        if (choices.oneIn(2)) {
            text.append('.').append(literals.digits(choices.below(4)));
        }
        text.repeat(' ', choices.below(3));
        if (!text.isEmpty() && choices.oneIn(3)) {
            text.insert(choices.below(text.length() + 1), choices.pick(" ,,.-+A0"));
        }
        return text.toString();
    }

    // Statements

    /**
     * @param depth how many SIZE ERROR phrases the statement stands in
     * @param chain how many more statements are to be nested in each other from here on, if there is room
     */
    private SourceStatement statement(int depth, int chain) {
        remaining--;
        int kind = choices.below(100);
        if (items.isEmpty() || chain == 0 && kind < 28) {
            return display(depth);
        }
        // In a phrase that may not run, it does less harm.
        if (chain == 0 && choices.oneIn(depth == 0 ? 150 : 20)) {
            return stop(depth);
        }
        if (!numbers.isEmpty() && (chain > 0 || kind < 64)) {
            return arithmetic(depth, chain);
        }
        return move(depth);
    }

    /** Inside a phrase there is no period. */
    private boolean period(int depth) {
        return depth > 0 || !choices.oneIn(6);
    }

    /** An item, often the one used last. */
    private SourceItem anItem() {
        if (recent == null || !choices.oneIn(3)) {
            recent = choices.pick(items);
        }
        return recent;
    }

    private SourceItem aNumber() {
        if (recent == null || recent.picture().text() || !choices.oneIn(3)) {
            recent = choices.pick(numbers);
        }
        return recent;
    }

    private Display display(int depth) {
        List<Term> operands = new ArrayList<>();
        for (int i = choices.oneIn(3) ? choices.between(2, 6) : 1; i > 0; i--) {
            operands.add(switch (items.isEmpty() ? choices.below(2) : choices.below(6)) {
                case 0 -> text(8);
                case 1 -> literals.near(
                        choices.oneIn(2) ? Picture.plainNumber(3, 2, true) : Picture.plainNumber(1, 0, true),
                        true,
                        true);
                default -> new Term.Item(anItem().name());
            });
        }
        String advancing = choices.oneIn(6) ? choices.pick(List.of("NO ADVANCING", "WITH NO ADVANCING")) : "";
        return display(operands, advancing, depth);
    }

    private Display display(List<Term> operands, String advancing, int depth) {
        return new Display(operands, advancing, period(depth), layout.looks(operands.size() + 5));
    }

    private Stop stop(int depth) {
        return new Stop(period(depth), layout.looks(3));
    }

    private SourceStatement move(int depth) {
        SourceItem first = anItem();
        Term sender;
        boolean toTextAllowed = true;
        boolean toNumberAllowed = true;
        switch (choices.below(10)) {
            case 0 -> {
                Term.Figurative constant = figurative(first.picture().text());
                toNumberAllowed = !constant.isSpace();
                sender = constant;
            }
            case 1, 2 -> sender = text(first.picture().length());
            case 3, 4 -> {
                Term.Number number = literals.near(first.picture(), true, !first.picture().text());
                toTextAllowed = !number.hasDecimals();
                sender = number;
            }
            default -> {
                SourceItem from = anItem();
                toTextAllowed = from.picture().scale() == 0;
                sender = new Term.Item(from.name());
            }
        }
        List<String> receivers = new ArrayList<>();
        int wanted = choices.oneIn(4) ? choices.between(2, 5) : 1;
        for (int attempt = 0; attempt < 12 && receivers.size() < wanted; attempt++) {
            SourceItem receiver = attempt == 0 ? first : choices.pick(items);
            if (receiver.picture().text() ? toTextAllowed : toNumberAllowed) {
                receivers.add(receiver.name());
                recent = receiver;
            }
        }
        if (receivers.isEmpty()) {
            // Every item with decimal places can go to itself.
            receivers.add(((Term.Item) sender).name());
        }
        if (!limits.allowMove(sender, receivers)) {
            return display(depth);
        }
        return new Move(sender, receivers, period(depth), layout.looks(receivers.size() + 5));
    }

    private SourceStatement arithmetic(int depth, int chain) {
        Optional<Arithmetic> drawn = calculations.arithmetic(aNumber());
        if (drawn.isEmpty()) {
            return display(depth);
        }
        int links = depth == 0 && choices.oneIn(40) ? choices.between(3, MAX_DEPTH - 1) : chain;
        Arithmetic statement = drawn.get().withPhrases(phrases(depth, links));
        return new Arithmetic(
                statement.calculation(),
                statement.receivers(),
                statement.phrases(),
                choices.oneIn(statement.phrases().isEmpty() ? 6 : 2),
                period(depth),
                layout.looks(tokens(statement)));
    }

    private List<Phrase> phrases(int depth, int chain) {
        List<Phrase> phrases = new ArrayList<>();
        if (depth == MAX_DEPTH || chain == 0 && choices.below(5) < 3) {
            return phrases;
        }
        boolean negated = choices.oneIn(2);
        for (int i = choices.oneIn(3) ? 2 : 1; i > 0 && remaining > 0; i--) {
            List<SourceStatement> statements = new ArrayList<>();
            do {
                statements.add(statement(depth + 1, statements.isEmpty() ? Math.max(0, chain - 1) : 0));
            } while (remaining > 0 && choices.oneIn(3));
            phrases.add(new Phrase(negated, choices.oneIn(2), statements));
            negated = !negated;
        }
        return phrases;
    }

    /** At least as many as the statement has itself, without the statements in its phrases. */
    private static int tokens(Arithmetic statement) {
        int calculation = switch (statement.calculation()) {
            case Calculation.Listing listing -> listing.operands().size() + 5;
            // Each part comes with an operator or with parentheses.
            case Calculation.Computed computed -> 3 * parts(computed.formula());
        };
        return 1 + calculation + 2 * statement.receivers().size() + 4 * statement.phrases().size() + 2;
    }

    private static int parts(Formula formula) {
        return 1 + formula.parts().stream().mapToInt(ProgramGenerator::parts).sum();
    }

    /** Draws looks. Some programs are plain, some have a few odd places, and some are odd throughout. */
    private static final class Layout {
        private final Choices choices;
        /** One token in this many is laid out oddly, or 0 for none. */
        private final int oddOneIn;
        private final Look.Letters letters;

        Layout(Choices choices) {
            this.choices = choices;
            this.oddOneIn = choices.pick(List.of(0, 12, 3));
            this.letters = choices.oneIn(2) ? Look.Letters.UPPER : choices.pick(List.of(Look.Letters.values()));
        }

        List<Look> looks(int count) {
            if (oddOneIn == 0) {
                return List.of();
            }
            List<Look> looks = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                looks.add(choices.oneIn(oddOneIn)
                        ? odd()
                        : new Look(0, 0, choices.oneIn(3), letters, false, 12, false, List.of(), "", ""));
            }
            return looks;
        }

        private Look odd() {
            boolean newLine = choices.oneIn(4);
            return new Look(
                    newLine ? choices.between(8, 72) : 0,
                    choices.oneIn(3) ? choices.between(10, 50) : choices.between(0, 4),
                    choices.oneIn(3),
                    choices.oneIn(3) ? choices.pick(List.of(Look.Letters.values())) : letters,
                    !choices.oneIn(3),
                    continuationColumn(),
                    choices.oneIn(2),
                    newLine && choices.oneIn(3) ? wholeLines() : List.of(),
                    newLine && choices.oneIn(3) ? sequence() : "",
                    newLine && choices.oneIn(3) ? beyond() : "");
        }

        /** Mostly on the left, and now and then so far on the right that only a few characters fit. */
        private int continuationColumn() {
            return switch (choices.below(6)) {
                case 0 -> choices.between(8, 71);
                case 1 -> choices.between(68, 71);
                default -> choices.between(8, 14);
            };
        }

        private String sequence() {
            return choices.oneIn(2)
                    ? String.format(Locale.ROOT, "%06d", choices.below(1_000_000))
                    : printable(choices.between(1, 6));
        }

        private String beyond() {
            return printable(choices.oneIn(15) ? choices.between(440, 600) : choices.between(1, 12));
        }

        private String printable(int length) {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < length; i++) {
                text.append((char) choices.between(' ', '~'));
            }
            return text.toString();
        }

        /** Up to three comment lines and blank lines. */
        List<String> wholeLines() {
            List<String> lines = new ArrayList<>();
            if (oddOneIn == 0) {
                return lines;
            }
            for (int i = choices.below(4); i > 0; i--) {
                lines.add(switch (choices.below(5)) {
                    case 0 -> "";
                    case 1 -> " ".repeat(choices.between(1, 90));
                    case 2 -> sequence();
                    case 3 -> "      " + choices.pick("*/") + printable(choices.between(0, 80));
                    default -> "      * " + printable(choices.between(1, 60));
                });
            }
            return lines;
        }
    }
}
