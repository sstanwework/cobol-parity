package cobolparity.oracle.coverage;

import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.ir.DataItem;
import cobolparity.ir.Procedure;
import cobolparity.ir.Program;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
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
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9-]+");
    private static final Pattern WORD_OR_SYMBOL = Pattern.compile(WORD + "|[^ ]");
    private static final Set<String> VERBS = Set.of(
            "ADD", "COMPUTE", "CONTINUE", "DISPLAY", "DIVIDE", "EVALUATE", "EXIT", "GO", "IF", "MOVE", "MULTIPLY",
            "PERFORM", "SET", "STOP", "SUBTRACT");
    /** Where area B starts, from 0. */
    private static final int AREA_B = 11;

    private final Findings findings;
    /** The program text without literals, comments and text outside columns 8-72. */
    private final StringBuilder code = new StringBuilder();
    /** The delimiter of the literal being read, or 0. */
    private char open;
    private int literalLength;

    private final List<String> lines;
    /** For rules that decide what a literal holds, the lines that would give it something else, by their index. */
    private final Map<Rule, Map<Integer, String>> otherLines = new EnumMap<>(Rule.class);
    private int index;
    /** The last word or symbol in front of the current line, in capitals. */
    private String lastPart = "";

    private SourceRules(byte[] source, Findings findings) {
        this.lines = new String(source, StandardCharsets.US_ASCII).lines().toList();
        this.findings = findings;
    }

    /** Returns the text of the PROCEDURE DIVISION without literals and comments. */
    static String find(byte[] source, Program program, Findings findings) {
        SourceRules found = new SourceRules(source, findings);
        for (found.index = 0; found.index < found.lines.size(); found.index++) {
            found.line(found.lines.get(found.index));
        }
        findings.addIf(PICTURE_COUNT.matcher(found.code).find(), Rule.PICTURE_COUNT);
        found.names(program);
        found.otherLines.forEach((rule, others) -> findings.addIf(rule, () -> found.matters(others)));
        return found.code.substring(upper(found.code.toString()).indexOf("PROCEDURE"));
    }

    /** Whether the program ends in another way with these lines. */
    private boolean matters(Map<Integer, String> others) {
        List<String> changed = new ArrayList<>(lines);
        others.forEach(changed::set);
        byte[] source = (String.join("\n", changed) + "\n").getBytes(StandardCharsets.US_ASCII);
        try {
            return findings.whatIf().differsFrom(Frontend.compile(source));
        } catch (UnsupportedFeatureException e) {
            return false;
        }
    }

    private void lineCouldBe(String other, Rule rule) {
        otherLines.computeIfAbsent(rule, key -> new TreeMap<>()).put(index, other);
    }

    private void line(String raw) {
        boolean isCode = raw.length() > 7 && (raw.charAt(6) == ' ' || raw.charAt(6) == '-');
        if (!isCode || open == 0 && raw.substring(7, Math.min(raw.length(), LAST_COLUMN)).isBlank()) {
            return;
        }
        if (raw.length() > LAST_COLUMN && !raw.substring(LAST_COLUMN).isBlank()) {
            findings.add(Rule.SOURCE_PAST_72);
        }
        if (raw.length() > LONG_LINE) {
            findings.add(Rule.SOURCE_LONG_LINE);
        }
        String text = raw.substring(0, Math.min(raw.length(), LAST_COLUMN));
        int start = 7;
        if (open == 0) {
            firstWord(text);
        }
        if (open != 0) {
            start = text.indexOf(open, 7);
            int column = start + 1;
            if (column < 12) {
                findings.add(Rule.SOURCE_AREA_A);
            }
            if (column == 71) {
                findings.add(Rule.SOURCE_COLUMN_71);
            }
            start++;
        }
        int length = code.length();
        characters(text, start);
        WORD_OR_SYMBOL.matcher(code.substring(length)).results().forEach(result -> lastPart = upper(result.group()));
        code(' ');
        if (open != 0) {
            literalLength += LAST_COLUMN - text.length();
            String visible = text.stripTrailing();
            lineCouldBe(
                    visible + "x".repeat(LAST_COLUMN - visible.length()),
                    text.length() < LAST_COLUMN ? Rule.SOURCE_SHORT_LINE : Rule.SOURCE_TRAILING_SPACES);
        }
    }

    private void firstWord(String text) {
        Matcher word = WORD.matcher(text);
        if (!word.find(7)) {
            return;
        }
        String first = upper(word.group());
        findings.addIf(word.start() < AREA_B && VERBS.contains(first), Rule.PROCEDURE_AREAS);
        findings.addIf(lastPart.equals("EXIT") && first.equals("PERFORM"), Rule.EXIT_PERFORM_ON_TWO_LINES);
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
                if (literalLength == 0 && text.length() < LAST_COLUMN) {
                    lineCouldBe(text.substring(0, i) + "x" + text.substring(i), Rule.SOURCE_EMPTY_LITERAL);
                }
                if (literalLength == LONGEST_LITERAL) {
                    findings.add(Rule.SOURCE_LONGEST_LITERAL);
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
            findings.addIf(FREE_WORDS.contains(name), Rule.NAME_FREE_WORD);
            findings.addIf(name.length() == LONGEST_NAME, Rule.NAME_LONGEST);
            findings.addIf(Character.isDigit(name.charAt(0)), Rule.NAME_DIGIT_FIRST);
            findings.addIf(name.contains("--"), Rule.NAME_TWO_HYPHENS);
            findings.addIf(name.equals(upper(program.programId())), Rule.NAME_OF_PROGRAM);
            findings.addIf(variants.containsKey(name), Rule.NAME_CASE);
        }
        for (Procedure procedure : program.procedures()) {
            String name = procedure.name();
            findings.addIf(name.length() == LONGEST_NAME, Rule.PROCEDURE_NAME_LONGEST);
            findings.addIf(name.chars().allMatch(Character::isDigit), Rule.PROCEDURE_NAME_DIGITS);
            findings.addIf(variants.containsKey(name), Rule.PROCEDURE_NAME_CASE);
            findings.addIf(startsInAreaB(procedure), Rule.PROCEDURE_AREAS);
        }
    }

    private boolean startsInAreaB(Procedure procedure) {
        String line = upper(lines.get(procedure.line() - 1));
        Matcher header = Pattern.compile("(?<![A-Z0-9-])" + procedure.name() + "(?= *(\\.| SECTION|$))").matcher(line);
        return header.find(7) && header.start() >= AREA_B;
    }

    private static String upper(String word) {
        return word.toUpperCase(java.util.Locale.ROOT);
    }
}
