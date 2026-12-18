package cobolparity.oracle;

/**
 * What a COBOL program produced. This is what the two sides are compared on.
 *
 * @param stdout everything the program wrote to standard output
 * @param exitCode the exit code of the run
 */
public record ProgramResult(byte[] stdout, int exitCode) {}
