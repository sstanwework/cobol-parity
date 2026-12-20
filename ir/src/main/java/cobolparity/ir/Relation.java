package cobolparity.ir;

import java.util.Objects;

/**
 * Compares two sides, at least one of which is an item or an expression. Which side is left matters even for
 * {@code =}, because GnuCOBOL reads the two in different ways.
 *
 * <p>A numeric literal never stands beside an alphanumeric item. The front end has put the text in its place that the
 * literal counts as.
 */
public record Relation(Comparand left, RelationalOperator operator, Comparand right) implements Condition {
    public Relation {
        Objects.requireNonNull(left, "left");
        Objects.requireNonNull(operator, "operator");
        Objects.requireNonNull(right, "right");
    }
}
