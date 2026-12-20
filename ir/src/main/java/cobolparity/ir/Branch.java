package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * The statements of a {@link Choice} that run under a condition.
 *
 * @param goesOn whether the run tries the next branches behind the statements, as if the condition had been false.
 *     Otherwise it leaves the {@link Choice}
 */
public record Branch(Condition condition, List<Statement> statements, boolean goesOn) {
    public Branch {
        Objects.requireNonNull(condition, "condition");
        statements = List.copyOf(statements);
    }

    /** A branch that leaves the {@link Choice}, as nearly all of them do. */
    public Branch(Condition condition, List<Statement> statements) {
        this(condition, statements, false);
    }
}
