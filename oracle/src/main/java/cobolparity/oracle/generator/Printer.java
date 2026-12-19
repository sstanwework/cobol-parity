package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.Receiver;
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
    /** Statements in a phrase move this much to the right, up to a limit. */
    private static final int INDENT = 4;
    private static final int LAST_INDENT = 32;
    /** Keeps the continuation lines of a very long literal from holding a few characters each. */
    private static final int LONG_LITERAL = 1000;

    // How tightly the parts of a formula hold together.
    private static final int SUM = 1;
    private static final int PRODUCT = 2;
    private static final int SIGNED = 3;
    private static final int SINGLE = 4;

    private final StringBuilder source = new StringBuilder();
    /** The line being written, or null before the first one. */
    private StringBuilder line;
    private String beyond = "";
    /** How many items a STOP RUN has to display. It is 0 when storage is not shown, or was shown for good. */
    private int itemsToShow;

    private Printer() {}

    /** What stands behind a statement, as far as the statement could take it for a part of itself. */
    private sealed interface Next {
        /** The end of the sentence. */
        record Nothing() implements Next {}

        record Statement() implements Next {}

        /** A SIZE ERROR phrase of a statement further out. */
        record OtherPhrase(boolean negated) implements Next {}

        /** The END- word of a statement further out. */
        record EndWord(String verb) implements Next {}
    }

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
        printer.itemsToShow = showStorage ? program.items().size() : 0;
        for (int i = 0; i < program.statements().size(); i++) {
            SourceStatement statement = program.statements().get(i);
            boolean period = statement.period() || i == program.statements().size() - 1;
            Tokens tokens = printer.statement(statement, AREA_B, period ? new Next.Nothing() : new Next.Statement());
            if (period) {
                tokens.period();
            }
            if (statement instanceof SourceStatement.Stop) {
                // Nothing behind it runs.
                printer.itemsToShow = 0;
            }
        }
        printer.showStorage(true);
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

    private void showStorage(boolean period) {
        for (int i = 0; i < itemsToShow; i++) {
            Tokens tokens = new Tokens(List.of());
            tokens.word("DISPLAY", AREA_B).word(storageName(i)).words("NO ADVANCING");
            if (period) {
                tokens.period();
            }
        }
    }

    /**
     * Returns the tokens of the statement, for a period behind it.
     *
     * @param indent the column to start in. A statement with a layout of its own starts in area B instead, so that
     *     nothing in it moves when the shrinker takes it out of a phrase
     */
    private Tokens statement(SourceStatement statement, int indent, Next next) {
        int column = statement.looks().isEmpty() ? indent : AREA_B;
        Tokens tokens = new Tokens(statement.looks());
        switch (statement) {
            case SourceStatement.Display display -> {
                tokens.word("DISPLAY", column);
                display.operands().forEach(tokens::term);
                tokens.words(display.advancing());
            }
            case SourceStatement.Move move -> {
                tokens.word("MOVE", column).term(move.sender()).word("TO");
                move.receivers().forEach(tokens::word);
            }
            case Arithmetic arithmetic -> {
                calculation(arithmetic, tokens, column);
                phrases(arithmetic, tokens, column, next);
            }
            case SourceStatement.Stop stop -> {
                showStorage(false);
                tokens.word("STOP", column).word("RUN");
            }
        }
        return tokens;
    }

    private static void calculation(Arithmetic arithmetic, Tokens tokens, int column) {
        tokens.word(arithmetic.calculation().verb(), column);
        switch (arithmetic.calculation()) {
            case Calculation.Listing listing -> {
                listing.operands().forEach(tokens::term);
                tokens.words(listing.link());
                listing.other().ifPresent(tokens::term);
                if (listing.giving()) {
                    tokens.word("GIVING");
                }
                arithmetic.receivers().forEach(tokens::receiver);
                listing.remainder().ifPresent(remainder -> tokens.word("REMAINDER").receiver(remainder));
            }
            case Calculation.Computed computed -> {
                arithmetic.receivers().forEach(tokens::receiver);
                tokens.inFormula("=").formula(computed.formula(), SUM);
            }
        }
    }

    private void phrases(Arithmetic arithmetic, Tokens tokens, int column, Next next) {
        String verb = arithmetic.calculation().verb();
        boolean end = arithmetic.endWord() || wouldTake(arithmetic, next);
        int inner = Math.min(column + INDENT, LAST_INDENT);
        for (int i = 0; i < arithmetic.phrases().size(); i++) {
            Phrase phrase = arithmetic.phrases().get(i);
            String[] words = phrase.words().split(" ");
            tokens.word(words[0], inner);
            for (int j = 1; j < words.length; j++) {
                tokens.word(words[j]);
            }
            Next behindPhrase = i + 1 < arithmetic.phrases().size()
                    ? new Next.OtherPhrase(arithmetic.phrases().get(i + 1).negated())
                    : end ? new Next.EndWord(verb) : next;
            for (int j = 0; j < phrase.statements().size(); j++) {
                boolean last = j == phrase.statements().size() - 1;
                statement(
                        phrase.statements().get(j),
                        Math.min(inner + INDENT, LAST_INDENT),
                        last ? behindPhrase : new Next.Statement());
            }
        }
        if (end) {
            tokens.word("END-" + verb, column);
        }
    }

    /**
     * Whether a statement without its END- word would take what stands behind it. GnuCOBOL gives a phrase or an END-
     * word to the last statement that can take it, and every statement behind a phrase belongs to that phrase.
     */
    private static boolean wouldTake(Arithmetic arithmetic, Next next) {
        return switch (next) {
            case Next.Nothing nothing -> false;
            case Next.Statement statement -> !arithmetic.phrases().isEmpty();
            case Next.OtherPhrase other ->
                    arithmetic.phrases().stream().noneMatch(phrase -> phrase.negated() == other.negated());
            case Next.EndWord end -> end.verb().equals(arithmetic.calculation().verb());
        };
    }

    private static int rank(Formula formula) {
        return switch (formula) {
            case Formula.Operation operation -> "+-".indexOf(operation.operator()) >= 0 ? SUM : PRODUCT;
            case Formula.Signed signed -> SIGNED;
            case Formula.Value value -> SINGLE;
            case Formula.Grouped grouped -> SINGLE;
        };
    }

    /** Whether a token of a formula means the same without a space in front of it. */
    private static boolean canTouch(char before, String token) {
        char first = token.charAt(0);
        if (before == '+' || before == '-') {
            // A sign belongs to the number behind it, and two signs need not be two operators.
            return !Character.isDigit(first) && ".+-".indexOf(first) < 0;
        }
        // Behind a name or number, a hyphen would be the next character of a name.
        return !Character.isLetterOrDigit(before) || "+*/=()".indexOf(first) >= 0;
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

        Tokens receiver(Receiver receiver) {
            return word(receiver.item()).words(receiver.rounded() ? "ROUNDED" : "");
        }

        /** A token that can stand directly behind the one before it, because one of them is an operator. */
        Tokens inFormula(String token) {
            Look look = look();
            boolean tight = look.tight() && canTouch(line.charAt(line.length() - 1), token);
            place(look.letters().apply(token), tight ? 0 : 1, look);
            return this;
        }

        /** Writes a formula, in parentheses if it has a lower rank than its place needs. */
        Tokens formula(Formula formula, int rankNeeded) {
            int rank = rank(formula);
            if (rank < rankNeeded) {
                return inFormula("(").formula(formula, SUM).inFormula(")");
            }
            return switch (formula) {
                case Formula.Value value -> inFormula(value.term().written());
                case Formula.Grouped grouped -> inFormula("(").formula(grouped.inner(), SUM).inFormula(")");
                case Formula.Signed signed ->
                        inFormula(String.valueOf(signed.sign())).formula(signed.operand(), SINGLE);
                // Operations of the same rank go from left to right.
                case Formula.Operation operation -> formula(operation.left(), rank)
                        .inFormula(String.valueOf(operation.operator()))
                        .formula(operation.right(), rank + 1);
            };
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
