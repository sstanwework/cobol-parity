package cobolparity.oracle.generator;

import java.util.List;
import java.util.Optional;

/**
 * A program before it is written down. It holds everything that decides what the source looks like.
 *
 * @param emptyData what is written when there are no items
 * @param statements at least one
 * @param openingLooks the layout of everything in front of the first item
 * @param procedureLooks the layout of the PROCEDURE DIVISION header
 * @param linesAtEnd complete comment or blank lines after the last statement
 */
public record SourceProgram(
        String name,
        EmptyData emptyData,
        List<SourceItem> items,
        List<SourceStatement> statements,
        List<Look> openingLooks,
        List<Look> procedureLooks,
        List<String> linesAtEnd) {

    /** How a program without items writes its DATA DIVISION. */
    public enum EmptyData {
        NOTHING,
        DIVISION,
        SECTION
    }

    public SourceProgram {
        items = List.copyOf(items);
        statements = List.copyOf(statements);
        openingLooks = List.copyOf(openingLooks);
        procedureLooks = List.copyOf(procedureLooks);
        linesAtEnd = List.copyOf(linesAtEnd);
        if (statements.isEmpty()) {
            throw new IllegalArgumentException("a program needs a statement");
        }
    }

    public SourceProgram withItems(List<SourceItem> items) {
        return new SourceProgram(name, emptyData, items, statements, openingLooks, procedureLooks, linesAtEnd);
    }

    public SourceProgram withStatements(List<SourceStatement> statements) {
        return new SourceProgram(name, emptyData, items, statements, openingLooks, procedureLooks, linesAtEnd);
    }

    /** The same program with one token after the other in the plainest layout. */
    public SourceProgram withPlainLayout() {
        return new SourceProgram(
                name,
                emptyData,
                items.stream()
                        .map(item -> item.withLooks(List.of())
                                .withConditionNames(item.conditionNames().stream()
                                        .map(name -> name.withLooks(List.of()))
                                        .toList()))
                        .toList(),
                Statements.changed(statements, statement -> Optional.of(statement.with(statement.period(), List.of()))),
                List.of(),
                List.of(),
                List.of());
    }

    /** Reads a program that compiles. Nothing if it has something in it that {@link #source} never writes. */
    public static Optional<SourceProgram> read(byte[] source) {
        return SourceReader.read(source);
    }

    /** The source, ready to be compiled. */
    public byte[] source() {
        return Printer.print(this, false);
    }

    /**
     * The source with two additions that are outside the subset: a REDEFINES behind each item, and a DISPLAY of
     * all of them wherever the run can end. Its output is that of {@link #source()} followed by the
     * bytes of the items.
     */
    public byte[] sourceWithStorageShown() {
        return Printer.print(this, true);
    }
}
