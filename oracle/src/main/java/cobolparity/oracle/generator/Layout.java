package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.When;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Draws looks. Some programs are plain, some have a few odd places, and some are odd throughout. */
final class Layout {
    private final Choices choices;
    /** One token in this many is laid out oddly, or 0 for none. */
    private final int oddOneIn;
    private final Look.Letters letters;

    Layout(Choices choices) {
        this.choices = choices;
        this.oddOneIn = choices.pick(List.of(0, 12, 3));
        this.letters = choices.oneIn(2) ? Look.Letters.UPPER : choices.pick(List.of(Look.Letters.values()));
    }

    List<Look> looks(int count) {
        if (oddOneIn == 0) {
            return List.of();
        }
        List<Look> looks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            looks.add(choices.oneIn(oddOneIn)
                    ? odd()
                    : new Look(0, 0, choices.oneIn(3), letters, false, 12, false, List.of(), "", ""));
        }
        return looks;
    }

    /** For a literal that starts on the line whether it fits or not. */
    Look torn(int continuationColumn, boolean dropsSpaces) {
        return new Look(
                0, choices.below(5), false, letters, true, continuationColumn, dropsSpaces, List.of(), "", "");
    }

    private Look odd() {
        boolean newLine = choices.oneIn(4);
        return new Look(
                newLine ? choices.between(8, 72) : 0,
                choices.oneIn(3) ? choices.between(10, 50) : choices.between(0, 4),
                choices.oneIn(3),
                choices.oneIn(3) ? choices.pick(List.of(Look.Letters.values())) : letters,
                !choices.oneIn(3),
                continuationColumn(),
                choices.oneIn(2),
                newLine && choices.oneIn(3) ? wholeLines() : List.of(),
                newLine && choices.oneIn(3) ? sequence() : "",
                newLine && choices.oneIn(3) ? beyond() : "");
    }

    /** Mostly on the left, and now and then so far on the right that only a few characters fit. */
    private int continuationColumn() {
        return switch (choices.below(6)) {
            case 0 -> choices.between(8, 71);
            case 1 -> choices.between(68, 71);
            default -> choices.between(8, 14);
        };
    }

    private String sequence() {
        return choices.oneIn(2)
                ? String.format(Locale.ROOT, "%06d", choices.below(1_000_000))
                : printable(choices.between(1, 6));
    }

    private String beyond() {
        return printable(choices.oneIn(15) ? choices.between(440, 600) : choices.between(1, 12));
    }

    private String printable(int length) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append((char) choices.between(' ', '~'));
        }
        return text.toString();
    }

    /** Up to three comment lines and blank lines. */
    List<String> wholeLines() {
        List<String> lines = new ArrayList<>();
        if (oddOneIn == 0) {
            return lines;
        }
        for (int i = choices.below(4); i > 0; i--) {
            lines.add(switch (choices.below(5)) {
                case 0 -> "";
                case 1 -> " ".repeat(choices.between(1, 90));
                case 2 -> sequence();
                case 3 -> "      " + choices.pick("*/") + printable(choices.between(0, 80));
                default -> "      * " + printable(choices.between(1, 60));
            });
        }
        return lines;
    }

    // How many tokens a statement has

    /** Looks for at least as many tokens as the statement has itself, without the statements inside of it. */
    List<Look> looksFor(SourceStatement statement) {
        if (statement instanceof SourceStatement.Exit exit && !exit.part().isEmpty() && choices.oneIn(4)) {
            // EXIT stands at the end of a line, where it could be taken for a statement of its own.
            Look newLine = new Look(choices.between(8, 60), 0, false, letters, false, 12, false, List.of(), "", "");
            return List.of(Look.PLAIN, newLine);
        }
        return looks(switch (statement) {
            case SourceStatement.Display display -> display.operands().size() + 5;
            case SourceStatement.Move move -> move.receivers().size() + 5;
            case SourceStatement.Initialize initialize -> initialize.operands().size() + 3;
            case Arithmetic arithmetic -> tokens(arithmetic);
            case SourceStatement.If choice -> tokens(choice.condition()) + 4;
            case Evaluate evaluate -> tokens(evaluate);
            case SourceStatement.Set set ->
                2 + set.settings().stream().mapToInt(setting -> setting.names().size() + 2).sum();
            case SourceStatement.Perform perform -> 8 + tokens(perform.loop());
            case SourceStatement.InlinePerform perform -> 3 + tokens(perform.loop());
            case SourceStatement.GoTo jump -> 6 + 3 * jump.targets().size();
            case SourceStatement.Exit exit -> 5;
            case SourceStatement.Continue nothing -> 2;
            case SourceStatement.Stop stop -> 3;
        });
    }

    private static int tokens(SourceLoop loop) {
        // The words around each condition, and those of TEST or TIMES.
        return 4 + loop.conditions().stream().mapToInt(condition -> 7 + tokens(condition)).sum();
    }

    private static int tokens(Evaluate evaluate) {
        int tokens = 4 + 2 * evaluate.subjects().size() + tokens(evaluate.subjects());
        for (When when : evaluate.whens()) {
            for (List<Selection> objects : when.alternatives()) {
                tokens += 2 * objects.size() + tokens(objects);
            }
        }
        return tokens;
    }

    /** At least as many as the statement has itself, without the statements in its phrases. */
    private static int tokens(Arithmetic statement) {
        int calculation = switch (statement.calculation()) {
            case Calculation.Listing listing -> listing.operands().size() + 5;
            // Each part comes with an operator or with parentheses.
            case Calculation.Computed computed -> 3 * parts(computed.formula());
        };
        return 1 + calculation + 2 * statement.receivers().size() + 4 * statement.phrases().size() + 2;
    }

    /** At least as many as the condition has. */
    private static int tokens(SourceCondition condition) {
        int tokens = switch (condition) {
            case SourceCondition.Relation relation -> relation.operator().split(" ").length;
            case SourceCondition.Test test -> test.words().split(" ").length;
            case SourceCondition.Distributed distributed -> 2 + distributed.operator().split(" ").length;
            case SourceCondition.Name name -> 1;
            case SourceCondition.Negated negated -> 3;
            case SourceCondition.Grouped grouped -> 2;
            case SourceCondition.Joined joined -> 5;
        };
        for (Formula side : condition.sides()) {
            tokens += 3 * parts(side);
        }
        for (SourceCondition part : condition.parts()) {
            tokens += tokens(part);
        }
        return tokens;
    }

    private static int tokens(List<Selection> selections) {
        return selections.stream().mapToInt(selection -> switch (selection) {
            case Selection.Any any -> 1;
            case Selection.Truth truth -> 1;
            case Selection.Whole whole -> tokens(whole.condition());
            case Selection.Values values ->
                2 + 3 * parts(values.low()) + values.high().map(Layout::parts).orElse(0) * 3;
        }).sum();
    }

    private static int parts(Formula formula) {
        return 1 + formula.parts().stream().mapToInt(Layout::parts).sum();
    }
}
