package cobolparity.ir;

import java.util.Objects;

/**
 * A numeric item that gets the result of a calculation.
 *
 * @param rounded whether ROUNDED follows it
 */
public record Receiver(DataReference item, boolean rounded) {
    public Receiver {
        Objects.requireNonNull(item, "item");
    }
}
