package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * One compiled program.
 *
 * @param programId the name given in PROGRAM-ID, spelled as in the source
 * @param workingStorage the WORKING-STORAGE items in source order
 * @param statements the PROCEDURE DIVISION statements in source order
 */
public record Program(String programId, List<DataItem> workingStorage, List<Statement> statements) {
    public Program {
        Objects.requireNonNull(programId, "programId");
        workingStorage = List.copyOf(workingStorage);
        statements = List.copyOf(statements);
    }

    /** A program without data items. */
    public Program(String programId, List<Statement> statements) {
        this(programId, List.of(), statements);
    }
}
