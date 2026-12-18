package cobolparity.ir;

import java.util.List;

/**
 * {@code DISPLAY operand... [[WITH] NO ADVANCING]}.
 *
 * @param operands the operands in source order, at least one
 * @param advancing false when the statement says NO ADVANCING
 * @param line the 1-based source line of the DISPLAY verb
 */
public record Display(List<Operand> operands, boolean advancing, int line) implements Statement {
    public Display {
        operands = List.copyOf(operands);
    }
}
