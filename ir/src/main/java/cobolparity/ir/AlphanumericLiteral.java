package cobolparity.ir;

import java.util.Objects;

/**
 * An alphanumeric literal.
 *
 * @param value the literal's content without its delimiters, with each doubled delimiter
 *     reduced to one; one {@code char} per source byte (see the package documentation). An
 *     empty literal in the source is one space here, as GnuCOBOL reads it
 */
public record AlphanumericLiteral(String value) implements Operand, InitialValue, Sender, Comparand {
    public AlphanumericLiteral {
        Objects.requireNonNull(value, "value");
    }
}
