package cobolparity.oracle.generator;

import java.util.List;
import java.util.Optional;

/**
 * An item in WORKING-STORAGE, with the items below it.
 *
 * @param level the level number as written
 * @param name as written, {@code FILLER}, or empty for an item without a name
 * @param redefines the name of the item it redefines, which follows the name directly
 * @param pictureClause the picture of an elementary item. A group has none
 * @param value a literal or figurative constant
 * @param occurs the number of occurrences, if it is a table
 * @param items the items one level below it, in source order
 * @param conditionNames the level 88 entries behind it
 * @param wording which of the optional words and orders the description uses
 * @param looks the layout of its tokens, in order. Tokens past the end of the list are plain
 */
public record SourceItem(
        String level,
        String name,
        Optional<String> redefines,
        Optional<Picture> pictureClause,
        Optional<Term> value,
        Optional<Occurs> occurs,
        List<SourceItem> items,
        List<SourceConditionName> conditionNames,
        Wording wording,
        List<Look> looks) {

    /**
     * @param order which of the six orders of PICTURE, VALUE and USAGE is used
     * @param picture {@code PIC} or {@code PICTURE}, with or without {@code IS}
     * @param value {@code VALUE}, with or without {@code IS}
     * @param usage the USAGE clause, or nothing
     */
    public record Wording(int order, String picture, String value, String usage) {
        public static final Wording PLAIN = new Wording(0, "PIC", "VALUE", "");
    }

    /** {@code OCCURS count}, with {@code TIMES} behind it or not. */
    public record Occurs(int count, boolean times) {}

    public SourceItem {
        items = List.copyOf(items);
        conditionNames = List.copyOf(conditionNames);
        looks = List.copyOf(looks);
        if (pictureClause.isPresent() == !items.isEmpty()) {
            throw new IllegalArgumentException("an item needs either a picture or items below it");
        }
    }

    /** An elementary item without REDEFINES and OCCURS. */
    public SourceItem(
            String level,
            String name,
            Picture picture,
            Optional<Term> value,
            List<SourceConditionName> conditionNames,
            Wording wording,
            List<Look> looks) {
        this(level, name, Optional.empty(), Optional.of(picture), value, Optional.empty(), List.of(), conditionNames,
                wording, looks);
    }

    /** The picture of an elementary item. */
    public Picture picture() {
        return pictureClause.orElseThrow(() -> new IllegalStateException(name + " is a group"));
    }

    public boolean isGroup() {
        return pictureClause.isEmpty();
    }

    /** What a reference to the whole item stands for: its picture, or text as long as a group. */
    public Picture referencedAs() {
        return pictureClause.orElseGet(() -> Picture.plainText(size()));
    }

    /** Whether references can name it. */
    public boolean isNamed() {
        return !name.isEmpty() && !name.equalsIgnoreCase("FILLER");
    }

    /** How many bytes one occurrence takes. A redefinition below a group takes none of its own. */
    public int size() {
        if (pictureClause.isPresent()) {
            return pictureClause.get().length();
        }
        return items.stream()
                .filter(item -> item.redefines.isEmpty())
                .mapToInt(item -> item.size() * item.occurs.map(Occurs::count).orElse(1))
                .sum();
    }

    public SourceItem withName(String name) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withRedefines(Optional<String> redefines) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withOccurs(Optional<Occurs> occurs) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withLevel(String level) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withPicture(Picture picture) {
        return new SourceItem(
                level, name, redefines, Optional.of(picture), value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withValue(Optional<Term> value) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withItems(List<SourceItem> items) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withWording(Wording wording) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withLooks(List<Look> looks) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }

    public SourceItem withConditionNames(List<SourceConditionName> conditionNames) {
        return new SourceItem(
                level, name, redefines, pictureClause, value, occurs, items, conditionNames, wording, looks);
    }
}
