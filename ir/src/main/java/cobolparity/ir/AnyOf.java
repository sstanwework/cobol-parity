package cobolparity.ir;

import java.util.List;

/**
 * Conditions joined by {@code OR}. They are tried from left to right up to the first that is true.
 *
 * @param conditions at least two
 */
public record AnyOf(List<Condition> conditions) implements Condition {
    public AnyOf {
        conditions = List.copyOf(conditions);
    }
}
