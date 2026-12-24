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
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The data items of one run. A record is an item at level 01 or 77 together with the items that redefine it. Each
 * record has a byte array of its own, as large as the largest of its items. docs/adr/0008-records-and-tables.md gives
 * the reasons.
 */
final class WorkingStorage {
    /** The records in source order. */
    private final List<byte[]> records = new ArrayList<>();

    private final Map<String, Field> fields = new HashMap<>();

    /**
     * Lays out the records and gives each item the value it has when the program starts. A record holds binary zeros
     * first. Its original item then gets its start value, and the items that redefine it get none, as in GnuCOBOL.
     */
    WorkingStorage(List<DataItem> items) {
        for (List<DataItem> record : records(items)) {
            byte[] bytes = new byte[record.stream().mapToInt(item -> item.type().length()).max().orElseThrow()];
            records.add(bytes);
            for (DataItem item : record) {
                Field field = new Field(bytes, 0, item.type());
                if (!item.redefines()) {
                    item.value().ifPresentOrElse(value -> start(field, value), () -> startWithoutValue(field));
                }
                fields.put(item.name(), field);
            }
        }
    }

    /** Gives each record bytes that it had before. @param bytes as {@link #bytes()} returns them */
    WorkingStorage(List<DataItem> items, byte[] bytes) {
        this(items);
        int size = records.stream().mapToInt(record -> record.length).sum();
        if (bytes.length != size) {
            throw new IllegalArgumentException(bytes.length + " bytes for " + size);
        }
        int offset = 0;
        for (byte[] record : records) {
            System.arraycopy(bytes, offset, record, 0, record.length);
            offset += record.length;
        }
    }

    /** The items at level 01 and 77, each with the ones that redefine it. */
    private static List<List<DataItem>> records(List<DataItem> items) {
        List<List<DataItem>> records = new ArrayList<>();
        for (DataItem item : items) {
            if (!item.redefines()) {
                records.add(new ArrayList<>());
            }
            records.getLast().add(item);
        }
        return records;
    }

    /** A copy of every record's bytes, one record after the other in source order. */
    byte[] bytes() {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        records.forEach(all::writeBytes);
        return all.toByteArray();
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
