package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * One compiled program.
 *
 * @param programId the name given in PROGRAM-ID, spelled as in the source
 * @param statements the PROCEDURE DIVISION statements in source order
 */
public record Program(String programId, List<Statement> statements) {
    public Program {
        Objects.requireNonNull(programId, "programId");
        statements = List.copyOf(statements);
    }
}
