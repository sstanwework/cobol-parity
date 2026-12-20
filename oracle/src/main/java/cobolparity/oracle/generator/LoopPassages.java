package cobolparity.oracle.generator;

import java.util.List;
import java.util.function.Supplier;

/**
 * Passages about inline loops. They need no paragraphs.
 *
 * <p>A passage can run again after other statements have changed its items. So each loop gets its numbers directly in
 * front of it, or it might not end.
 */
final class LoopPassages extends PassageWriter {
    /** The most steps that one of them takes. */
    static final int MOST_STEPS = 60;

    LoopPassages(Choices choices, NumberChoices literals, Stock stock) {
        super(choices, literals, stock);
    }

    @Override
    List<Supplier<String>> families() {
        return List.of(
                this::changedCount, this::strangeCounts, this::settledBefore, this::steps, this::severalLevels,
                this::exits);
    }

    /** One count changes while its loop runs, and one is nothing to count with. */
    private String changedCount() {
        String changed = item(oneOf("9", "9(2)", "S9(2)"));
        String none = item(oneOf("9(2)", "S9(2)"));
        String sum = item("9(4)");
        return lines(
                "MOVE", choices.between(1, 3) + "", "TO", changed, sum,
                "PERFORM", changed, "TIMES ADD", choices.between(1, 2) + "", "TO", changed, sum, "END-PERFORM",
                "MOVE", quoted(" " + choices.between(1, 9)), "TO", none,
                "PERFORM", none, "TIMES ADD 100 TO", sum, "END-PERFORM",
                "DISPLAY", changed, sum);
    }

    /** No pass at all, and a count that is longer than 64 bits. */
    private String strangeCounts() {
        String sum = item("9(4)");
        String none = item(oneOf("9", "S9(3)"));
        String longCount = item(oneOf("9(20)", "S9(20)", "9(21)"));
        return lines(
                "MOVE 0 TO", sum, none,
                // 18446744073709551616 is the first number that does not fit into 64 bits.
                "MOVE 1844674407370955161" + choices.between(7, 9), "TO", longCount,
                "PERFORM", oneOf(none, none, "0"), "TIMES ADD 1 TO", sum, "END-PERFORM",
                "PERFORM", longCount, "TIMES ADD 10 TO", sum, "END-PERFORM",
                "DISPLAY", sum);
    }

    /** The conditions are true from the start, so it matters when they are tested. */
    private String settledBefore() {
        String item = item("9");
        String sum = item("9(3)");
        int value = choices.between(2, 9);
        String condition = lines(item, oneOf(">", "NOT ="), choices.between(0, 1) + "");
        return lines(
                "MOVE", value + "", "TO", item, sum,
                "PERFORM", oneOf("", "TEST BEFORE", "WITH TEST BEFORE"), "UNTIL", condition,
                "ADD 1 TO", sum, "MOVE 1 TO", item, "END-PERFORM",
                "PERFORM", oneOf("TEST AFTER", "WITH TEST AFTER"), "UNTIL", condition,
                "ADD 10 TO", sum, "END-PERFORM",
                "DISPLAY", sum);
    }

    /** The first loop ends only if its item starts again behind the 9. The second one changes its own step. */
    private String steps() {
        String item = item("9");
        String step = item(oneOf("9", "9(2)"));
        return lines(
                "PERFORM VARYING", item, "FROM", choices.between(7, 9) + "", "BY 1 UNTIL", item, "=",
                choices.between(0, 3) + "", "DISPLAY", item, "END-PERFORM",
                "MOVE 1 TO", step,
                "PERFORM", oneOf("TEST AFTER", "WITH TEST AFTER"),
                "VARYING", item, "FROM", choices.between(0, 1) + "", "BY", step, "UNTIL", item, "> 3",
                "ADD 1 TO", step, "END-PERFORM",
                "DISPLAY", item, step);
    }

    private String severalLevels() {
        String outer = item("9");
        String inner = item("9(2)");
        int high = choices.between(2, 3);
        String loop = lines(
                "PERFORM VARYING", outer, "FROM 1 BY 1 UNTIL", outer, "> 2",
                "AFTER", inner, "FROM", oneOf("1", outer), "BY 1 UNTIL", inner, ">", high + "");
        return lines(
                loop, "DISPLAY", outer, inner, "END-PERFORM",
                "DISPLAY", outer, inner,
                loop, "IF", inner, "=", high + "", "EXIT PERFORM END-IF END-PERFORM",
                "DISPLAY", outer, inner);
    }

    /** Both ways out of a pass, with a loop around them that has to go on. */
    private String exits() {
        String item = item("9");
        int first = choices.between(1, 2);
        String next = lines("IF", item, "=", first + "", "EXIT PERFORM CYCLE END-IF");
        String leave = lines("IF", item, "=", first + 1 + "", "EXIT PERFORM END-IF");
        return lines(
                oneOf("PERFORM", "PERFORM 2 TIMES"),
                "PERFORM VARYING", item, "FROM 1 BY 1 UNTIL", item, "> 3",
                oneOf(lines(next, "DISPLAY", item, leave), lines(next, leave, "DISPLAY", item)),
                "END-PERFORM",
                "DISPLAY", letter(), item,
                "END-PERFORM");
    }
}
