package cobolparity.ir;

import java.util.List;

/**
 * {@code INITIALIZE item...} without a phrase.
 *
 * @param items the items in source order, at least one
 * @param line the 1-based source line of the verb
 */
public record Initialize(List<DataReference> items, int line) implements Statement {
    public Initialize {
        items = List.copyOf(items);
    }
}
