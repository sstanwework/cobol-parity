package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataItem;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.InitialValue;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.runtime.Field;
import cobolparity.runtime.Move;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The data items of one run: a single byte array, with the items one after the other in source order. */
final class WorkingStorage {
    private final Map<String, Field> fields = new HashMap<>();

    /** Lays out the items and gives each one the value it has when the program starts. */
    WorkingStorage(List<DataItem> items) {
        int size = 0;
        for (DataItem item : items) {
            size = Math.addExact(size, item.type().length());
        }
        byte[] bytes = new byte[size];
        int offset = 0;
        for (DataItem item : items) {
            Field field = new Field(bytes, offset, item.type());
            item.value().ifPresentOrElse(value -> start(field, value), () -> startWithoutValue(field));
            fields.put(item.name(), field);
            offset += item.type().length();
        }
    }

    Field field(String name) {
        Field field = fields.get(name);
        if (field == null) {
            throw new IllegalArgumentException("no data item " + name);
        }
        return field;
    }

    private static void start(Field field, InitialValue value) {
        switch (value) {
            case AlphanumericLiteral literal -> Move.placeText(Field.of(literal), field);
            case NumericLiteral literal -> Move.moveLiteral(Field.of(literal), field);
            case FigurativeConstant.SPACE -> Move.moveSpaces(field);
            case FigurativeConstant.ZERO -> Move.moveZeros(field);
        }
    }

    private static void startWithoutValue(Field field) {
        switch (field.type()) {
            case AlphanumericType type -> Move.moveSpaces(field);
            case NumericType type -> Move.moveZeros(field);
        }
    }
}
