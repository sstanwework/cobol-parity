package cobolparity.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * How a run goes on: from which step, with which bytes in its items, which PERFORMs open, and how many passes left for
 * its loops with TIMES. A changed one shows what would come of the run if something had been done in another way.
 *
 * @param position a number in the list of steps. The step behind it has the next number
 * @param storage the bytes of the records, one record after the other in source order. They are never changed
 * @param performs the open PERFORMs, the newest last
 * @param counters the passes left for each loop, by the number of its counter
 */
public record Detour(int position, byte[] storage, List<OpenPerform> performs, List<Long> counters) {
    public Detour {
        performs = List.copyOf(performs);
        counters = List.copyOf(counters);
    }

    public Detour at(int position) {
        return new Detour(position, storage, performs, counters);
    }

    public Detour holding(byte[] storage) {
        return new Detour(position, storage, performs, counters);
    }

    public Detour withPerforms(List<OpenPerform> performs) {
        return new Detour(position, storage, performs, counters);
    }

    public Detour withCounters(List<Long> counters) {
        return new Detour(position, storage, performs, counters);
    }

    /** @param counter the number of the counter of a loop */
    public Detour withCounter(int counter, long passesLeft) {
        List<Long> changed = new ArrayList<>(counters);
        changed.set(counter, passesLeft);
        return withCounters(changed);
    }
}
