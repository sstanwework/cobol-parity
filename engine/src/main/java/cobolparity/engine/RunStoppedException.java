package cobolparity.engine;

/**
 * The engine has stopped a run before its end, because there is no result that could match GnuCOBOL's. The output up to
 * that point is written. docs/adr/0007-control-flow.md gives the reasons for each limit.
 */
public final class RunStoppedException extends RuntimeException {
    private static final long serialVersionUID = 1;

    private RunStoppedException(String message) {
        super(message);
    }

    /** @param line the line of the last statement that has begun */
    static RunStoppedException tooManySteps(long maxSteps, int line) {
        return new RunStoppedException(
                "stopped at line " + line + " after " + maxSteps + " steps, because the program may never end");
    }

    /** @param line the line of the PERFORM that would be one too many */
    static RunStoppedException tooManyPerforms(int max, int line) {
        return new RunStoppedException(
                "stopped at line " + line + ", because " + max + " PERFORMs are open, the most that GnuCOBOL can hold");
    }
}
