package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Draws passages from a few families, each of which makes some rules matter. Passages are written as text without
 * columns, with names for items that the program has or gets.
 */
abstract class PassageWriter {
    /** Hands out the items of the program. */
    interface Stock {
        /**
         * An item with the picture of {@code wanted}. A new one gets its value as well, if it has one.
         *
         * @param others names of items that will not do
         * @param fresh whether only a new one will do
         * @return nothing if the program has no room for another item
         */
        Optional<SourceItem> item(SourceItem wanted, Set<String> others, boolean fresh);

        /**
         * Records of a passage's own, with new names: the same name in the description gets the same new one. The
         * program gets them if it takes the passage, and no other statement uses them.
         *
         * @return each name of the description with its new one, or nothing if the program has no room for them
         */
        Optional<Map<String, String>> records(List<SourceItem> records);
    }

    /** The program has no room for another item. */
    static final class NoRoom extends RuntimeException {
        private static final long serialVersionUID = 1;
    }

    final Choices choices;
    private final NumberChoices literals;
    private final Stock stock;
    /** The families that are still to come before one of them comes again. */
    private final List<Supplier<String>> left = new ArrayList<>();
    /** The family of the passage that was written last. */
    private Supplier<String> drawn;
    /** The items of the passage that is being written. */
    private final Set<String> used = new HashSet<>();
    /** Whether the passage that was written last has records of its own. */
    private boolean hasRecords;

    PassageWriter(Choices choices, NumberChoices literals, Stock stock) {
        this.choices = choices;
        this.literals = literals;
        this.stock = stock;
    }

    /** Each of them writes a passage. One that is here twice is drawn twice as often. */
    abstract List<Supplier<String>> families();

    /**
     * A passage, or nothing if there is no room for its items. Its family stays among those still to come until the
     * program takes the passage, so a long one that did not fit gets its turn later.
     */
    final Optional<String> passage() {
        if (left.isEmpty()) {
            left.addAll(families());
        }
        drawn = left.get(choices.below(left.size()));
        return written(drawn);
    }

    /** The program takes the passage that was written last by {@link #passage}. */
    final void taken() {
        left.remove(drawn);
    }

    final Optional<String> written(Supplier<String> family) {
        used.clear();
        hasRecords = false;
        try {
            return Optional.of(family.get());
        } catch (NoRoom e) {
            return Optional.empty();
        }
    }

    /**
     * Whether the passage that was written last has records of its own. Its statements use nothing else, and stay in
     * the subset by the way they are written.
     */
    final boolean hasRecords() {
        return hasRecords;
    }

    // Building blocks

    final String item(String picture) {
        return item("01 X PIC " + picture + ".", false).name();
    }

    /** An item that no other statement has changed so far. */
    final String fresh(String picture, String value) {
        return item("01 X PIC " + picture + " VALUE " + value + ".", true).name();
    }

    final SourceItem item(String description, boolean fresh) {
        SourceItem item = stock.item(SourceReader.item(description), used, fresh).orElseThrow(NoRoom::new);
        used.add(item.name());
        return item;
    }

    /**
     * Records of the passage's own, as they are described, with new names.
     *
     * @return each name of the description with its new one
     */
    final Map<String, String> records(String description) {
        hasRecords = true;
        return stock.records(SourceReader.records(description)).orElseThrow(NoRoom::new);
    }

    static String lines(String... lines) {
        return String.join(" ", lines);
    }

    final String oneOf(String... texts) {
        return choices.pick(List.of(texts));
    }

    /** The line, or nothing. */
    final String maybe(String line) {
        return choices.oneIn(2) ? line : "";
    }

    static String quoted(String text) {
        return "\"" + text + "\"";
    }

    final String letter() {
        return quoted(letters(1));
    }

    final String letters(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(choices.pick("ABCDEFGHIJKLMNOPQRSTUVWXYZ"));
        }
        return text.toString();
    }

    /** An IF that shows whether the condition is true. */
    final String shown(String condition) {
        return lines(
                "IF", condition, "DISPLAY", letter(), choices.oneIn(3) ? "ELSE DISPLAY " + letter() : "", "END-IF");
    }

    final String digits(int count) {
        return literals.digits(count);
    }

    /** Digits and other bytes, at least one of each, with a digit at the end. */
    final String badDigits(int count) {
        StringBuilder text = new StringBuilder(digits(count));
        for (int i = choices.between(1, 2); i > 0; i--) {
            text.setCharAt(choices.below(count - 1), choices.pick(" ABCQRXYp"));
        }
        return text.toString();
    }
}
