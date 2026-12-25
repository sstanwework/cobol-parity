package cobolparity.oracle.coverage;

import cobolparity.engine.WorkingStorage;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Sender;
import cobolparity.runtime.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * What the records hold at some moment, as a copy. Trying something with it does not change the run. A reference is
 * found in it as the run finds it.
 */
final class State {
    private final WorkingStorage storage;

    /** @param storage storage that belongs to this state alone */
    State(WorkingStorage storage) {
        this.storage = storage;
    }

    /** A field of its own with the same bytes. */
    static Field copy(Field field) {
        return new Field(field.bytes(), 0, field.type());
    }

    State copy() {
        return new State(storage.copy());
    }

    /** A state of its own with the same items, holding {@code bytes}. @param bytes as {@link #bytes()} gives them */
    State holding(byte[] bytes) {
        return new State(storage.holding(bytes));
    }

    /** A copy in which one item holds something else. */
    State with(DataReference item, byte[] bytes) {
        State changed = copy();
        changed.set(item, bytes);
        return changed;
    }

    void set(DataReference item, byte[] bytes) {
        field(item).store(bytes);
    }

    /**
     * {@code MOVE sender TO receiver}, as the engine does it.
     *
     * @param copy the copy of the sender that the receiver gets, if the MOVE took one before its first receiver
     */
    void move(Sender sender, Optional<Field> copy, DataReference receiver) {
        storage.move(sender, storage.find(sender), copy, receiver);
    }

    /**
     * {@code MOVE sender TO receiver}, with the field that the sender was found at before the first receiver.
     *
     * @param from as {@link #find} gave it
     */
    void move(Sender sender, Optional<Field> from, Optional<Field> copy, DataReference receiver) {
        storage.move(sender, from, copy, receiver);
    }

    /** The field of a sender, found now. A figurative constant has none. */
    Optional<Field> find(Sender sender) {
        return storage.find(sender);
    }

    /** The bytes of the item in this state: what is stored there changes it. */
    Field field(DataReference item) {
        return storage.field(item);
    }

    byte[] bytes(DataReference item) {
        return field(item).bytes();
    }

    /** All bytes, one record after the other, as a run keeps them. */
    byte[] bytes() {
        return storage.bytes();
    }

    boolean holdsTheSameAs(State other) {
        return Arrays.equals(bytes(), other.bytes());
    }

    /**
     * The elementary items that a reference without subscripts can name, outside the items that {@code skip} leaves out
     * together with everything below them. FILLER is no item, but the items below a FILLER group are.
     */
    static List<Named> elementaryItems(List<DataItem> records, Predicate<DataItem> skip) {
        List<Named> items = new ArrayList<>();
        records.forEach(record -> collect(record, "", skip, items));
        return items;
    }

    /** An item with the reference that names it. */
    record Named(DataItem item, DataReference reference) {}

    private static void collect(DataItem item, String qualifiers, Predicate<DataItem> skip, List<Named> items) {
        if (skip.test(item) || item.occurs().isPresent()) {
            return;
        }
        boolean named = !item.name().equals(DataItem.FILLER);
        String name = item.name() + qualifiers;
        if (item.items().isEmpty()) {
            if (named) {
                items.add(new Named(item, new DataReference(name)));
            }
            return;
        }
        String below = named ? " OF " + name : qualifiers;
        item.items().forEach(inner -> collect(inner, below, skip, items));
    }
}
