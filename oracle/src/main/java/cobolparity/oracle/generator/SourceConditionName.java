package cobolparity.oracle.generator;

import java.util.List;
import java.util.Optional;

/**
 * A level 88 entry.
 *
 * @param values at least one
 * @param whenFalse the value that SET ... TO FALSE moves
 * @param looks the layout of its tokens, in order. Tokens past the end of the list are plain
 */
public record SourceConditionName(
        String name, List<Range> values, Optional<Term> whenFalse, Wording wording, List<Look> looks) {

    /** A value, or all values between two. */
    public record Range(Term low, Optional<Term> high) {}

    /**
     * @param values {@code VALUE} or {@code VALUES}, with or without {@code IS} or {@code ARE}
     * @param thru {@code THRU} or {@code THROUGH}
     * @param whenFalse {@code FALSE}, with or without {@code WHEN SET TO} and {@code IS}
     */
    public record Wording(String values, String thru, String whenFalse) {
        public static final Wording PLAIN = new Wording("VALUE", "THRU", "FALSE");
    }

    public SourceConditionName {
        values = List.copyOf(values);
        looks = List.copyOf(looks);
        if (values.isEmpty()) {
            throw new IllegalArgumentException("a condition name needs a value");
        }
    }

    /** The same condition name, written another way, such as with the subscripts of its item. */
    public SourceConditionName named(String name) {
        return new SourceConditionName(name, values, whenFalse, wording, looks);
    }

    public SourceConditionName withValues(List<Range> values) {
        return new SourceConditionName(name, values, whenFalse, wording, looks);
    }

    public SourceConditionName withLooks(List<Look> looks) {
        return new SourceConditionName(name, values, whenFalse, wording, looks);
    }
}
