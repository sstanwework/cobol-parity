package cobolparity.oracle.generator;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Takes source in fixed format apart. It is for programs that compile, so it checks nothing. */
final class SourceTokens {
    /** Program text ends here. */
    private static final int LAST_COLUMN = 72;
    private static final Pattern NUMBER = Pattern.compile("[+-]?(\\d+(\\.\\d+)?|\\.\\d+)(?![A-Za-z0-9-])");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9-]+");
    private static final Pattern SYMBOL = Pattern.compile("<=|>=|<>|[-+*/=<>().:]");
    /** Words that end a list of items, and cannot be the name of a paragraph. */
    private static final Set<String> RESERVED = Set.of(
            "ADD", "ADVANCING", "AFTER", "ALSO", "AND", "ANY", "ARE", "BY", "COMPUTE", "CONTINUE", "DEPENDING",
            "DISPLAY", "DIVIDE", "ELSE", "END-ADD", "END-COMPUTE", "END-DIVIDE", "END-EVALUATE", "END-IF",
            "END-MULTIPLY", "END-PERFORM", "END-SUBTRACT", "EQUAL", "EQUALS", "ERROR", "EVALUATE", "EXIT", "FALSE",
            "FROM", "GIVING", "GO", "GREATER", "IF", "IN", "INITIALIZE", "INTO", "IS", "LESS", "MOVE", "MULTIPLY",
            "NO", "NOT", "OF", "ON", "OR", "OTHER", "PERFORM", "REMAINDER", "ROUNDED", "RUN", "SECTION", "SET", "SIZE",
            "STOP", "SUBTRACT", "TEST", "THAN", "THEN", "THROUGH", "THRU", "TIMES", "TO", "TRUE", "UNTIL", "VARYING",
            "WHEN", "WITH", "NUMERIC", "ALPHABETIC", "ALPHABETIC-LOWER", "ALPHABETIC-UPPER", "POSITIVE", "NEGATIVE",
            "SPACE", "SPACES", "ZERO", "ZEROS", "ZEROES");

    enum Kind {
        WORD,
        NUMBER,
        /** An alphanumeric literal. */
        TEXT,
        PICTURE,
        /** An operator, a parenthesis or a period. */
        SYMBOL,
        /** Behind the last line. */
        END
    }

    /**
     * @param text as it is written, or what a literal stands for
     * @param quote the delimiter of a literal
     */
    record Token(Kind kind, String text, char quote) {
        String upper() {
            return text.toUpperCase(Locale.ROOT);
        }

        /** Whether this is the word or symbol, and not a literal with the same characters. */
        boolean is(String word) {
            return kind != Kind.TEXT && upper().equals(word);
        }
    }

    private final List<Token> tokens = new ArrayList<>();
    /** What a literal that is still open holds so far, and its delimiter. The delimiter is 0 if none is open. */
    private final StringBuilder literal = new StringBuilder();
    private char open;

    private SourceTokens() {}

    static List<Token> read(byte[] source) {
        SourceTokens reader = new SourceTokens();
        new String(source, StandardCharsets.US_ASCII).lines()
                .filter(line -> line.length() > 7 && (line.charAt(6) == ' ' || line.charAt(6) == '-'))
                .forEach(line -> reader.line(line.substring(7, Math.min(line.length(), LAST_COLUMN))));
        reader.add(Kind.END, "");
        return reader.tokens;
    }

    /** The same for a text without columns. */
    static List<Token> read(String text) {
        SourceTokens reader = new SourceTokens();
        reader.line(text);
        reader.add(Kind.END, "");
        return reader.tokens;
    }

    static boolean isReserved(Token word) {
        return RESERVED.contains(word.upper());
    }

    private void add(Kind kind, String text) {
        tokens.add(new Token(kind, text, '"'));
    }

    private void line(String text) {
        int pos = 0;
        if (open != 0) {
            int delimiter = text.indexOf(open);
            if (delimiter < 0) {
                // A blank line.
                return;
            }
            pos = literal(text, delimiter + 1);
        }
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (c == ' ') {
                pos++;
            } else if (c == '"' || c == '\'') {
                open = c;
                literal.setLength(0);
                pos = literal(text, pos + 1);
            } else if (isPictureNext() && !text.substring(pos).matches("(?i)IS( .*)?")) {
                int space = text.indexOf(' ', pos);
                String picture = text.substring(pos, space < 0 ? text.length() : space);
                pos += picture.length();
                boolean period = picture.endsWith(".");
                add(Kind.PICTURE, period ? picture.substring(0, picture.length() - 1) : picture);
                if (period) {
                    add(Kind.SYMBOL, ".");
                }
            } else {
                pos = plain(text, pos);
            }
        }
    }

    private boolean isPictureNext() {
        int last = tokens.size() - 1;
        return isPictureWord(last) || last > 0 && tokens.get(last).is("IS") && isPictureWord(last - 1);
    }

    private boolean isPictureWord(int index) {
        return index >= 0 && (tokens.get(index).is("PIC") || tokens.get(index).is("PICTURE"));
    }

    private int plain(String text, int pos) {
        for (Kind kind : List.of(Kind.NUMBER, Kind.WORD, Kind.SYMBOL)) {
            Pattern pattern = kind == Kind.NUMBER ? NUMBER : kind == Kind.WORD ? WORD : SYMBOL;
            Matcher matcher = pattern.matcher(text).region(pos, text.length());
            boolean hyphen = kind == Kind.WORD && text.charAt(pos) == '-';
            if (!hyphen && matcher.lookingAt()) {
                add(kind, matcher.group());
                return matcher.end();
            }
        }
        throw new IllegalArgumentException("cannot read " + text.substring(pos));
    }

    /** Reads a literal up to its end or that of the line. Returns where to go on. */
    private int literal(String text, int start) {
        int pos = start;
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (c != open) {
                literal.append(c);
                pos++;
            } else if (pos + 1 < text.length() && text.charAt(pos + 1) == open) {
                literal.append(c);
                pos += 2;
            } else {
                tokens.add(new Token(Kind.TEXT, literal.toString(), open));
                open = 0;
                return pos + 1;
            }
        }
        // The line counts as filled up with spaces.
        literal.repeat(' ', LAST_COLUMN - 7 - text.length());
        return pos;
    }
}
