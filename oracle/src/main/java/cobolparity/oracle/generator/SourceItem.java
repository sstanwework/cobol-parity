package cobolparity.oracle.generator;

import java.util.List;
import java.util.Optional;

/**
 * An item in WORKING-STORAGE.
 *
 * @param level the level number as written
 * @param value a literal or figurative constant
 * @param conditionNames the level 88 entries behind it
 * @param wording which of the optional words and orders the description uses
 * @param looks the layout of its tokens, in order. Tokens past the end of the list are plain
 */
public record SourceItem(
        String level,
        String name,
        Picture picture,
        Optional<Term> value,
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

    public SourceItem {
        conditionNames = List.copyOf(conditionNames);
        looks = List.copyOf(looks);
    }

    public SourceItem withLooks(List<Look> looks) {
        return new SourceItem(level, name, picture, value, conditionNames, wording, looks);
    }

    public SourceItem withConditionNames(List<SourceConditionName> conditionNames) {
        return new SourceItem(level, name, picture, value, conditionNames, wording, looks);
    }
}
