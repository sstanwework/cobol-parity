package cobolparity.ir;

import java.util.Objects;
import java.util.Optional;

/**
 * {@code (start:length)} behind a reference. The part is always text.
 *
 * @param start the first character, counted from 1
 * @param length how many characters; empty for all to the end of the item
 */
public record ReferenceModification(Index start, Optional<Index> length) {
    public ReferenceModification {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(length, "length");
    }
}
