package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * Changes each receiver by the same operand: {@code ADD operand TO receiver...} and
 * {@code SUBTRACT operand FROM receiver...}. The receiver is the left side of the operation.
 *
 * <p>When the operand is a single item it is read again for each receiver, so a receiver that is also the operand
 * has its new value from then on. When it is an {@link Operation} it is worked out once, before the first receiver
 * is stored.
 *
 * @param operand a literal, an item, or the sum of several
 * @param receivers the changed items in source order, at least one
 * @param line the 1-based source line of the verb
 */
public record Update(
        Operator operator, Expression operand, List<Receiver> receivers, SizeErrorPhrases phrases, int line)
        implements ArithmeticStatement {
    public Update {
        Objects.requireNonNull(operator, "operator");
        Objects.requireNonNull(operand, "operand");
        receivers = List.copyOf(receivers);
        Objects.requireNonNull(phrases, "phrases");
    }
}
