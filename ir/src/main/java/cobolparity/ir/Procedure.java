package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * A paragraph, or a section with the statements in front of its first paragraph. The paragraphs behind it in the
 * program belong to it, up to the next section.
 *
 * @param name in capitals. Several paragraphs can have the same one
 * @param isSection whether it is a section
 * @param statements in source order, none in an empty paragraph
 * @param line the 1-based source line of its header
 */
public record Procedure(String name, boolean isSection, List<Statement> statements, int line) {
    public Procedure {
        Objects.requireNonNull(name, "name");
        statements = List.copyOf(statements);
    }
}
