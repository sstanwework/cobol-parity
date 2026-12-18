package cobolparity.oracle;

/** GnuCOBOL does not compile the program, so there is no reference output for it. */
public final class RejectedByOracleException extends Exception {
    private static final long serialVersionUID = 1L;

    RejectedByOracleException(String compilerMessages) {
        super("GnuCOBOL does not compile this program: " + compilerMessages);
    }
}
