package cobolparity.oracle.generator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.oracle.generator.ConditionReader.Compared;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Comparisons that the limits keep out of a program. */
class LimitsTest {
    /** The item {@code B PIC X(10)} at the start of a record of 15 bytes. */
    private static final int ITEM_LENGTH = 10;

    private final Limits limits = new Limits();

    /** A part of {@code B} that starts at {@code start} and whose length comes from an item. */
    private Formula part(String written, int start, boolean literalStart) {
        SourceItem item = new SourceItem("01", written, Picture.plainText(6), Optional.empty(), List.of(),
                SourceItem.Wording.PLAIN, List.of());
        int longest = literalStart ? ITEM_LENGTH - start + 1 : -1;
        limits.add(item, new Limits.Place("A", start - 1, 6, ITEM_LENGTH, false, true, longest));
        return new Formula.Value(new Term.Item(written));
    }

    private static Formula text(String content) {
        return new Formula.Value(new Term.Text(content, '"'));
    }

    private boolean allowed(Formula left, Formula right) {
        return limits.allowCompared(List.of(new Compared(left, right)));
    }

    /**
     * GnuCOBOL's compiler takes {@code B(10:D)} to be one byte at most, and settles {@code B(10:D) = "AB"} as false,
     * also when D is 6 and the part holds {@code AB}. Found with seed 23010837 at size 200.
     */
    @Test
    void aTextLongerThanAPartWithALiteralStartCanBeIsLeftOut() {
        Formula part = part("B(10:D)", 10, true);
        for (String content : List.of("AB", "AB ", " B", "AB    ")) {
            assertFalse(allowed(part, text(content)), content);
            assertFalse(allowed(text(content), part), content);
            assertFalse(allowed(new Formula.Grouped(part), new Formula.Grouped(text(content))), content);
        }
    }

    @Test
    void aTextThatFitsOrAPartWithAnItemAsItsStartStays() {
        assertTrue(allowed(part("B(10:D)", 10, true), text("A    ")));
        assertTrue(allowed(part("B(9:D)", 9, true), text("AB")));
        assertTrue(allowed(part("B(K:D)", 10, false), text("AB")));
    }
}
