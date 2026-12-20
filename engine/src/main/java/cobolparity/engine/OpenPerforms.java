package cobolparity.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The PERFORMs of paragraphs and sections that have not returned yet. Only the newest one can return.
 * docs/adr/0007-control-flow.md says what follows from that.
 */
final class OpenPerforms {
    /** GnuCOBOL has room for this many. It does not check for more, and overwrites other memory then. */
    static final int MAX = 254;

    private final List<OpenPerform> performs;

    /** @param performs those that are open already, the newest last */
    OpenPerforms(List<OpenPerform> performs) {
        this.performs = new ArrayList<>(performs);
    }

    void open(OpenPerform perform) {
        if (performs.size() == MAX) {
            throw RunStoppedException.tooManyPerforms(MAX, perform.statement().line());
        }
        performs.add(perform);
    }

    /** Closes the newest PERFORM if its range ends at {@code end}. Returns the position that comes next. */
    int next(int end) {
        if (performs.isEmpty() || performs.getLast().end() != end) {
            return end + 1;
        }
        return performs.removeLast().back();
    }

    /** A copy, the newest last. */
    List<OpenPerform> all() {
        return List.copyOf(performs);
    }
}
