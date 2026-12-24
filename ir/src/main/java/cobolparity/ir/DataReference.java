package cobolparity.ir;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A data item used in a statement.
 *
 * @param name the item's name followed by the names of the groups it lies in, from the nearest to its record, as in
 *     {@code A OF G OF R}. FILLER is left out. It is the same for every reference to the item, however the source
 *     qualifies it, and no other item has it
 * @param subscripts one for each table the item lies in, from the outermost one. Empty if it lies in none
 * @param part the reference modification, if there is one
 */
public record DataReference(String name, List<Index> subscripts, Optional<ReferenceModification> part)
        implements Operand, Sender, Expression, Count {
    public DataReference {
        Objects.requireNonNull(name, "name");
        subscripts = List.copyOf(subscripts);
        Objects.requireNonNull(part, "part");
    }

    /** An item without subscripts and without a reference modification. */
    public DataReference(String name) {
        this(name, List.of(), Optional.empty());
    }
}
