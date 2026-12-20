package cobolparity.ir;

import java.util.Objects;

/**
 * {@code UNTIL condition}.
 *
 * @param testAfter whether the condition is tested after each pass, and not before it
 */
public record Until(boolean testAfter, Condition condition) implements Loop {
    public Until {
        Objects.requireNonNull(condition, "condition");
    }
}
