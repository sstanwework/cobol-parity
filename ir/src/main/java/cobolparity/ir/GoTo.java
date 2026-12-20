package cobolparity.ir;

import java.util.Objects;

/**
 * {@code GO TO target}.
 *
 * @param line the 1-based source line of the verb
 */
public record GoTo(ProcedureReference target, int line) implements ControlStatement {
    public GoTo {
        Objects.requireNonNull(target, "target");
    }
}
