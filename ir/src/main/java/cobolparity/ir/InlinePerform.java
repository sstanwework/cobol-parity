package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * {@code PERFORM ... END-PERFORM}.
 *
 * @param statements at least one
 * @param line the 1-based source line of the verb
 */
public record InlinePerform(List<Statement> statements, Loop loop, int line) implements ControlStatement {
    public InlinePerform {
        statements = List.copyOf(statements);
        Objects.requireNonNull(loop, "loop");
    }
}
