package cobolparity.oracle;

/** The oracle could not do its job: it is missing, the wrong version, or a command failed. */
public final class OracleException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public OracleException(String message) {
        super(message);
    }

    public OracleException(String message, Throwable cause) {
        super(message, cause);
    }
}
