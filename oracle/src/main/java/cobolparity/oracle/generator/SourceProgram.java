package cobolparity.oracle.generator;

import java.util.ArrayList;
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

    /**
     * The picture of what a reference stands for, as {@link Term.Item} writes it: that of its item, or text as long as
     * a group, or as a part with a literal length. A part of another length is text as long as its item. Nothing if no
     * single item fits the reference.
     */
    public Optional<Picture> pictureOf(String reference) {
        Optional<SourceItem> found = itemOf(reference);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        SourceItem item = found.get();
        int length = item.size();
        int colon = reference.lastIndexOf(':');
        if (colon >= 0) {
            String rest = reference.substring(colon + 1, reference.length() - 1);
            int partLength = rest.matches("[0-9]+") ? Integer.parseInt(rest) : length;
            return Optional.of(Picture.plainText(Math.max(1, partLength)));
        }
        return Optional.of(item.referencedAs());
    }

    /** The item that a reference names, whatever its subscripts and part, if exactly one item fits it. */
    public Optional<SourceItem> itemOf(String reference) {
        int parenthesis = reference.indexOf('(');
        String name = parenthesis < 0 ? reference : reference.substring(0, parenthesis);
        String[] words = name.trim().split(" (?:OF|IN) ");
        List<String> qualifiers = List.of(words).subList(1, words.length);
        List<SourceItem> found = new ArrayList<>();
        items.forEach(item -> find(item, words[0], qualifiers, new ArrayList<>(), found));
        return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
    }

    /** @param around the names of the groups around the item, the nearest first */
    private static void find(
            SourceItem item, String name, List<String> qualifiers, List<String> around, List<SourceItem> found) {
        if (item.isNamed() && item.name().equalsIgnoreCase(name) && isSubsequence(qualifiers, around)) {
            found.add(item);
        }
        List<String> inside = new ArrayList<>(around);
        if (item.isNamed()) {
            inside.addFirst(item.name());
        }
        item.items().forEach(below -> find(below, name, qualifiers, inside, found));
    }

    private static boolean isSubsequence(List<String> part, List<String> whole) {
        int found = 0;
        for (String name : whole) {
            if (found < part.size() && part.get(found).equalsIgnoreCase(name)) {
                found++;
            }
        }
        return found == part.size();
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
