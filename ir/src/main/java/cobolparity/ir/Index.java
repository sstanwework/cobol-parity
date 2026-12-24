package cobolparity.ir;

import java.util.Objects;

/**
 * A subscript, or the start or the length of a reference modification. GnuCOBOL reads a plain item in one way and an
 * item with a literal in another, so the two stand apart even when the literal is zero.
 */
public sealed interface Index permits Index.Literal, Index.Item, Index.Sum {

    /** A whole literal, which the front end has checked. */
    record Literal(int value) implements Index {}

    /** A plain item, which can be a table element itself. */
    record Item(DataReference item) implements Index {
        public Item {
            Objects.requireNonNull(item, "item");
        }
    }

    /**
     * An item plus or minus a literal.
     *
     * @param addend the literal, negative after a minus
     */
    record Sum(DataReference item, int addend) implements Index {
        public Sum {
            Objects.requireNonNull(item, "item");
        }
    }
}
