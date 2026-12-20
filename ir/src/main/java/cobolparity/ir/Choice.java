package cobolparity.ir;

import java.util.List;

/**
 * {@code IF} or {@code EVALUATE}. Runs the statements of the first branch whose condition is true. After a branch that
 * {@linkplain Branch#goesOn goes on}, it looks for another one among those behind it.
 *
 * @param branches in the order in which they are tried, at least one. An IF has one
 * @param otherwise the statements to run when no branch does: those of ELSE or WHEN OTHER, or none
 * @param line the 1-based source line of the verb
 */
public record Choice(List<Branch> branches, List<Statement> otherwise, int line) implements Statement {
    public Choice {
        branches = List.copyOf(branches);
        otherwise = List.copyOf(otherwise);
    }
}
