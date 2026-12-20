package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/** The statements of a {@link Choice} that run under a condition. {@code CONTINUE} alone leaves the list empty. */
public record Branch(Condition condition, List<Statement> statements) {
    public Branch {
        Objects.requireNonNull(condition, "condition");
        statements = List.copyOf(statements);
    }
}
