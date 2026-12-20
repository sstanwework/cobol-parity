package cobolparity.ir;

import java.util.Objects;

/**
 * {@code PERFORM first [THRU last]}. Runs from the start of {@code first} until the run gets to the end of {@code last}.
 *
 * @param last the same as {@code first} if there is no THRU. It can also stand in front of it
 * @param line the 1-based source line of the verb
 */
public record Perform(ProcedureReference first, ProcedureReference last, Loop loop, int line) {
    public Perform {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(last, "last");
        Objects.requireNonNull(loop, "loop");
    }
}
