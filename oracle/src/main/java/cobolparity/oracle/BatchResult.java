package cobolparity.oracle;

import java.util.List;
import java.util.Optional;

/**
 * What GnuCOBOL made of one program in a batch.
 *
 * @param compilerMessages everything {@code cobc} wrote, warnings included
 * @param run what the program did, or empty if it did not compile or was stopped
 * @param stopped whether it compiled, but had to be stopped because of the time it took or of what it wrote
 */
public record BatchResult(String compilerMessages, Optional<ProgramResult> run, boolean stopped) {
    /** For a program that was not stopped. */
    public BatchResult(String compilerMessages, Optional<ProgramResult> run) {
        this(compilerMessages, run, false);
    }

    /**
     * The warnings that are about generated C code, not about the COBOL program. The one about
     * _FORTIFY_SOURCE comes with every build and means nothing.
     */
    public List<String> cCompilerWarnings() {
        return compilerMessages.lines()
                .filter(line -> line.contains("warning:"))
                .filter(line -> !line.startsWith("prog.cbl:"))
                .filter(line -> !line.contains("\"_FORTIFY_SOURCE\" redefined"))
                .toList();
    }
}
