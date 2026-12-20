package cobolparity.oracle.coverage;

import cobolparity.ir.DataReference;
import cobolparity.runtime.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** What every item holds at some moment, as a copy. Trying something with it does not change the run. */
final class State {
    private final Map<String, Field> fields = new HashMap<>();

    State(Map<String, Field> items) {
        items.forEach((name, field) -> fields.put(name, copy(field)));
    }

    /** A field of its own with the same bytes. */
    static Field copy(Field field) {
        return new Field(field.bytes(), 0, field.type());
    }

    State copy() {
        return new State(fields);
    }

    /** A copy in which one item holds something else. */
    State with(String name, byte[] bytes) {
        State changed = copy();
        changed.set(name, bytes);
        return changed;
    }

    void set(String name, byte[] bytes) {
        fields.put(name, new Field(bytes.clone(), 0, fields.get(name).type()));
    }

    /** The item itself: what is stored there changes this state. */
    Field field(DataReference item) {
        return fields.get(item.name());
    }

    byte[] bytes(String name) {
        return fields.get(name).bytes();
    }

    Set<String> names() {
        return fields.keySet();
    }

    boolean holdsTheSameAs(State other) {
        return fields.keySet().stream().allMatch(name -> Arrays.equals(bytes(name), other.bytes(name)));
    }
}
