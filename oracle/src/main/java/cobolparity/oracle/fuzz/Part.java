package cobolparity.oracle.fuzz;

import java.util.ArrayList;
import java.util.List;

/** A stretch of a list or text, for trying what happens without it. */
record Part(int from, int to) {

    /** All of it, then its halves, then its quarters, and at last each single element. */
    static List<Part> allOf(int length) {
        List<Part> parts = new ArrayList<>();
        for (int size = length; size > 0; size = size == 1 ? 0 : (size + 1) / 2) {
            for (int from = 0; from < length; from += size) {
                parts.add(new Part(from, Math.min(from + size, length)));
            }
        }
        return parts;
    }

    /** A list may be shorter than the part says, as the one with the looks often is. */
    <T> List<T> removedFrom(List<T> list) {
        List<T> rest = new ArrayList<>(list.subList(0, Math.min(from, list.size())));
        rest.addAll(list.subList(Math.min(to, list.size()), list.size()));
        return rest;
    }

    String removedFrom(String text) {
        return text.substring(0, from) + text.substring(to);
    }

    Part movedBy(int distance) {
        return new Part(from + distance, to + distance);
    }
}
