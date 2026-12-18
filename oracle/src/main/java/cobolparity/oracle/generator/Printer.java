package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceProgram.EmptyData;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Writes a program down in fixed format. Everything it does follows from the program. A {@link Look} that
 * would break the format is bent as little as possible: a word that does not fit goes to the next line,
 * and a literal moves by one column if a doubled delimiter would be torn apart at column 72.
 */
final class Printer {
    /** Program text ends here. */
    private static final int LAST_COLUMN = 72;
    private static final int AREA_A = 8;
    private static final int AREA_B = 12;
    /** Keeps the continuation lines of a very long literal from holding a few characters each. */
    private static final int LONG_LITERAL = 1000;

    private final StringBuilder source = new StringBuilder();
    /** The line being written, or null before the first one. */
    private StringBuilder line;
    private String beyond = "";

    private Printer() {}

    static byte[] print(SourceProgram program, boolean showStorage) {
        Printer printer = new Printer();
        printer.opening(program);
        for (int i = 0; i < program.items().size(); i++) {
            printer.item(program.items().get(i));
            if (showStorage) {
                printer.redefinition(program.items().get(i), i);
            }
        }
        printer.sentence(AREA_A, List.of("PROCEDURE", "DIVISION"), program.procedureLooks());
        boolean shown = !showStorage;
        for (int i = 0; i < program.statements().size(); i++) {
            SourceStatement statement = program.statements().get(i);
            boolean last = i == program.statements().size() - 1;
            if (statement instanceof SourceStatement.Stop && !shown) {
                printer.showStorage(program.items().size(), false);
                shown = true;
            }
            printer.statement(statement, last);
        }
        if (!shown) {
            printer.showStorage(program.items().size(), true);
        }
        printer.endLine();
        printer.wholeLines(program.linesAtEnd());
        return printer.source.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private void opening(SourceProgram program) {
        Tokens tokens = new Tokens(program.openingLooks());
        tokens.word("IDENTIFICATION", AREA_A).word("DIVISION").period();
        tokens.word("PROGRAM-ID", AREA_A).period().word(program.name()).period();
        boolean section = !program.items().isEmpty() || program.emptyData() == EmptyData.SECTION;
        if (section || program.emptyData() == EmptyData.DIVISION) {
            tokens.word("DATA", AREA_A).word("DIVISION").period();
        }
        if (section) {
            tokens.word("WORKING-STORAGE", AREA_A).word("SECTION").period();
        }
    }

    private void sentence(int column, List<String> words, List<Look> looks) {
        Tokens tokens = new Tokens(looks);
        tokens.word(words.getFirst(), column);
        words.stream().skip(1).forEach(tokens::word);
        tokens.period();
    }

    private void item(SourceItem item) {
        Tokens tokens = new Tokens(item.looks());
        tokens.word(item.level(), AREA_A).word(item.name());
        // The six orders of three clauses, as digits: 0 is PICTURE, 1 is VALUE, 2 is USAGE.
        String order = List.of("012", "021", "102", "120", "201", "210").get(item.wording().order());
        for (char clause : order.toCharArray()) {
            switch (clause) {
                case '0' -> tokens.words(item.wording().picture()).word(item.picture().written());
                case '1' -> item.value().ifPresent(value -> tokens.words(item.wording().value()).term(value));
                default -> tokens.words(item.wording().usage());
            }
        }
        tokens.period();
    }

    private static String storageName(int index) {
        return "STORED-BYTES-" + (index + 1);
    }

    private void redefinition(SourceItem item, int index) {
        sentence(
                AREA_A,
                List.of(item.level(), storageName(index), "REDEFINES", item.name(), "PIC",
                        Picture.plainText(item.picture().length()).written()),
                List.of());
    }

    private void showStorage(int items, boolean period) {
        for (int i = 0; i < items; i++) {
            Tokens tokens = new Tokens(List.of());
            tokens.word("DISPLAY", AREA_B).word(storageName(i)).words("NO ADVANCING");
            if (period) {
                tokens.period();
            }
        }
    }

    private void statement(SourceStatement statement, boolean last) {
        Tokens tokens = new Tokens(statement.looks());
        switch (statement) {
            case SourceStatement.Display display -> {
                tokens.word("DISPLAY", AREA_B);
                display.operands().forEach(tokens::term);
                tokens.words(display.advancing());
            }
            case SourceStatement.Move move -> {
                tokens.word("MOVE", AREA_B).term(move.sender()).word("TO");
                move.receivers().forEach(tokens::word);
            }
            case SourceStatement.Stop stop -> tokens.word("STOP", AREA_B).word("RUN");
        }
        if (last || statement.period()) {
            tokens.period();
        }
    }

    /** Writes tokens one after the other, each with the next look of a list. */
    private final class Tokens {
        private final List<Look> looks;
        private int next;

        Tokens(List<Look> looks) {
            this.looks = looks;
        }

        private Look look() {
            Look look = next < looks.size() ? looks.get(next) : Look.PLAIN;
            next++;
            return look;
        }

        /** A word that normally starts a new line, at {@code column} if its look names none. */
        Tokens word(String word, int column) {
            Look look = look();
            if (line != null && look.extraSpaces() > 0 && !look.startsLine()) {
                place(look.letters().apply(word), 1, look);
                return this;
            }
            startLine(look.column() > 0 ? look.column() : column, word.length(), look);
            line.append(look.letters().apply(word));
            return this;
        }

        Tokens word(String word) {
            Look look = look();
            place(look.letters().apply(word), 1, look);
            return this;
        }

        /** Words with a space between them, or none. */
        Tokens words(String words) {
            for (String word : words.split(" ")) {
                if (!word.isEmpty()) {
                    word(word);
                }
            }
            return this;
        }

        Tokens term(Term term) {
            switch (term) {
                case Term.Text text -> literal(text, look());
                case Term.Number number -> place(number.written(), 1, look());
                case Term.Figurative constant -> word(constant.written());
                case Term.Item item -> word(item.name());
            }
            return this;
        }

        Tokens period() {
            place(".", 0, look());
            return this;
        }
    }

    /** Writes a token that has to be on one line. */
    private void place(String token, int spaces, Look look) {
        int column = line.length() + 1 + spaces + look.extraSpaces();
        if (look.startsLine()) {
            startLine(look.column() > 0 ? look.column() : AREA_B, token.length(), look);
        } else if (column + token.length() - 1 > LAST_COLUMN) {
            startLine(AREA_B, token.length(), look);
        } else {
            fillTo(column);
        }
        line.append(token);
    }

    /** Writes an alphanumeric literal, on several lines if it has to be. */
    private void literal(Term.Text literal, Look look) {
        String written = literal.written();
        // A literal that may run on needs only its first delimiter on the line.
        int needed = look.runsOn() ? 1 : written.length();
        int column = line.length() + 2 + look.extraSpaces();
        if (look.startsLine()) {
            startLine(look.column() > 0 ? look.column() : AREA_B, needed, look);
            column = line.length() + 1;
        } else if (column + needed - 1 > LAST_COLUMN) {
            startLine(AREA_B, needed, look);
            column = line.length() + 1;
        }
        if (column + written.length() - 1 <= LAST_COLUMN) {
            fillTo(column);
            line.append(written);
            return;
        }
        String delimiter = String.valueOf(literal.quote());
        // What is still to be written, with the delimiter at the end but not the one in front.
        String rest = written.substring(1);
        boolean firstLine = true;
        while (column + rest.length() > LAST_COLUMN) {
            if (tearsPair(rest, LAST_COLUMN - column, literal.quote())) {
                // A continuation must not open in column 72, so it moves to the left if it can.
                column += firstLine || column == AREA_A ? 1 : -1;
            }
            firstLine = false;
            int room = LAST_COLUMN - column;
            fillTo(column);
            line.append(delimiter).append(rest, 0, room);
            rest = rest.substring(room);
            if (look.dropsSpaces() && beyond.isEmpty()) {
                line.setLength(line.toString().stripTrailing().length());
            }
            endLine();
            column = rest.length() > LONG_LITERAL ? Math.min(look.continuationColumn(), 30) : look.continuationColumn();
            openLine(look, '-');
        }
        fillTo(column);
        line.append(delimiter).append(rest);
    }

    /** Whether the first {@code room} characters end between the two halves of a doubled delimiter. */
    private static boolean tearsPair(String rest, int room, char quote) {
        int quotes = 0;
        for (int i = 0; i < room; i++) {
            if (rest.charAt(i) == quote) {
                quotes++;
            }
        }
        // Inside the literal they come in pairs, and the closing one is always at the very end.
        return quotes % 2 == 1;
    }

    /** Ends the current line and starts one at {@code column}, or further left if the token needs it. */
    private void startLine(int column, int tokenLength, Look look) {
        endLine();
        wholeLines(look.linesBefore());
        openLine(look, ' ');
        fillTo(Math.max(AREA_A, Math.min(column, LAST_COLUMN + 1 - tokenLength)));
    }

    private void openLine(Look look, char indicator) {
        line = new StringBuilder(look.sequence());
        fillTo(7);
        line.append(indicator);
        beyond = look.beyond();
    }

    private void wholeLines(List<String> lines) {
        lines.forEach(text -> source.append(text).append('\n'));
    }

    /** Adds spaces so that the next character stands in {@code column}. */
    private void fillTo(int column) {
        line.repeat(' ', Math.max(0, column - 1 - line.length()));
    }

    private void endLine() {
        if (line == null) {
            return;
        }
        if (!beyond.isEmpty()) {
            fillTo(LAST_COLUMN + 1);
            line.append(beyond);
        }
        source.append(line).append('\n');
        line = null;
    }
}
