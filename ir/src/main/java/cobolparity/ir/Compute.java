package cobolparity.ir;

import java.util.List;
import java.util.Objects;

/**
 * Works out one result and stores it in each receiver, such as {@code ADD A B GIVING C}.
 *
 * @param receivers the receiving items in source order, at least one
 * @param line the 1-based source line of the verb
 */
public record Compute(Expression expression, List<Receiver> receivers, SizeErrorPhrases phrases, int line)
        implements ArithmeticStatement {
    public Compute {
        Objects.requireNonNull(expression, "expression");
        receivers = List.copyOf(receivers);
        Objects.requireNonNull(phrases, "phrases");
    }
}
