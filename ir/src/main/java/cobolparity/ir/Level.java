package cobolparity.ir;

import java.util.Objects;

/**
 * {@code item FROM start BY step UNTIL condition}. GnuCOBOL starts and steps the item in the same way as the two
 * statements do it, so they stand here.
 *
 * @param start the MOVE of the start value
 * @param step the ADD of the step, without ROUNDED and without a SIZE ERROR phrase
 */
public record Level(Move start, Update step, Condition until) {
    public Level {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(step, "step");
        Objects.requireNonNull(until, "until");
    }
}
