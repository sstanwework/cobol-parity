package cobolparity.ir;

import java.util.List;

/**
 * Conditions joined by {@code AND}. They are tried from left to right up to the first that is false. A long chain is
 * one list, so it is not deep.
 *
 * @param conditions at least two
 */
public record AllOf(List<Condition> conditions) implements Condition {
    public AllOf {
        conditions = List.copyOf(conditions);
    }
}
