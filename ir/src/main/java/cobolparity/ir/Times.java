package cobolparity.ir;

import java.util.Objects;

/** {@code count TIMES}. The count is read once, before the first pass. Nothing runs if it is zero or negative. */
public record Times(Count count) implements Loop {
    public Times {
        Objects.requireNonNull(count, "count");
    }
}
