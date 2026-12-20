package cobolparity.ir;

import java.util.List;

/**
 * {@code VARYING} with its {@code AFTER} phrases. Each level is a loop inside of the one before it.
 *
 * @param testAfter whether the conditions are tested after each pass, and not before it
 * @param levels the one of VARYING, then those of AFTER, at least one
 */
public record Varying(boolean testAfter, List<Level> levels) implements Loop {
    public Varying {
        levels = List.copyOf(levels);
    }
}
