package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * One compiled program.
 *
 * @param programId the name given in PROGRAM-ID, spelled as in the source
 * @param workingStorage the WORKING-STORAGE items at level 01 and 77 in source order, each with the items below it.
 *     An item that redefines the one in front of it shares its record
 * @param statements the PROCEDURE DIVISION statements in front of the first paragraph or section, in source order
 * @param procedures the paragraphs and sections in source order
 */
public record Program(
        String programId, List<DataItem> workingStorage, List<Statement> statements, List<Procedure> procedures) {
    public Program {
        Objects.requireNonNull(programId, "programId");
        workingStorage = List.copyOf(workingStorage);
        statements = List.copyOf(statements);
        procedures = List.copyOf(procedures);
    }

    /** A program without paragraphs and sections. */
    public Program(String programId, List<DataItem> workingStorage, List<Statement> statements) {
        this(programId, workingStorage, statements, List.of());
    }

    /** A program without data items, paragraphs and sections. */
    public Program(String programId, List<Statement> statements) {
        this(programId, List.of(), statements);
    }
}
