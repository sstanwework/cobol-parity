package cobolparity.oracle.generator;

import java.util.Optional;

/**
 * What stands behind EVALUATE, WHEN and ALSO. The subjects and the objects have the same forms, but not every one is
 * allowed in every place.
 */
public sealed interface Selection {

    /** Matches every subject. */
    record Any() implements Selection {}

    record Truth(boolean value) implements Selection {}

    record Whole(SourceCondition condition) implements Selection {}

    /**
     * A value, or a range of them.
     *
     * @param thru {@code THRU} or {@code THROUGH}, which is written if there is a higher end
     */
    record Values(boolean negated, Formula low, Optional<Formula> high, String thru) implements Selection {
        static Values single(Formula value) {
            return new Values(false, value, Optional.empty(), "THRU");
        }
    }
}
