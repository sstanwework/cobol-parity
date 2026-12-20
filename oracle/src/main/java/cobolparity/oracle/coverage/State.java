package cobolparity.oracle.coverage;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Sender;
import cobolparity.runtime.Field;
import cobolparity.runtime.Move;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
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

    /** {@code MOVE sender TO receiver}, as the engine does it. */
    void move(Sender sender, DataReference receiver) {
        Field to = field(receiver);
        switch (sender) {
            case DataReference item -> Move.move(field(item), to);
            case AlphanumericLiteral text -> Move.moveLiteral(Field.of(text), to);
            case NumericLiteral number -> Move.moveLiteral(Field.of(number), to);
            case FigurativeConstant constant -> {
                switch (constant) {
                    case SPACE -> Move.moveSpaces(to);
                    case ZERO -> Move.moveZeros(to);
                }
            }
        }
    }

    /** The item itself: what is stored there changes this state. */
    Field field(DataReference item) {
        return fields.get(item.name());
    }

    byte[] bytes(String name) {
        return fields.get(name).bytes();
    }

    /** The bytes of the items, one after the other. */
    byte[] bytesOf(List<DataItem> items) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        items.forEach(item -> bytes.writeBytes(bytes(item.name())));
        return bytes.toByteArray();
    }

    Set<String> names() {
        return fields.keySet();
    }

    boolean holdsTheSameAs(State other) {
        return fields.keySet().stream().allMatch(name -> Arrays.equals(bytes(name), other.bytes(name)));
    }
}
