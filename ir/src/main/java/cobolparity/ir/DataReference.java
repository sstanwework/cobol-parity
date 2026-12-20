package cobolparity.ir;

import java.util.Objects;

/**
 * A data item used in a statement.
 *
 * @param name the name of a {@link DataItem} of the same program, in capitals
 */
public record DataReference(String name) implements Operand, Sender, Expression, Count {
    public DataReference {
        Objects.requireNonNull(name, "name");
    }
}
