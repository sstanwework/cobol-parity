package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * {@code MOVE sender TO receiver...}.
 *
 * @param sender the sending operand
 * @param receivers the receiving items in source order, at least one; the sender can be among them
 * @param line the 1-based source line of the MOVE verb
 */
public record Move(Sender sender, List<DataReference> receivers, int line) implements Statement {
    public Move {
        Objects.requireNonNull(sender, "sender");
        receivers = List.copyOf(receivers);
    }
}
