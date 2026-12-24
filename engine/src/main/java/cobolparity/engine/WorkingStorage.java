package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.GroupType;
import cobolparity.ir.InitialValue;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Sender;
import cobolparity.runtime.Field;
import cobolparity.runtime.Move;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The data items of one run: a single byte array, with the items one after the other in source order. */
final class WorkingStorage {
    private final byte[] bytes;
    private final Map<String, Field> fields = new HashMap<>();

    /** Lays out the items and gives each one the value it has when the program starts. */
    WorkingStorage(List<DataItem> items) {
        int size = 0;
        for (DataItem item : items) {
            size = Math.addExact(size, item.type().length());
        }
        bytes = new byte[size];
        int offset = 0;
        for (DataItem item : items) {
            Field field = new Field(bytes, offset, item.type());
            item.value().ifPresentOrElse(value -> start(field, value), () -> startWithoutValue(field));
            fields.put(item.name(), field);
            offset += item.type().length();
        }
    }

    /** Gives each item bytes that it had before. @param bytes as {@link #bytes()} returns them */
    WorkingStorage(List<DataItem> items, byte[] bytes) {
        this(items);
        if (bytes.length != this.bytes.length) {
            throw new IllegalArgumentException(bytes.length + " bytes for " + this.bytes.length);
        }
        System.arraycopy(bytes, 0, this.bytes, 0, bytes.length);
    }

    /** A copy of every item's bytes, in source order. */
    byte[] bytes() {
        return bytes.clone();
    }

    Field field(DataReference reference) {
        Field field = fields.get(reference.name());
        if (field == null) {
            throw new IllegalArgumentException("no data item " + reference.name());
        }
        return field;
    }

    /** {@code MOVE sender TO receiver}. */
    void move(Sender sender, DataReference receiver) {
        Field to = field(receiver);
        switch (sender) {
            case DataReference item -> Move.move(field(item), to);
            case AlphanumericLiteral literal -> Move.moveLiteral(Field.of(literal), to);
            case NumericLiteral literal -> Move.moveLiteral(Field.of(literal), to);
            case FigurativeConstant constant -> fill(to, constant);
        }
    }

    private static void start(Field field, InitialValue value) {
        switch (value) {
            case AlphanumericLiteral literal -> Move.placeText(Field.of(literal), field);
            case NumericLiteral literal -> Move.moveLiteral(Field.of(literal), field);
            case FigurativeConstant constant -> fill(field, constant);
        }
    }

    private static void fill(Field field, FigurativeConstant constant) {
        switch (constant) {
            case SPACE -> Move.moveSpaces(field);
            case ZERO -> Move.moveZeros(field);
        }
    }

    private static void startWithoutValue(Field field) {
        switch (field.type()) {
            case AlphanumericType type -> Move.moveSpaces(field);
            case NumericType type -> Move.moveZeros(field);
            case GroupType type -> throw new IllegalArgumentException("not yet a group: " + type);
        }
    }
}
