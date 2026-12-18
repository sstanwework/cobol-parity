package cobolparity.oracle.coverage;

import cobolparity.ir.DataItem;
import cobolparity.ir.Program;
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
