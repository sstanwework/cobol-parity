package cobolparity.engine;

/**
 * The engine has stopped a run before its end, because there is no result that could match GnuCOBOL's. The output up to
 * that point is written. docs/adr/0007-control-flow.md gives the reasons for the limits of a run, and
 * docs/adr/0008-records-and-tables.md those for references.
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

    /**
     * @param reference the reference as it is written, more or less
     * @param first the first byte it takes, counted from 1 in its record
     * @param last the last byte it takes
     * @param size the size of its record
     * @param line the line of the statement that uses it
     */
    static RunStoppedException outsideItsRecord(String reference, long first, long last, int size, int line) {
        return new RunStoppedException("stopped at line " + line + ", because " + reference + " takes bytes " + first
                + " to " + last + " of a record of " + size + ", and GnuCOBOL's result depends on memory it does not own");
    }

    /** @param line the line of the statement that uses the reference */
    static RunStoppedException tooFarForThirtyTwoBits(String reference, int line) {
        return new RunStoppedException("stopped at line " + line + ", because " + reference
                + " lies further from its record than GnuCOBOL can count in 32 bits");
    }

    /** @param line the line of the statement that uses the reference */
    static RunStoppedException negativeLength(String reference, long length, int line) {
        return new RunStoppedException("stopped at line " + line + ", because " + reference + " has the length "
                + length + ", and GnuCOBOL reads memory it does not own with that");
    }

    /**
     * @param reference the reference modification as it is written, more or less
     * @param length its length now
     * @param size the length of its item
     * @param line the line of the MOVE
     */
    static RunStoppedException literalPastItsItem(String reference, long length, int size, int line) {
        return new RunStoppedException("stopped at line " + line + ", because " + reference + " is " + length
                + " bytes long, more than its item of " + size + ", and GnuCOBOL takes the bytes of a literal beyond"
                + " that from memory it does not own");
    }

    /** @param line the line of the MOVE */
    static RunStoppedException overlappingMove(String sender, String receiver, int line) {
        return new RunStoppedException("stopped at line " + line + ", because " + sender + " and " + receiver
                + " share bytes, and GnuCOBOL's result depends on the order in which it moves a number");
    }
}
