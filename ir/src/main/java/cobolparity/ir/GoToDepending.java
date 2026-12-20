package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * {@code GO TO target... DEPENDING ON number}. Goes on behind the statement if there is no target with that number.
 *
 * @param targets in source order. The first one has the number 1
 * @param number a numeric item
 * @param line the 1-based source line of the verb
 */
public record GoToDepending(List<ProcedureReference> targets, DataReference number, int line)
        implements ControlStatement {
    public GoToDepending {
        targets = List.copyOf(targets);
        Objects.requireNonNull(number, "number");
    }
}
