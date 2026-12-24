package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.Exit;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.InlinePerform;
import cobolparity.oracle.generator.SourceStatement.Perform;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.Receiver;
import cobolparity.oracle.generator.SourceStatement.Setting;
import cobolparity.oracle.generator.SourceStatement.When;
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
    /** Statements in a phrase or branch move this much to the right, up to a limit. */
    private static final int INDENT = 4;
    private static final int LAST_INDENT = 32;
    /** Keeps the continuation lines of a very long literal from holding a few characters each. */
    private static final int LONG_LITERAL = 1000;
    private static final String STORAGE_SECTION = "SHOW-STORAGE";

    // How tightly the parts of a formula hold together.
    private static final int SUM = 1;
    private static final int PRODUCT = 2;
    private static final int SIGNED = 3;
    private static final int SINGLE = 4;

    // The same for the parts of a condition.
    private static final int OR = 1;
    private static final int AND = 2;
    private static final int NOT = 3;
    private static final int WHOLE = 4;

    private final StringBuilder source = new StringBuilder();
    /** The line being written, or null before the first one. */
    private StringBuilder line;
    private String beyond = "";
    /** Whether the next token of a formula needs a space in front of it, whatever it is. */
    private boolean needsSpace;
    /** How many items are displayed when storage is shown. It is 0 if it is not. */
    private int itemsToShow;

    private Printer() {}

    /** What stands behind a statement, as far as the statement could take it for a part of itself. */
    private sealed interface Next {
        /** The end of the sentence. */
        record Nothing() implements Next {}

        /** Another statement in the same sentence or body. */
        record Statement(SourceStatement statement) implements Next {}

        /** A SIZE ERROR phrase of a statement further out. */
        record OtherPhrase(boolean negated) implements Next {}

        /** The ELSE of an IF further out. */
        record Else() implements Next {}

        /** The next WHEN of an EVALUATE further out. */
        record When() implements Next {}

        /** The END- word of a statement further out. */
        record EndWord(String verb) implements Next {}
    }

    static byte[] print(SourceProgram program, boolean showStorage) {
        Printer printer = new Printer();
        printer.opening(program);
        List<SourceItem> items = program.items();
        int records = 0;
        for (int i = 0; i < items.size(); i++) {
            printer.item(items.get(i), 0);
            boolean recordEnds = i + 1 == items.size() || items.get(i + 1).redefines().isEmpty();
            if (showStorage && recordEnds) {
                printer.storage(record(items, i), records);
            }
            records += recordEnds ? 1 : 0;
        }
        printer.sentence(AREA_A, List.of("PROCEDURE", "DIVISION"), program.procedureLooks());
        printer.itemsToShow = showStorage ? records : 0;
        printer.statements(program.statements());
        for (SourceProcedure procedure : program.procedures()) {
            printer.header(procedure);
            printer.statements(procedure.statements());
        }
        printer.storageAtEnd(program);
        printer.endLine();
        printer.wholeLines(program.linesAtEnd());
        return printer.source.toString().getBytes(StandardCharsets.US_ASCII);
    }

    /** Writes the statements of a paragraph, or those in front of the first one. */
    private void statements(List<SourceStatement> statements) {
        for (int i = 0; i < statements.size(); i++) {
            SourceStatement statement = statements.get(i);
            boolean period = statement.period() || i == statements.size() - 1;
            Tokens tokens = statement(
                    statement, AREA_B, period ? new Next.Nothing() : new Next.Statement(statements.get(i + 1)));
            if (period) {
                tokens.period();
            }
        }
    }

    private void header(SourceProcedure procedure) {
        Tokens tokens = new Tokens(procedure.looks());
        tokens.word(procedure.name(), AREA_A).words(procedure.isSection() ? "SECTION" : "").period();
    }

    /**
     * Displays the storage behind the last statement. It needs a section of its own if there are paragraphs, or if an
     * EXIT can jump to the end of what is there.
     */
    private void storageAtEnd(SourceProgram program) {
        boolean jumps = !program.procedures().isEmpty() || Statements.any(program.statements(), Exit.class::isInstance);
        if (itemsToShow > 0 && jumps) {
            sentence(AREA_A, List.of(STORAGE_SECTION, "SECTION"), List.of());
        }
        if (jumps || program.statements().stream().noneMatch(SourceStatement.Stop.class::isInstance)) {
            showStorage(true);
        }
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

    /** Writes an item, its condition names and the items below it. @param depth 0 for a record */
    private void item(SourceItem item, int depth) {
        int column = Math.min(AREA_A + INDENT * depth, LAST_INDENT);
        Tokens tokens = new Tokens(item.looks());
        tokens.word(item.level(), column).words(item.name());
        item.redefines().ifPresent(original -> tokens.word("REDEFINES").word(original));
        item.occurs().ifPresent(occurs ->
                tokens.word("OCCURS").word(String.valueOf(occurs.count())).words(occurs.times() ? "TIMES" : ""));
        // The six orders of three clauses, as digits: 0 is PICTURE, 1 is VALUE, 2 is USAGE.
        String order = List.of("012", "021", "102", "120", "201", "210").get(item.wording().order());
        for (char clause : order.toCharArray()) {
            switch (clause) {
                case '0' -> item.pictureClause()
                        .ifPresent(picture -> tokens.words(item.wording().picture()).word(picture.written()));
                case '1' -> item.value().ifPresent(value -> tokens.words(item.wording().value()).term(value));
                default -> tokens.words(item.wording().usage());
            }
        }
        tokens.period();
        int below = Math.min(column + INDENT, LAST_INDENT);
        item.conditionNames().forEach(name -> conditionName(name, Math.max(below, AREA_B)));
        item.items().forEach(inner -> item(inner, depth + 1));
    }

    private void conditionName(SourceConditionName name, int column) {
        Tokens tokens = new Tokens(name.looks());
        tokens.word("88", column).word(name.name()).words(name.wording().values());
        for (SourceConditionName.Range range : name.values()) {
            tokens.term(range.low());
            range.high().ifPresent(high -> tokens.word(name.wording().thru()).term(high));
        }
        name.whenFalse().ifPresent(value -> tokens.words(name.wording().whenFalse()).term(value));
        tokens.period();
    }

    /** The items at level 01 or 77 that share the record whose last one is {@code items.get(last)}. */
    private static List<SourceItem> record(List<SourceItem> items, int last) {
        int first = last;
        while (items.get(first).redefines().isPresent()) {
            first--;
        }
        return items.subList(first, last + 1);
    }

    private static String storageName(int index) {
        return "STORED-BYTES-" + (index + 1);
    }

    /** An item over all bytes of a record, which is as large as the largest of its items. */
    private void storage(List<SourceItem> record, int index) {
        SourceItem first = record.getFirst();
        int size = record.stream().mapToInt(SourceItem::size).max().orElseThrow();
        sentence(
                AREA_A,
                List.of(first.level(), storageName(index), "REDEFINES", first.name(), "PIC",
                        Picture.plainText(size).written()),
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
                move.receivers().forEach(tokens::words);
            }
            case SourceStatement.Initialize initialize -> {
                tokens.word("INITIALIZE", column);
                initialize.operands().forEach(tokens::words);
            }
            case Arithmetic arithmetic -> {
                calculation(arithmetic, tokens, column);
                phrases(arithmetic, tokens, column, next);
            }
            case If choice -> branches(choice, tokens, column, next);
            case Evaluate evaluate -> branches(evaluate, tokens, column, next);
            case SourceStatement.Set set -> {
                tokens.word("SET", column);
                for (Setting setting : set.settings()) {
                    setting.names().forEach(tokens::words);
                    tokens.word("TO").word(setting.value() ? "TRUE" : "FALSE");
                }
            }
            case Perform perform -> {
                tokens.word("PERFORM", column).procedure(perform.first());
                perform.last().ifPresent(last -> tokens.word(perform.thru()).procedure(last));
                tokens.loop(perform.loop());
            }
            case InlinePerform perform -> {
                tokens.word("PERFORM", column).loop(perform.loop());
                body(perform.statements(), indented(column), new Next.EndWord("PERFORM"));
                tokens.word("END-PERFORM", column);
            }
            case SourceStatement.GoTo jump -> {
                String[] words = jump.words().split(" ");
                tokens.word(words[0], column).words(words.length > 1 ? words[1] : "");
                jump.targets().forEach(tokens::procedure);
                tokens.words(jump.depending()).words(jump.number());
            }
            case Exit exit -> {
                tokens.word("EXIT", column).words(exit.part());
                if (next instanceof Next.Statement behind && exit.wouldTake(behind.statement())) {
                    tokens.word("CONTINUE");
                }
            }
            case SourceStatement.Continue nothing -> tokens.word("CONTINUE", column);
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
        int inner = indented(column);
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
            body(phrase.statements(), indented(inner), behindPhrase);
        }
        if (end) {
            tokens.word("END-" + verb, column);
        }
    }

    private static int indented(int column) {
        return Math.min(column + INDENT, LAST_INDENT);
    }

    /** Writes the statements of a phrase or branch. */
    private void body(List<SourceStatement> statements, int column, Next behind) {
        for (int i = 0; i < statements.size(); i++) {
            statement(
                    statements.get(i),
                    column,
                    i == statements.size() - 1 ? behind : new Next.Statement(statements.get(i + 1)));
        }
    }

    private void branches(If choice, Tokens tokens, int column, Next next) {
        boolean end = choice.endWord() || wouldTake(choice, next);
        Next behind = end ? new Next.EndWord("IF") : next;
        tokens.word("IF", column).condition(choice.condition(), OR).words(choice.then() ? "THEN" : "");
        body(choice.statements(), indented(column), choice.otherwise().isEmpty() ? behind : new Next.Else());
        if (!choice.otherwise().isEmpty()) {
            tokens.word("ELSE", column);
            body(choice.otherwise(), indented(column), behind);
        }
        if (end) {
            tokens.word("END-IF", column);
        }
    }

    private void branches(Evaluate evaluate, Tokens tokens, int column, Next next) {
        boolean end = evaluate.endWord() || wouldTake(evaluate, next);
        Next behind = end ? new Next.EndWord("EVALUATE") : next;
        int inner = indented(column);
        tokens.word("EVALUATE", column).selections(evaluate.subjects());
        for (int i = 0; i < evaluate.whens().size(); i++) {
            When when = evaluate.whens().get(i);
            when.alternatives().forEach(objects -> tokens.word("WHEN", inner).selections(objects));
            boolean last = i == evaluate.whens().size() - 1 && evaluate.other().isEmpty();
            body(when.statements(), indented(inner), last ? behind : new Next.When());
        }
        if (!evaluate.other().isEmpty()) {
            tokens.word("WHEN", inner).word("OTHER");
            body(evaluate.other(), indented(inner), behind);
        }
        if (end) {
            tokens.word("END-EVALUATE", column);
        }
    }

    /**
     * Whether a statement without its END- word would take what stands behind it. GnuCOBOL gives a phrase, an ELSE, a
     * WHEN or an END- word to the last statement that can take it, and every statement behind a phrase or in a branch
     * belongs to that phrase or branch.
     */
    private static boolean wouldTake(Arithmetic arithmetic, Next next) {
        return switch (next) {
            case Next.Nothing nothing -> false;
            case Next.Statement statement -> !arithmetic.phrases().isEmpty();
            case Next.OtherPhrase other ->
                    arithmetic.phrases().stream().noneMatch(phrase -> phrase.negated() == other.negated());
            case Next.Else otherwise -> false;
            case Next.When when -> false;
            case Next.EndWord end -> end.verb().equals(arithmetic.calculation().verb());
        };
    }

    private static boolean wouldTake(If choice, Next next) {
        return switch (next) {
            case Next.Nothing nothing -> false;
            case Next.Statement statement -> true;
            case Next.OtherPhrase other -> false;
            case Next.Else otherwise -> choice.otherwise().isEmpty();
            case Next.When when -> false;
            case Next.EndWord end -> end.verb().equals("IF");
        };
    }

    private static boolean wouldTake(Evaluate evaluate, Next next) {
        return switch (next) {
            case Next.Nothing nothing -> false;
            case Next.Statement statement -> true;
            case Next.OtherPhrase other -> false;
            case Next.Else otherwise -> false;
            case Next.When when -> evaluate.other().isEmpty();
            case Next.EndWord end -> end.verb().equals("EVALUATE");
        };
    }

    /** The conditions that this one is made of, each with the parentheses that it gets when it is written. */
    static List<SourceCondition> writtenParts(SourceCondition condition) {
        return switch (condition) {
            case SourceCondition.Joined joined -> List.of(
                    grouped(joined.left(), rank(joined)), grouped(joined.right(), rank(joined) + 1));
            case SourceCondition.Negated negated -> List.of(grouped(negated.inner(), WHOLE));
            default -> condition.parts();
        };
    }

    private static SourceCondition grouped(SourceCondition condition, int rankNeeded) {
        return rank(condition) < rankNeeded ? new SourceCondition.Grouped(condition) : condition;
    }

    private static int rank(SourceCondition condition) {
        return switch (condition) {
            case SourceCondition.Joined joined -> joined.operator().equals("OR") ? OR : AND;
            case SourceCondition.Negated negated -> NOT;
            case SourceCondition.Simple simple -> WHOLE;
            case SourceCondition.Distributed distributed -> WHOLE;
            case SourceCondition.Grouped grouped -> WHOLE;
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
        return !Character.isLetterOrDigit(before) || "+*/=<>()".indexOf(first) >= 0;
    }

    /**
     * GnuCOBOL takes GREATER THAN OR EQUAL TO for one word if a space follows. Without one it falls back on fewer
     * words, and cannot have THAN or TO behind them. Nor can it have a NOT in front and OR EQUAL behind them.
     */
    private static boolean needsSpaceBehind(String operator) {
        return operator.matches(".*(GREATER|LESS).* (THAN|TO)|.*NOT (GREATER|LESS).* OR EQUALS?");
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
                case Term.Item item -> words(item.name());
            }
            return this;
        }

        Tokens receiver(Receiver receiver) {
            return words(receiver.item()).words(receiver.rounded() ? "ROUNDED" : "");
        }

        /** A token that can stand directly behind the one before it, because one of them is an operator. */
        Tokens inFormula(String token) {
            Look look = look();
            boolean tight = look.tight() && !needsSpace && canTouch(line.charAt(line.length() - 1), token);
            needsSpace = false;
            place(look.letters().apply(token), tight ? 0 : 1, look);
            return this;
        }

        /** A reference in a formula: its first word can touch an operator, the others stand apart. */
        Tokens inFormula(String[] reference) {
            inFormula(reference[0]);
            for (int i = 1; i < reference.length; i++) {
                word(reference[i]);
            }
            return this;
        }

        /** Writes a formula, in parentheses if it has a lower rank than its place needs. */
        Tokens formula(Formula formula, int rankNeeded) {
            int rank = rank(formula);
            if (rank < rankNeeded) {
                return inFormula("(").formula(formula, SUM).inFormula(")");
            }
            return switch (formula) {
                case Formula.Value value ->
                        value.term() instanceof Term.Text text ? term(text) : inFormula(value.term().written().split(" "));
                case Formula.Grouped grouped -> inFormula("(").formula(grouped.inner(), SUM).inFormula(")");
                case Formula.Signed signed ->
                        inFormula(String.valueOf(signed.sign())).formula(signed.operand(), SINGLE);
                // Operations of the same rank go from left to right.
                case Formula.Operation operation -> formula(operation.left(), rank)
                        .inFormula(String.valueOf(operation.operator()))
                        .formula(operation.right(), rank + 1);
            };
        }

        /** Writes a condition, in parentheses if it has a lower rank than its place needs. */
        Tokens condition(SourceCondition condition, int rankNeeded) {
            int rank = rank(condition);
            if (rank < rankNeeded) {
                return inFormula("(").condition(condition, OR).inFormula(")");
            }
            return switch (condition) {
                case SourceCondition.Relation relation -> {
                    relation.left().ifPresent(side -> formula(side, SUM));
                    yield operator(relation.operator()).formula(relation.right(), SUM);
                }
                case SourceCondition.Test test -> formula(test.side(), SUM).words(test.words());
                case SourceCondition.Name name -> words(name.name());
                case SourceCondition.Distributed distributed -> formula(distributed.left(), SUM)
                        .operator(distributed.operator())
                        .inFormula("(")
                        .condition(distributed.inner(), OR)
                        .inFormula(")");
                case SourceCondition.Negated negated -> word("NOT").condition(negated.inner(), WHOLE);
                case SourceCondition.Grouped grouped -> inFormula("(").condition(grouped.inner(), OR).inFormula(")");
                // Conditions of the same rank go from left to right.
                case SourceCondition.Joined joined ->
                    condition(joined.left(), rank).word(joined.operator()).condition(joined.right(), rank + 1);
            };
        }

        /** Writes an operator of a comparison, in words, as a symbol, or both. */
        Tokens operator(String operator) {
            for (String part : operator.split(" ")) {
                if (!part.isEmpty() && !Character.isLetter(part.charAt(0))) {
                    inFormula(part);
                } else {
                    words(part);
                }
            }
            needsSpace = needsSpaceBehind(operator);
            return this;
        }

        /** Writes the name of a paragraph or section, with the section it is qualified by. */
        Tokens procedure(SourceProcedure.Name name) {
            return word(name.name()).words(name.qualifier());
        }

        Tokens loop(SourceLoop loop) {
            switch (loop) {
                case SourceLoop.Once once -> {}
                case SourceLoop.Times times -> term(times.count()).word("TIMES");
                case SourceLoop.Until until -> words(until.test()).word("UNTIL").condition(until.condition(), OR);
                case SourceLoop.Varying varying -> {
                    words(varying.test());
                    for (int i = 0; i < varying.levels().size(); i++) {
                        SourceLoop.Level level = varying.levels().get(i);
                        word(i == 0 ? "VARYING" : "AFTER").words(level.item());
                        word("FROM").term(level.from());
                        word("BY").term(level.by());
                        word("UNTIL").condition(level.until(), OR);
                    }
                }
            }
            return this;
        }

        /** Writes the subjects of an EVALUATE, or the objects of a WHEN. */
        Tokens selections(List<Selection> selections) {
            for (int i = 0; i < selections.size(); i++) {
                words(i == 0 ? "" : "ALSO");
                switch (selections.get(i)) {
                    case Selection.Any any -> word("ANY");
                    case Selection.Truth truth -> word(truth.value() ? "TRUE" : "FALSE");
                    case Selection.Whole whole -> condition(whole.condition(), OR);
                    case Selection.Values values -> {
                        words(values.negated() ? "NOT" : "").formula(values.low(), SUM);
                        values.high().ifPresent(high -> word(values.thru()).formula(high, SUM));
                    }
                }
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
        needsSpace = false;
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
