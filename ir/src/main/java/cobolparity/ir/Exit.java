package cobolparity.ir;

import java.util.Objects;

/**
 * {@code EXIT} with one of the words behind it. {@code EXIT} alone is a {@link Continue}.
 *
 * @param line the 1-based source line of the verb
 */
public record Exit(Part part, int line) implements ControlStatement {
    /** What is left. */
    public enum Part {
        PARAGRAPH,
        SECTION,
        /** The innermost {@link InlinePerform} around the statement, with all its levels. */
        PERFORM,
        /** This pass of it. */
        PERFORM_CYCLE
    }

    public Exit {
        Objects.requireNonNull(part, "part");
    }
}
