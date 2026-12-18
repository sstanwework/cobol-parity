package cobolparity.oracle.generator;

/** What can be displayed, moved or used as a VALUE. Not every term is allowed in every place. */
public sealed interface Term permits Term.Text, Term.Number, Term.Figurative, Term.Item {

    /** The term as it stands in the source. */
    String written();

    /**
     * An alphanumeric literal.
     *
     * @param content the characters between the delimiters, with nothing doubled
     * @param quote the delimiter, {@code "} or {@code '}
     */
    record Text(String content, char quote) implements Term {
        @Override
        public String written() {
            String delimiter = String.valueOf(quote);
            return delimiter + content.replace(delimiter, delimiter + delimiter) + delimiter;
        }

        /** The characters the literal stands for. An empty literal stands for one space. */
        public String value() {
            return content.isEmpty() ? " " : content;
        }
    }

    /**
     * A numeric literal.
     *
     * @param written an optional sign, then digits with an optional decimal point that has a digit after it
     */
    record Number(String written) implements Term {
        public boolean signed() {
            return written.startsWith("+") || written.startsWith("-");
        }

        public boolean hasDecimals() {
            return written.contains(".");
        }
    }

    /** One of the spellings of SPACE and ZERO. */
    record Figurative(String written) implements Term {
        public boolean isSpace() {
            return written.startsWith("SPACE");
        }
    }

    /** A data item. */
    record Item(String name) implements Term {
        @Override
        public String written() {
            return name;
        }
    }
}
