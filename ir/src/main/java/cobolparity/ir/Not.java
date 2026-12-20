package cobolparity.ir;

import java.util.Objects;

/** True when {@code condition} is false. */
public record Not(Condition condition) implements Condition {
    public Not {
        Objects.requireNonNull(condition, "condition");
    }
}
