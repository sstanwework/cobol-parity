package cobolparity.engine;

import static cobolparity.engine.Items.at;
import static cobolparity.engine.Items.group;
import static cobolparity.engine.Items.number;
import static cobolparity.engine.Items.records;
import static cobolparity.engine.Items.ref;
import static cobolparity.engine.Items.text;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A copy of the storage, as the rule coverage uses it to try what a run would do with other bytes. */
class WorkingStorageTest {
    private static final List<DataItem> ITEMS = records(
            group(1, "G", text(5, "A", 2), group(5, "T", number(10, "N", 1)).occurs(3)),
            text(1, "R", 3).value("XYZ"),
            text(1, "S", 5).redefining(),
            number(77, "I", 1).value(new NumericLiteral(NumericLiteral.Sign.NONE, "2", 0)));

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    void aCopyHoldsItsOwnBytes() {
        WorkingStorage storage = new WorkingStorage(ITEMS);
        WorkingStorage copy = storage.copy();
        AlphanumericLiteral q = new AlphanumericLiteral("Q");
        copy.move(q, copy.find(q), Optional.empty(), ref("A OF G"));
        assertArrayEquals(ascii("  000XYZ\u0000\u00002"), storage.bytes());
        assertArrayEquals(ascii("Q 000XYZ\u0000\u00002"), copy.bytes());
    }

    @Test
    void aCopyFindsReferencesAsTheRunDoes() {
        WorkingStorage storage = new WorkingStorage(ITEMS).holding(ascii("AB123XYZ\u0000\u00003"));
        DataReference element = ref("N OF T OF G", at(ref("I")));
        assertArrayEquals(ascii("3"), storage.field(element).bytes());
        assertArrayEquals(ascii("XYZ\u0000\u0000"), storage.field(ref("S")).bytes());
        assertEquals(new NumericType(1, 0, false), storage.typeOf(element));
        WorkingStorage beyond = storage.holding(ascii("AB123XYZ\u0000\u00005"));
        assertThrows(RunStoppedException.class, () -> beyond.field(element));
    }

    @Test
    void aCopyNeedsBytesForEveryRecord() {
        WorkingStorage storage = new WorkingStorage(ITEMS);
        assertThrows(IllegalArgumentException.class, () -> storage.holding(ascii("AB123")));
    }
}
