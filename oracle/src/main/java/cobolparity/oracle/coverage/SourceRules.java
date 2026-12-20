package cobolparity.oracle.coverage;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Choice;
import cobolparity.ir.Compute;
import cobolparity.ir.Continue;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.DivideWithRemainder;
import cobolparity.ir.Expression;
import cobolparity.ir.Move;
import cobolparity.ir.Negation;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operation;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Update;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Finds the rules that are about how a program is written down. The program is known to be accepted. */
final class SourceRules {
    private static final int LAST_COLUMN = 72;
    private static final int LONG_LINE = 512;
    private static final int LONGEST_LITERAL = 8191;
    private static final int LONGEST_NAME = 63;
    private static final List<String> FREE_WORDS = List.of("CONSOLE", "PRINTER", "MAX");
    /** A count with a zero in front, or a count behind a run of symbols. */
    private static final Pattern PICTURE_COUNT = Pattern.compile("[X9]\\(0|XX\\(|99\\(", Pattern.CASE_INSENSITIVE);
    private static final Pattern GIVING = word("GIVING");
    private static final Pattern REMAINDER_ROUNDED = word("REMAINDER\\s+\\S+\\s+ROUNDED");
    /** Two or more operands, then one more behind FROM. */
    private static final Pattern SUBTRACT_SEVERAL =
            word("SUBTRACT(\\s+(?!FROM\\b)\\S+){2,}\\s+FROM\\s+\\S+\\s+GIVING");
    /** An operator or parenthesis right beside something else. These characters only occur in formulas. */
    private static final Pattern TIGHT_FORMULA = Pattern.compile("[*/=(][^ ]|[^ ][*/=)]");
    /** Between the parts of a formula, and between words. A sign can also be a part of a number. */
    private static final Pattern BETWEEN_TOKENS = Pattern.compile("[ +*/=()]+");
    private static final Pattern NUMBER = Pattern.compile("-?[0-9]*\\.?[0-9]+\\.?");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9-]+");

    private final Set<Rule> rules;
    /** The program text without literals, comments and text outside columns 8-72. */
    private final StringBuilder code = new StringBuilder();
    /** The delimiter of the literal being read, or 0. */
    private char open;
    private int literalLength;

    private SourceRules(Set<Rule> rules) {
        this.rules = rules;
    }

    static void find(byte[] source, Program program, Set<Rule> rules) {
        SourceRules found = new SourceRules(rules);
        new String(source, StandardCharsets.US_ASCII).lines().forEach(found::line);
        if (PICTURE_COUNT.matcher(found.code).find()) {
            rules.add(Rule.PICTURE_COUNT);
        }
        found.names(program);
        found.arithmetic(program);
    }

    private static Pattern word(String words) {
        return Pattern.compile("(?<![A-Z0-9-])" + words + "(?![A-Z0-9-])", Pattern.CASE_INSENSITIVE);
    }

    private void arithmetic(Program program) {
        String statements = code.substring(upper(code.toString()).indexOf("PROCEDURE"));
        addIf(GIVING.matcher(statements).find(), Rule.GIVING);
        addIf(SUBTRACT_SEVERAL.matcher(statements).find(), Rule.SUBTRACT_ONE_BY_ONE);
        addIf(REMAINDER_ROUNDED.matcher(statements).find(), Rule.REMAINDER_NOT_ROUNDED);
        addIf(TIGHT_FORMULA.matcher(statements).find(), Rule.COMPUTE_SPACING);
        // The compiler puts one number in the place of two.
        long written = BETWEEN_TOKENS.splitAsStream(statements).filter(NUMBER.asMatchPredicate()).count();
        addIf(written > literals(program.statements()), Rule.COMPUTE_CONSTANTS);
    }

    /** How many numeric literals the statements have, counting those in SIZE ERROR phrases. */
    private static long literals(List<Statement> statements) {
        return statements.stream().mapToLong(statement -> switch (statement) {
            case Display display -> display.operands().stream().filter(NumericLiteral.class::isInstance).count();
            case Move move -> move.sender() instanceof NumericLiteral ? 1 : 0;
            case ArithmeticStatement arithmetic -> literalsIn(arithmetic)
                    + literals(arithmetic.phrases().onSizeError())
                    + literals(arithmetic.phrases().notOnSizeError());
            case Choice choice -> literals(choice.otherwise())
                    + choice.branches().stream().mapToLong(branch -> literals(branch.statements())).sum();
            case Continue nothing -> 0;
            case StopRun stop -> 0;
        }).sum();
    }

    private static long literalsIn(ArithmeticStatement statement) {
        return switch (statement) {
            case Compute compute -> literalsIn(compute.expression());
            case Update update -> literalsIn(update.operand());
            case DivideWithRemainder divide -> literalsIn(divide.dividend()) + literalsIn(divide.divisor());
        };
    }

    private static long literalsIn(Expression expression) {
        return switch (expression) {
            case NumericLiteral literal -> 1;
            case DataReference item -> 0;
            case Negation negation -> literalsIn(negation.operand());
            case Operation operation -> literalsIn(operation.left()) + literalsIn(operation.right());
        };
    }

    private void line(String raw) {
        boolean code = raw.length() > 7 && (raw.charAt(6) == ' ' || raw.charAt(6) == '-');
        if (!code || open == 0 && raw.substring(7, Math.min(raw.length(), LAST_COLUMN)).isBlank()) {
            return;
        }
        if (raw.length() > LAST_COLUMN && !raw.substring(LAST_COLUMN).isBlank()) {
            rules.add(Rule.SOURCE_PAST_72);
        }
        if (raw.length() > LONG_LINE) {
            rules.add(Rule.SOURCE_LONG_LINE);
        }
        String text = raw.substring(0, Math.min(raw.length(), LAST_COLUMN));
        int start = 7;
        if (open != 0) {
            start = text.indexOf(open, 7);
            int column = start + 1;
            if (column < 12) {
                rules.add(Rule.SOURCE_AREA_A);
            }
            if (column == 71) {
                rules.add(Rule.SOURCE_COLUMN_71);
            }
            start++;
        }
        characters(text, start);
        code(' ');
        if (open != 0) {
            literalLength += LAST_COLUMN - text.length();
            if (text.length() < LAST_COLUMN) {
                rules.add(Rule.SOURCE_SHORT_LINE);
            } else if (text.endsWith(" ")) {
                rules.add(Rule.SOURCE_TRAILING_SPACES);
            }
        }
    }

    private void code(char c) {
        code.append(c);
    }

    private void characters(String text, int start) {
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (open == 0 && (c == '"' || c == '\'')) {
                open = c;
                literalLength = 0;
            } else if (open == 0) {
                code(c);
            } else if (c != open) {
                literalLength++;
            } else if (i + 1 < text.length() && text.charAt(i + 1) == open) {
                literalLength++;
                i++;
            } else {
                open = 0;
                if (literalLength == 0) {
                    rules.add(Rule.SOURCE_EMPTY_LITERAL);
                }
                if (literalLength == LONGEST_LITERAL) {
                    rules.add(Rule.SOURCE_LONGEST_LITERAL);
                }
            }
        }
    }

    private void names(Program program) {
        // How each word is spelled where it first occurs, by the word in capitals.
        Map<String, String> spelling = new HashMap<>();
        Map<String, Boolean> variants = new HashMap<>();
        WORD.matcher(code).results().map(result -> result.group()).forEach(word -> {
            String first = spelling.putIfAbsent(upper(word), word);
            if (first != null && !first.equals(word)) {
                variants.put(upper(word), true);
            }
        });
        for (DataItem item : program.workingStorage()) {
            String name = upper(item.name());
            addIf(FREE_WORDS.contains(name), Rule.NAME_FREE_WORD);
            addIf(name.length() == LONGEST_NAME, Rule.NAME_LONGEST);
            addIf(Character.isDigit(name.charAt(0)), Rule.NAME_DIGIT_FIRST);
            addIf(name.contains("--"), Rule.NAME_TWO_HYPHENS);
            addIf(name.equals(upper(program.programId())), Rule.NAME_OF_PROGRAM);
            addIf(variants.containsKey(name), Rule.NAME_CASE);
        }
    }

    private void addIf(boolean found, Rule rule) {
        if (found) {
            rules.add(rule);
        }
    }

    private static String upper(String word) {
        return word.toUpperCase(java.util.Locale.ROOT);
    }
}
