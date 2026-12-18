package cobolparity.ir;

import java.util.Objects;
import java.util.Optional;

/**
 * An elementary WORKING-STORAGE item at level 01 or 77.
 *
 * @param name the data name in capitals, unique in its program
 * @param type what its picture says
 * @param value its VALUE clause, if it has one
 * @param line the 1-based source line of its level number
 */
public record DataItem(String name, DataType type, Optional<InitialValue> value, int line) {
    public DataItem {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(value, "value");
    }
}
