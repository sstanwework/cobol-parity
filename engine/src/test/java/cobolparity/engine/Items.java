package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.GroupType;
import cobolparity.ir.Index;
import cobolparity.ir.InitialValue;
import cobolparity.ir.NumericType;
import cobolparity.ir.ReferenceModification;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Builds item trees for tests, with the offsets that the front end works out: an item follows the one in front of it at
 * its level, and a redefinition starts where the item it redefines starts.
 */
final class Items {
    private Items() {}

    /** What an item is before it has its place. */
    record Spec(
            int level,
            String name,
            Optional<DataType> picture,
            OptionalInt occurs,
            boolean redefines,
            Optional<InitialValue> value,
            List<Spec> items) {
        Spec occurs(int count) {
            return new Spec(level, name, picture, OptionalInt.of(count), redefines, value, items);
        }

        Spec redefining() {
            return new Spec(level, name, picture, occurs, true, value, items);
        }

        Spec value(String text) {
            return value(new AlphanumericLiteral(text));
        }

        Spec value(InitialValue value) {
            return new Spec(level, name, picture, occurs, redefines, Optional.of(value), items);
        }
    }

    static Spec text(int level, String name, int length) {
        return new Spec(level, name, Optional.of(new AlphanumericType(length)), OptionalInt.empty(), false,
                Optional.empty(), List.of());
    }

    static Spec number(int level, String name, int digits, int scale, boolean signed) {
        return new Spec(level, name, Optional.of(new NumericType(digits, scale, signed)), OptionalInt.empty(), false,
                Optional.empty(), List.of());
    }

    static Spec number(int level, String name, int digits) {
        return number(level, name, digits, 0, false);
    }

    static Spec group(int level, String name, Spec... items) {
        return new Spec(level, name, Optional.empty(), OptionalInt.empty(), false, Optional.empty(), List.of(items));
    }

    static Spec filler(int level, int length) {
        return text(level, DataItem.FILLER, length);
    }

    static final FigurativeConstant ZERO = FigurativeConstant.ZERO;

    /** The records, each one laid out from offset 0. */
    static List<DataItem> records(Spec... records) {
        return List.of(records).stream().map(record -> build(record, 0)).toList();
    }

    private static DataItem build(Spec spec, int offset) {
        if (spec.items().isEmpty()) {
            return new DataItem(spec.level(), spec.name(), spec.picture().orElseThrow(), spec.occurs(),
                    spec.redefines(), spec.value(), List.of(), offset, 1);
        }
        List<DataItem> items = new ArrayList<>();
        int next = offset;
        int lastStart = offset;
        int end = offset;
        for (Spec inner : spec.items()) {
            int start = inner.redefines() ? lastStart : next;
            DataItem item = build(inner, start);
            items.add(item);
            int size = item.type().length() * item.occurs().orElse(1);
            end = Math.max(end, start + size);
            if (!inner.redefines()) {
                lastStart = start;
                next = start + size;
            }
        }
        return new DataItem(spec.level(), spec.name(), new GroupType(end - offset), spec.occurs(), spec.redefines(),
                spec.value(), items, offset, 1);
    }

    // References

    static DataReference ref(String name, Index... subscripts) {
        return new DataReference(name, List.of(subscripts), Optional.empty());
    }

    static DataReference part(DataReference reference, Index start, Index length) {
        return new DataReference(reference.name(), reference.subscripts(),
                Optional.of(new ReferenceModification(start, Optional.of(length))));
    }

    static DataReference partToTheEnd(DataReference reference, Index start) {
        return new DataReference(reference.name(), reference.subscripts(),
                Optional.of(new ReferenceModification(start, Optional.empty())));
    }

    static Index at(int value) {
        return new Index.Literal(value);
    }

    static Index at(DataReference item) {
        return new Index.Item(item);
    }

    static Index at(DataReference item, int addend) {
        return new Index.Sum(item, addend);
    }
}
