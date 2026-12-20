package cobolparity.oracle.generator;

import java.util.List;

/**
 * A paragraph, or a section with the statements in front of its first paragraph. The paragraphs of a section follow it
 * in the list that the program has.
 *
 * @param statements the last one gets a period, whatever it says itself
 * @param looks the layout of the header
 */
public record SourceProcedure(String name, boolean isSection, List<SourceStatement> statements, List<Look> looks) {
    public SourceProcedure {
        statements = List.copyOf(statements);
        looks = List.copyOf(looks);
    }

    public SourceProcedure withName(String name) {
        return new SourceProcedure(name, isSection, statements, looks);
    }

    public SourceProcedure withStatements(List<SourceStatement> statements) {
        return new SourceProcedure(name, isSection, statements, looks);
    }

    public SourceProcedure withLooks(List<Look> looks) {
        return new SourceProcedure(name, isSection, statements, looks);
    }

    /**
     * The name of a paragraph or section in a statement.
     *
     * @param qualifier empty, or {@code OF} or {@code IN} and the name of a section
     */
    public record Name(String name, String qualifier) {
        /** The name of the section behind {@code OF} or {@code IN}, or nothing. */
        public String section() {
            return qualifier.substring(qualifier.indexOf(' ') + 1);
        }

        /** With {@code OF} in the place of {@code IN}. */
        public Name inPlainWords() {
            return qualifier.isEmpty() ? this : new Name(name, "OF " + section());
        }
    }
}
