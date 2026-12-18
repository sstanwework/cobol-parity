package cobolparity.oracle;

import java.util.Optional;

/**
 * What GnuCOBOL made of one program in a batch.
 *
 * @param compilerMessages everything {@code cobc} wrote, warnings included
 * @param run what the program did, or empty if it did not compile
 */
public record BatchResult(String compilerMessages, Optional<ProgramResult> run) {}
