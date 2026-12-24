package cobolparity.ir;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * An item of WORKING-STORAGE. An item at level 01 or 77 starts a record; the others lie inside one.
 *
 * @param level 1, 77, or from 2 to 49
 * @param name the data name in capitals, or {@code FILLER}
 * @param type its picture if it is elementary, otherwise a {@link GroupType}. The length is that of one occurrence
 * @param occurs how many times it occurs, if it has {@code OCCURS}. An item with {@code OCCURS 1} is a table too, and
 *     needs a subscript
 * @param redefines whether it redefines the item in front of it at the same level
 * @param value its VALUE clause, if it has one
 * @param items the items below it in source order, at least one for a group and none otherwise
 * @param offset where its first occurrence starts in its record, counted from 0
 * @param line the 1-based source line of its level number
 */
public record DataItem(
        int level,
        String name,
        DataType type,
        OptionalInt occurs,
        boolean redefines,
        Optional<InitialValue> value,
        List<DataItem> items,
        int offset,
        int line) {
    /** The name of items that cannot be referred to. */
    public static final String FILLER = "FILLER";

    public DataItem {
        if (level < 1 || level > 49 && level != 77) {
            throw new IllegalArgumentException("level " + level);
        }
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(occurs, "occurs");
        if (occurs.isPresent() && occurs.getAsInt() < 1) {
            throw new IllegalArgumentException("occurs " + occurs.getAsInt());
        }
        Objects.requireNonNull(value, "value");
        items = List.copyOf(items);
        if (items.isEmpty() == type instanceof GroupType) {
            throw new IllegalArgumentException(name + " is a group exactly if it has items");
        }
        if (offset < 0) {
            throw new IllegalArgumentException("offset " + offset);
        }
    }

    /** An elementary item at level 01 that occurs once and redefines nothing. */
    public DataItem(String name, DataType type, Optional<InitialValue> value, int line) {
        this(1, name, type, OptionalInt.empty(), false, value, List.of(), 0, line);
    }
}
