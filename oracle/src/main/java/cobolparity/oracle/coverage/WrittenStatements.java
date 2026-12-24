package cobolparity.oracle.coverage;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Choice;
import cobolparity.ir.Compute;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.Display;
import cobolparity.ir.DivideWithRemainder;
import cobolparity.ir.Expression;
import cobolparity.ir.Initialize;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Move;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Update;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How the arithmetic statements are written. Some rules are about words that leave no trace in the compiled program:
 * {@code ADD A B GIVING C} and {@code COMPUTE C = A + B} are the same there.
 */
final class WrittenStatements {
    /** A verb with everything up to the next one. None of these words can be a name. */
    private static final Pattern STATEMENT = words(
            "(ADD|SUBTRACT|MULTIPLY|DIVIDE|COMPUTE)(?:(?!" + words("(ADD|SUBTRACT|MULTIPLY|DIVIDE|COMPUTE|DISPLAY|MOVE"
                    + "|SET|IF|EVALUATE|CONTINUE|STOP|PERFORM|GO|EXIT)") + ").)*");
    private static final Pattern GIVING = words("GIVING");
    private static final Pattern REMAINDER_ROUNDED = words("REMAINDER\\s+\\S+\\s+ROUNDED");
    /** Two or more operands, then one more behind FROM. */
    private static final Pattern SEVERAL_SUBTRACTED =
            words("SUBTRACT(\\s+(?!FROM\\b)\\S+){2,}\\s+FROM\\s+\\S+\\s+GIVING");
    /** Something behind a plus or minus, in parentheses or not, and then an operator that comes first. */
    private static final Pattern NEEDS_ORDER = Pattern.compile("[+-]\\s*([A-Z0-9.-]+|\\([^()]*\\))\\s*[*/]");
    /** An operator or parenthesis right beside something else. */
    private static final Pattern TIGHT = Pattern.compile("[*/=(][^ ]|[^ ][*/=)]");

    private final Map<Statement, String> texts = new IdentityHashMap<>();

    /** The statements for which GnuCOBOL's compiler works something out. */
    private final Set<Statement> workedOut = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * @param code the text of the PROCEDURE DIVISION without literals and comments
     * @param unfolded the same program, with the operations on two literals left in it
     */
    WrittenStatements(String code, Program program, Program unfolded) {
        List<String> written = new ArrayList<>();
        Matcher matcher = STATEMENT.matcher(code.toUpperCase(Locale.ROOT));
        while (matcher.find()) {
            written.add(matcher.group());
        }
        List<ArithmeticStatement> compiled = arithmetic(program);
        List<ArithmeticStatement> left = arithmetic(unfolded);
        for (int i = 0; i < compiled.size(); i++) {
            if (!expression(compiled.get(i)).equals(expression(left.get(i)))) {
                workedOut.add(compiled.get(i));
            }
        }
        for (int i = 0; i < Math.min(written.size(), compiled.size()); i++) {
            if (fits(compiled.get(i), written.get(i))) {
                texts.put(compiled.get(i), written.get(i));
            }
        }
    }

    private static Pattern words(String words) {
        return Pattern.compile("(?<![A-Z0-9-])" + words + "(?![A-Z0-9-])", Pattern.DOTALL);
    }

    /** The arithmetic statements in source order. The steps of VARYING are not written as such. */
    private static List<ArithmeticStatement> arithmetic(Program program) {
        List<ArithmeticStatement> found = new ArrayList<>();
        collect(program.statements(), found);
        program.procedures().forEach(procedure -> collect(procedure.statements(), found));
        return found;
    }

    private static void collect(List<Statement> statements, List<ArithmeticStatement> found) {
        for (Statement statement : statements) {
            switch (statement) {
                case ArithmeticStatement arithmetic -> {
                    found.add(arithmetic);
                    List<Statement> first = arithmetic.phrases().onSizeError();
                    List<Statement> second = arithmetic.phrases().notOnSizeError();
                    // The compiled program does not say which one is written first.
                    boolean turned = !first.isEmpty() && !second.isEmpty()
                            && second.getFirst().line() < first.getFirst().line();
                    collect(turned ? second : first, found);
                    collect(turned ? first : second, found);
                }
                case Choice choice -> {
                    choice.branches().forEach(branch -> collect(branch.statements(), found));
                    collect(choice.otherwise(), found);
                }
                case InlinePerform perform -> collect(perform.statements(), found);
                case Display display -> {}
                case Move move -> {}
                case Initialize initialize -> {}
                case ControlStatement control -> {}
                case Continue nothing -> {}
                case StopRun stop -> {}
            }
        }
    }

    /** The only part of a statement that can have operations in it. */
    private static Expression expression(ArithmeticStatement statement) {
        return switch (statement) {
            case Compute compute -> compute.expression();
            case Update update -> update.operand();
            case DivideWithRemainder divide -> divide.dividend();
        };
    }

    /**
     * Whether the text can be that of the statement. It cannot if both phrases stand on one line, the NOT one first.
     */
    private static boolean fits(ArithmeticStatement statement, String text) {
        boolean giving = GIVING.matcher(text).find();
        return switch (statement) {
            case Compute compute -> giving || text.startsWith("COMPUTE");
            case Update update -> !giving && text.startsWith(update.operator().name());
            case DivideWithRemainder divide -> giving && text.contains("REMAINDER");
        };
    }

    private String text(ArithmeticStatement statement) {
        return texts.getOrDefault(statement, "");
    }

    /** Whether GnuCOBOL's compiler works out an operation on two literals in the statement. */
    boolean hasWorkedOut(ArithmeticStatement statement) {
        return workedOut.contains(statement);
    }

    boolean hasGiving(ArithmeticStatement statement) {
        return GIVING.matcher(text(statement)).find();
    }

    boolean roundsRemainder(ArithmeticStatement statement) {
        return REMAINDER_ROUNDED.matcher(text(statement)).find();
    }

    boolean subtractsSeveral(ArithmeticStatement statement) {
        return SEVERAL_SUBTRACTED.matcher(text(statement)).find();
    }

    /** Whether an operator comes before one that stands in front of it. */
    boolean needsOrder(ArithmeticStatement statement) {
        return NEEDS_ORDER.matcher(text(statement)).find();
    }

    /** Whether a formula has an operator or parenthesis without a space beside it. */
    boolean isTight(ArithmeticStatement statement) {
        return text(statement).startsWith("COMPUTE") && TIGHT.matcher(text(statement)).find();
    }
}
