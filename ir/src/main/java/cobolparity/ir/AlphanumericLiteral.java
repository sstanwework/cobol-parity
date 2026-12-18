package cobolparity.ir;

import java.util.Objects;

/**
 * An alphanumeric literal.
 *
 * @param value the literal's content without its delimiters, with each doubled delimiter
 *     reduced to one; one {@code char} per source byte (see the package documentation)
 */
public record AlphanumericLiteral(String value) implements Operand {
    public AlphanumericLiteral {
        Objects.requireNonNull(value, "value");
    }
}
