package cobolparity.engine;

/**
 * The PERFORMs of paragraphs and sections that have not returned yet. Only the newest one can return.
 * docs/adr/0007-control-flow.md says what follows from that.
 */
final class OpenPerforms {
    /** GnuCOBOL has room for this many. It does not check for more, and overwrites other memory then. */
    static final int MAX = 254;

    private final int[] ends = new int[MAX];
    private final int[] returns = new int[MAX];
    private int count;

    /**
     * @param end the position of the step that ends the range
     * @param back the position to go on with afterwards
     * @param line where the PERFORM stands
     */
    void open(int end, int back, int line) {
        if (count == MAX) {
            throw RunStoppedException.tooManyPerforms(MAX, line);
        }
        ends[count] = end;
        returns[count] = back;
        count++;
    }

    /** Closes the newest PERFORM if its range ends at {@code end}. Returns the position that comes next. */
    int next(int end) {
        if (count == 0 || ends[count - 1] != end) {
            return end + 1;
        }
        count--;
        return returns[count];
    }
}
