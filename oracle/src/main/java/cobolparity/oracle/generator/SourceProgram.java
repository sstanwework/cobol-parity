package cobolparity.oracle.generator;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * A program before it is written down. It holds everything that decides what the source looks like.
 *
 * @param emptyData what is written when there are no items
 * @param statements those in front of the first paragraph or section. There is at least one if there are no procedures
 * @param procedures the paragraphs and sections
 * @param openingLooks the layout of everything in front of the first item
 * @param procedureLooks the layout of the PROCEDURE DIVISION header
 * @param linesAtEnd complete comment or blank lines after the last statement
 */
public record SourceProgram(
        String name,
        EmptyData emptyData,
        List<SourceItem> items,
        List<SourceStatement> statements,
        List<SourceProcedure> procedures,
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
        procedures = List.copyOf(procedures);
        openingLooks = List.copyOf(openingLooks);
        procedureLooks = List.copyOf(procedureLooks);
        linesAtEnd = List.copyOf(linesAtEnd);
        if (statements.isEmpty() && procedures.isEmpty()) {
            throw new IllegalArgumentException("a program needs a statement or a paragraph");
        }
    }

    /** A program without paragraphs and sections. */
    public SourceProgram(
            String name,
            EmptyData emptyData,
            List<SourceItem> items,
            List<SourceStatement> statements,
            List<Look> openingLooks,
            List<Look> procedureLooks,
            List<String> linesAtEnd) {
        this(name, emptyData, items, statements, List.of(), openingLooks, procedureLooks, linesAtEnd);
    }

    public SourceProgram withName(String name) {
        return new SourceProgram(
                name, emptyData, items, statements, procedures, openingLooks, procedureLooks, linesAtEnd);
    }

    public SourceProgram withEmptyData(EmptyData emptyData) {
        return new SourceProgram(
                name, emptyData, items, statements, procedures, openingLooks, procedureLooks, linesAtEnd);
    }

    public SourceProgram withItems(List<SourceItem> items) {
        return new SourceProgram(
                name, emptyData, items, statements, procedures, openingLooks, procedureLooks, linesAtEnd);
    }

    public SourceProgram withStatements(List<SourceStatement> statements) {
        return new SourceProgram(
                name, emptyData, items, statements, procedures, openingLooks, procedureLooks, linesAtEnd);
    }

    public SourceProgram withProcedures(List<SourceProcedure> procedures) {
        return new SourceProgram(
                name, emptyData, items, statements, procedures, openingLooks, procedureLooks, linesAtEnd);
    }

    /** With another layout for what is neither an item, a paragraph nor a statement. */
    public SourceProgram withLooks(List<Look> openingLooks, List<Look> procedureLooks, List<String> linesAtEnd) {
        return new SourceProgram(
                name, emptyData, items, statements, procedures, openingLooks, procedureLooks, linesAtEnd);
    }

    /** All statements that stand in no other one, in source order. */
    public List<SourceStatement> allStatements() {
        return Stream.concat(
                        statements.stream(), procedures.stream().flatMap(procedure -> procedure.statements().stream()))
                .toList();
    }

    /** With another list in the place of the statements in front of the first header, and of those behind each one. */
    public SourceProgram withEachList(UnaryOperator<List<SourceStatement>> change) {
        List<SourceStatement> first = change.apply(statements);
        return withProcedures(procedures.stream()
                        .map(procedure -> procedure.withStatements(change.apply(procedure.statements())))
                        .toList())
                .withStatements(first);
    }

    /** With every statement changed or removed, each one before those inside of it. */
    public SourceProgram withChangedStatements(
            Function<SourceStatement, Optional<? extends SourceStatement>> change) {
        return withEachList(list -> Statements.changed(list, change));
    }

    /** The same program with one token after the other in the plainest layout. */
    public SourceProgram withPlainLayout() {
        return withItems(items.stream().map(SourceProgram::plain).toList())
                .withProcedures(procedures.stream().map(procedure -> procedure.withLooks(List.of())).toList())
                .withChangedStatements(statement -> Optional.of(statement.with(statement.period(), List.of())))
                .withLooks(List.of(), List.of(), List.of());
    }

    private static SourceItem plain(SourceItem item) {
        return item.withLooks(List.of())
                .withConditionNames(item.conditionNames().stream().map(name -> name.withLooks(List.of())).toList())
                .withItems(item.items().stream().map(SourceProgram::plain).toList());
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
     * The source with two additions that are outside the subset: an item over all bytes of each record, which
     * redefines the record behind its last item, and a DISPLAY of all of them wherever the run can end. A program with
     * paragraphs gets a section for that, so that no PERFORM and no EXIT of its own changes its meaning. The output is
     * that of {@link #source()} followed by the bytes of the records.
     */
    public byte[] sourceWithStorageShown() {
        return Printer.print(this, true);
    }
}
