package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.Receiver;
import cobolparity.oracle.generator.SourceStatement.Setting;
import cobolparity.oracle.generator.SourceStatement.When;
import cobolparity.oracle.generator.SourceTokens.Kind;
import cobolparity.oracle.generator.SourceTokens.Token;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads what {@link Printer} writes. It is for programs that compile, so it takes more than GnuCOBOL does. The layout
 * is lost, and so are optional words that change nothing.
 */
final class SourceReader {
    private static final Set<String> RELATION_WORDS = Set.of("EQUAL", "EQUALS", "GREATER", "LESS");
    private static final Set<String> TEST_WORDS = Set.of(
            "NUMERIC", "ALPHABETIC", "ALPHABETIC-LOWER", "ALPHABETIC-UPPER", "POSITIVE", "NEGATIVE", "ZERO", "ZEROS",
            "ZEROES");
    private static final Set<String> FIGURATIVE = Set.of("SPACE", "SPACES", "ZERO", "ZEROS", "ZEROES");
    private static final Set<String> VERBS = Set.of(
            "DISPLAY", "MOVE", "ADD", "SUBTRACT", "MULTIPLY", "DIVIDE", "COMPUTE", "IF", "EVALUATE", "SET", "CONTINUE",
            "STOP", "PERFORM", "GO", "EXIT", "INITIALIZE");
    private static final Set<String> LINKS = Set.of("TO", "FROM", "BY", "INTO");
    private static final Pattern SYMBOLS = Pattern.compile("([SVX9])(?:\\((\\d+)\\))?");
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    /** Words that can follow the level number of an item without a name. */
    private static final Set<String> CLAUSES =
            Set.of("PIC", "PICTURE", "VALUE", "USAGE", "DISPLAY", "OCCURS", "REDEFINES");

    /** Something that the printer does not write. */
    private static final class Unknown extends RuntimeException {
        private static final long serialVersionUID = 1;

        Unknown(Token token) {
            super("did not expect " + token.text());
        }
    }

    private final List<Token> tokens;
    private final Set<String> conditionNames = new HashSet<>();
    private int next;

    private SourceReader(List<Token> tokens) {
        this.tokens = tokens;
    }

    /** The program, or nothing if it has something in it that the printer does not write. */
    static Optional<SourceProgram> read(byte[] source) {
        try {
            return Optional.of(new SourceReader(SourceTokens.read(source)).program());
        } catch (Unknown e) {
            return Optional.empty();
        }
    }

    /** The statements in a text without columns. @param conditionNames the condition names that it uses */
    static List<SourceStatement> statements(String text, Set<String> conditionNames) {
        SourceReader reader = new SourceReader(SourceTokens.read(text));
        conditionNames.forEach(name -> reader.conditionNames.add(key(name)));
        return reader.sentences();
    }

    /** The paragraphs and sections in a text without columns, which starts with a header. */
    static List<SourceProcedure> procedures(String text, Set<String> conditionNames) {
        SourceReader reader = new SourceReader(SourceTokens.read(text));
        conditionNames.forEach(name -> reader.conditionNames.add(key(name)));
        return reader.procedures();
    }

    /** The item that an entry without columns describes, with its condition names. */
    static SourceItem item(String text) {
        return records(text).getFirst();
    }

    /** Items at level 01 or 77, each with the items below it. */
    static List<SourceItem> records(String text) {
        return new SourceReader(SourceTokens.read(text)).items();
    }

    private Token token() {
        return tokens.get(next);
    }

    private Token take() {
        return tokens.get(next++);
    }

    private boolean at(String word) {
        return token().is(word);
    }

    private boolean takeIf(String word) {
        if (!at(word)) {
            return false;
        }
        next++;
        return true;
    }

    private void expect(String... words) {
        for (String word : words) {
            if (!takeIf(word)) {
                throw new Unknown(token());
            }
        }
    }

    private SourceProgram program() {
        expect("IDENTIFICATION", "DIVISION", ".", "PROGRAM-ID", ".");
        String name = take().text();
        expect(".");
        if (takeIf("DATA")) {
            expect("DIVISION", ".");
        }
        List<SourceItem> items = List.of();
        if (takeIf("WORKING-STORAGE")) {
            expect("SECTION", ".");
            items = items();
        }
        expect("PROCEDURE", "DIVISION", ".");
        List<SourceStatement> statements = sentences();
        return new SourceProgram(
                name, EmptyData.NOTHING, items, statements, procedures(), List.of(), List.of(), List.of());
    }

    /** All paragraphs and sections up to the end of the text. */
    private List<SourceProcedure> procedures() {
        List<SourceProcedure> procedures = new ArrayList<>();
        while (token().kind() != Kind.END) {
            String name = take().text();
            boolean isSection = takeIf("SECTION");
            expect(".");
            procedures.add(new SourceProcedure(name, isSection, sentences(), List.of()));
        }
        return procedures;
    }

    /** All statements up to the next header or the end of the text. */
    private List<SourceStatement> sentences() {
        List<SourceStatement> statements = new ArrayList<>();
        while (token().kind() != Kind.END && !atProcedureName()) {
            SourceStatement statement = statement();
            statements.add(statement.with(takeIf("."), List.of()));
        }
        return statements;
    }

    /** Whether this can be the name of a paragraph or section. One that has only digits looks like a number. */
    private boolean atProcedureName() {
        Token token = token();
        return token.kind() == Kind.WORD && !SourceTokens.isReserved(token)
                || token.kind() == Kind.NUMBER && DIGITS.matcher(token.text()).matches();
    }

    private SourceProcedure.Name procedureName() {
        if (!atProcedureName()) {
            throw new Unknown(token());
        }
        String name = take().text();
        return new SourceProcedure.Name(
                name, at("OF") || at("IN") ? take().upper() + " " + take().text() : "");
    }

    /** Reads the entries of WORKING-STORAGE and puts each item below the one it belongs to. */
    private List<SourceItem> items() {
        List<Entry> records = new ArrayList<>();
        Deque<Entry> open = new ArrayDeque<>();
        while (token().kind() == Kind.NUMBER) {
            Entry entry = entry();
            int level = Integer.parseInt(entry.level);
            while (!open.isEmpty() && Integer.parseInt(open.peek().level) >= level) {
                open.pop();
            }
            if (open.isEmpty() || level == 1 || level == 77) {
                open.clear();
                records.add(entry);
            } else {
                open.peek().items.add(entry);
            }
            open.push(entry);
        }
        return records.stream().map(Entry::item).toList();
    }

    /** An entry as it is read. The items below it come later. */
    private record Entry(
            String level,
            String name,
            Optional<String> redefines,
            Optional<Picture> picture,
            Optional<Term> value,
            Optional<SourceItem.Occurs> occurs,
            List<Entry> items,
            List<SourceConditionName> conditionNames) {

        SourceItem item() {
            return new SourceItem(
                    level, name, redefines, picture, value, occurs, items.stream().map(Entry::item).toList(),
                    conditionNames, SourceItem.Wording.PLAIN, List.of());
        }
    }

    /** Reads one entry with its condition names. */
    private Entry entry() {
        String level = take().text();
        String name = at(".") || token().kind() == Kind.WORD && CLAUSES.contains(token().upper()) ? "" : word();
        Optional<String> redefines = takeIf("REDEFINES") ? Optional.of(word()) : Optional.empty();
        Optional<Picture> picture = Optional.empty();
        Optional<Term> value = Optional.empty();
        Optional<SourceItem.Occurs> occurs = Optional.empty();
        while (!takeIf(".")) {
            if (takeIf("VALUE")) {
                takeIf("IS");
                value = Optional.of(term());
            } else if (takeIf("OCCURS")) {
                int count = Integer.parseInt(take().text());
                occurs = Optional.of(new SourceItem.Occurs(count, takeIf("TIMES")));
            } else if (token().kind() == Kind.PICTURE) {
                picture = Optional.of(picture(take().text()));
            } else if (!takeIf("PIC") && !takeIf("PICTURE") && !takeIf("IS") && !takeIf("USAGE")) {
                expect("DISPLAY");
            }
        }
        List<SourceConditionName> names = new ArrayList<>();
        while (at("88")) {
            names.add(conditionName());
        }
        return new Entry(level, name, redefines, picture, value, occurs, new ArrayList<>(), names);
    }

    private static Picture picture(String written) {
        int[] counts = new int[3];
        Matcher symbols = SYMBOLS.matcher(written.toUpperCase(java.util.Locale.ROOT));
        boolean signed = false;
        boolean point = false;
        while (symbols.find()) {
            int count = symbols.group(2) == null ? 1 : Integer.parseInt(symbols.group(2));
            switch (symbols.group(1)) {
                case "S" -> signed = true;
                case "V" -> point = true;
                case "X" -> counts[0] += count;
                default -> counts[point ? 2 : 1] += count;
            }
        }
        return counts[0] > 0 ? Picture.plainText(counts[0]) : Picture.plainNumber(counts[1], counts[2], signed);
    }

    private SourceConditionName conditionName() {
        expect("88");
        String name = word();
        conditionNames.add(key(name));
        if (!takeIf("VALUES")) {
            expect("VALUE");
        }
        if (!takeIf("ARE")) {
            takeIf("IS");
        }
        List<SourceConditionName.Range> values = new ArrayList<>();
        Optional<Term> whenFalse = Optional.empty();
        while (!takeIf(".")) {
            if (takeIf("WHEN")) {
                expect("SET", "TO");
            }
            if (takeIf("FALSE")) {
                takeIf("IS");
                whenFalse = Optional.of(term());
            } else {
                Term low = term();
                values.add(new SourceConditionName.Range(low, thru() ? Optional.of(term()) : Optional.empty()));
            }
        }
        return new SourceConditionName(
                name, values, whenFalse, SourceConditionName.Wording.PLAIN, List.of());
    }

    /** How a name is kept, so that its spelling does not matter. */
    private static String key(String name) {
        return name.toUpperCase(java.util.Locale.ROOT);
    }

    private boolean thru() {
        return takeIf("THRU") || takeIf("THROUGH");
    }

    private String word() {
        if (token().kind() != Kind.WORD) {
            throw new Unknown(token());
        }
        return take().text();
    }

    private boolean atTerm() {
        Token token = token();
        return token.kind() == Kind.NUMBER || token.kind() == Kind.TEXT
                || token.kind() == Kind.WORD && (FIGURATIVE.contains(token.upper()) || !SourceTokens.isReserved(token));
    }

    private Term term() {
        if (!atTerm()) {
            throw new Unknown(token());
        }
        if (token().kind() == Kind.WORD && !FIGURATIVE.contains(token().upper())) {
            return new Term.Item(reference());
        }
        Token token = take();
        return switch (token.kind()) {
            case NUMBER -> new Term.Number(token.text());
            case TEXT -> new Term.Text(token.text(), token.quote());
            default -> new Term.Figurative(token.upper());
        };
    }

    /**
     * Reads a reference to an item, with its qualifiers, subscripts and reference modification, and writes it the way
     * {@link Term.Item} keeps it: {@code A OF G(I + 1 2)(J:3)}.
     */
    private String reference() {
        StringBuilder written = new StringBuilder(word());
        while (at("OF") || at("IN")) {
            written.append(' ').append(take().upper()).append(' ').append(word());
        }
        if (at("(") && !isPartAhead()) {
            expect("(");
            List<String> subscripts = new ArrayList<>();
            while (!takeIf(")")) {
                subscripts.add(index());
            }
            written.append('(').append(String.join(" ", subscripts)).append(')');
        }
        if (at("(")) {
            expect("(");
            written.append('(').append(index());
            expect(":");
            written.append(':');
            if (!at(")")) {
                written.append(index());
            }
            expect(")");
            written.append(')');
        }
        return written.toString();
    }

    /** Whether the parentheses that start here hold a reference modification: a colon stands in them. */
    private boolean isPartAhead() {
        int depth = 0;
        for (int i = next; i < tokens.size() && tokens.get(i).kind() != Kind.END; i++) {
            Token token = tokens.get(i);
            if (token.is("(")) {
                depth++;
            } else if (token.is(")") && --depth == 0) {
                return false;
            } else if (token.is(":") && depth == 1) {
                return true;
            }
        }
        return false;
    }

    /** A subscript, start or length: a number, or an item with or without a number added or subtracted. */
    private String index() {
        if (token().kind() == Kind.NUMBER) {
            return take().text();
        }
        String item = reference();
        if ((at("+") || at("-")) && tokens.get(next + 1).kind() == Kind.NUMBER) {
            String operator = take().text();
            return item + " " + operator + " " + take().text();
        }
        return item;
    }

    private List<Term> terms() {
        List<Term> terms = new ArrayList<>();
        while (atTerm()) {
            terms.add(term());
        }
        return terms;
    }

    private List<SourceStatement> statements() {
        List<SourceStatement> statements = new ArrayList<>();
        while (token().kind() == Kind.WORD && VERBS.contains(token().upper())) {
            statements.add(statement());
        }
        return statements;
    }

    private SourceStatement statement() {
        Token verb = take();
        return switch (verb.upper()) {
            case "DISPLAY" -> {
                List<Term> operands = terms();
                takeIf("WITH");
                String advancing = "";
                if (takeIf("NO")) {
                    expect("ADVANCING");
                    advancing = "NO ADVANCING";
                }
                yield new SourceStatement.Display(operands, advancing, false, List.of());
            }
            case "MOVE" -> {
                Term sender = term();
                expect("TO");
                yield new SourceStatement.Move(
                        sender, terms().stream().map(Term::written).toList(), false, List.of());
            }
            case "INITIALIZE" ->
                    new SourceStatement.Initialize(terms().stream().map(Term::written).toList(), false, List.of());
            case "SET" -> {
                List<Setting> settings = new ArrayList<>();
                while (atTerm()) {
                    List<String> names = terms().stream().map(Term::written).toList();
                    expect("TO");
                    boolean value = takeIf("TRUE");
                    if (!value) {
                        expect("FALSE");
                    }
                    settings.add(new Setting(names, value));
                }
                yield new SourceStatement.Set(settings, false, List.of());
            }
            case "PERFORM" -> perform();
            case "GO" -> goTo();
            case "EXIT" -> {
                String part = List.of("PARAGRAPH", "SECTION", "PERFORM").stream()
                        .filter(this::takeIf)
                        .findFirst()
                        .orElse("");
                String cycle = part.equals("PERFORM") && takeIf("CYCLE") ? " CYCLE" : "";
                yield new SourceStatement.Exit(part + cycle, false, List.of());
            }
            case "CONTINUE" -> new SourceStatement.Continue(false, List.of());
            case "STOP" -> {
                expect("RUN");
                yield new SourceStatement.Stop(false, List.of());
            }
            case "IF" -> choice();
            case "EVALUATE" -> evaluate();
            case "COMPUTE" -> {
                List<Receiver> receivers = receivers();
                expect("=");
                yield arithmetic(new Calculation.Computed(formula()), receivers);
            }
            case "ADD", "SUBTRACT", "MULTIPLY", "DIVIDE" -> listing(verb.upper());
            default -> throw new Unknown(verb);
        };
    }

    private SourceStatement perform() {
        if (atProcedureName() && !isAt(behindName(), "TIMES")) {
            SourceProcedure.Name first = procedureName();
            Optional<SourceProcedure.Name> last = thru() ? Optional.of(procedureName()) : Optional.empty();
            return new SourceStatement.Perform(first, last, "THRU", loop(), false, List.of());
        }
        SourceLoop loop = loop();
        List<SourceStatement> statements = statements();
        expect("END-PERFORM");
        return new SourceStatement.InlinePerform(loop, statements, false, List.of());
    }

    /**
     * How far behind the current token the first one lies that is no part of a name with its qualifiers, subscripts
     * and reference modification. TIMES behind it makes the name a count, not a paragraph.
     */
    private int behindName() {
        int distance = 1;
        int depth = 0;
        while (next + distance < tokens.size()) {
            Token token = tokens.get(next + distance);
            if (token.is("(")) {
                depth++;
            } else if (token.is(")") && depth > 0) {
                depth--;
            } else if (token.kind() == Kind.END || token.is(".")) {
                break;
            } else if (depth == 0) {
                if (!token.is("OF") && !token.is("IN")) {
                    break;
                }
                distance++;
            }
            distance++;
        }
        return distance;
    }

    private SourceLoop loop() {
        if (atTerm()) {
            Term count = term();
            expect("TIMES");
            return new SourceLoop.Times(count);
        }
        String test = "";
        if (at("WITH") || at("TEST")) {
            takeIf("WITH");
            expect("TEST");
            test = "TEST " + take().upper();
        }
        if (takeIf("UNTIL")) {
            return new SourceLoop.Until(test, condition());
        }
        if (!takeIf("VARYING")) {
            return new SourceLoop.Once();
        }
        List<SourceLoop.Level> levels = new ArrayList<>();
        do {
            String item = reference();
            expect("FROM");
            Term from = term();
            expect("BY");
            Term by = term();
            expect("UNTIL");
            levels.add(new SourceLoop.Level(item, from, by, condition()));
        } while (takeIf("AFTER"));
        return new SourceLoop.Varying(test, levels);
    }

    private SourceStatement.GoTo goTo() {
        takeIf("TO");
        List<SourceProcedure.Name> targets = new ArrayList<>();
        while (atProcedureName()) {
            targets.add(procedureName());
        }
        if (!takeIf("DEPENDING")) {
            return SourceStatement.GoTo.always(targets.getFirst());
        }
        takeIf("ON");
        return new SourceStatement.GoTo("GO TO", targets, "DEPENDING ON", reference(), false, List.of());
    }

    private Arithmetic listing(String verb) {
        List<Term> operands = terms();
        String link = token().kind() == Kind.WORD && LINKS.contains(token().upper()) ? take().upper() : "";
        int start = next;
        List<Term> behind = terms();
        Optional<Term> other = Optional.empty();
        if (takeIf("GIVING")) {
            other = behind.stream().findFirst();
        } else {
            next = start;
        }
        List<Receiver> receivers = receivers();
        Optional<Receiver> remainder = takeIf("REMAINDER") ? receivers().stream().findFirst() : Optional.empty();
        return arithmetic(new Calculation.Listing(verb, operands, link, other, remainder), receivers);
    }

    private List<Receiver> receivers() {
        List<Receiver> receivers = new ArrayList<>();
        while (atTerm()) {
            receivers.add(new Receiver(term().written(), takeIf("ROUNDED")));
        }
        return receivers;
    }

    private Arithmetic arithmetic(Calculation calculation, List<Receiver> receivers) {
        List<Phrase> phrases = new ArrayList<>();
        while (atPhrase()
                && phrases.size() < 2
                && phrases.stream().noneMatch(phrase -> phrase.negated() == at("NOT"))) {
            boolean negated = takeIf("NOT");
            boolean on = takeIf("ON");
            expect("SIZE", "ERROR");
            phrases.add(new Phrase(negated, on, statements()));
        }
        boolean endWord = takeIf("END-" + calculation.verb());
        return new Arithmetic(calculation, receivers, phrases, endWord, false, List.of());
    }

    private boolean atPhrase() {
        int first = at("NOT") ? 1 : 0;
        return tokens.get(Math.min(next + first, tokens.size() - 1)).is("ON") || isAt(first, "SIZE");
    }

    private boolean isAt(int distance, String word) {
        return next + distance < tokens.size() && tokens.get(next + distance).is(word);
    }

    private If choice() {
        SourceCondition condition = condition();
        boolean then = takeIf("THEN");
        List<SourceStatement> statements = statements();
        List<SourceStatement> otherwise = takeIf("ELSE") ? statements() : List.of();
        return new If(condition, then, statements, otherwise, takeIf("END-IF"), false, List.of());
    }

    private Evaluate evaluate() {
        List<Selection> subjects = new ArrayList<>();
        do {
            subjects.add(selection(false));
        } while (takeIf("ALSO"));
        List<When> whens = new ArrayList<>();
        List<SourceStatement> other = List.of();
        while (at("WHEN") && other.isEmpty()) {
            if (isAt(1, "OTHER")) {
                expect("WHEN", "OTHER");
                other = statements();
            } else {
                List<List<Selection>> alternatives = new ArrayList<>();
                while (takeIf("WHEN")) {
                    List<Selection> objects = new ArrayList<>();
                    do {
                        objects.add(selection(subjects.get(objects.size()) instanceof Selection.Values));
                    } while (takeIf("ALSO"));
                    alternatives.add(objects);
                }
                whens.add(new When(alternatives, statements()));
            }
        }
        return new Evaluate(subjects, whens, other, takeIf("END-EVALUATE"), false, List.of());
    }

    /** @param isValue whether this is an object for a subject that is a value */
    private Selection selection(boolean isValue) {
        if (takeIf("ANY")) {
            return new Selection.Any();
        }
        if (at("TRUE") || at("FALSE")) {
            return new Selection.Truth(take().is("TRUE"));
        }
        if (isValue) {
            boolean negated = takeIf("NOT");
            Formula low = formula();
            return new Selection.Values(negated, low, thru() ? Optional.of(formula()) : Optional.empty(), "THRU");
        }
        SourceCondition condition = condition();
        return bareValue(condition).<Selection>map(Selection.Values::single).orElse(new Selection.Whole(condition));
    }

    private static Optional<Formula> bareValue(SourceCondition condition) {
        return condition instanceof SourceCondition.Relation relation
                        && relation.left().isEmpty() && relation.operator().isEmpty()
                ? Optional.of(relation.right())
                : Optional.empty();
    }

    private SourceCondition condition() {
        SourceCondition left = conjunction();
        while (takeIf("OR")) {
            left = new SourceCondition.Joined("OR", left, conjunction());
        }
        return left;
    }

    private SourceCondition conjunction() {
        SourceCondition left = simple();
        while (takeIf("AND")) {
            left = new SourceCondition.Joined("AND", left, simple());
        }
        return left;
    }

    private SourceCondition simple() {
        if (atWords(RELATION_WORDS)) {
            return new SourceCondition.Relation(Optional.empty(), words(), formula());
        }
        if (takeIf("NOT")) {
            return new SourceCondition.Negated(simple());
        }
        if (token().kind() == Kind.WORD && conditionNames.contains(token().upper())) {
            // An item can have the name too. Qualified, it can stand in a comparison.
            int start = next;
            String name = reference();
            if (!atWords(RELATION_WORDS) && !atWords(TEST_WORDS) && !at("+") && !at("-") && !at("*") && !at("/")) {
                return new SourceCondition.Name(name);
            }
            next = start;
        }
        if (at("(")) {
            Optional<SourceCondition> inner = conditionInParentheses();
            if (inner.isPresent()) {
                return new SourceCondition.Grouped(inner.get());
            }
        }
        Formula side = formula();
        if (atWords(TEST_WORDS)) {
            return new SourceCondition.Test(side, words());
        }
        if (!atWords(RELATION_WORDS)) {
            return new SourceCondition.Relation(Optional.empty(), "", side);
        }
        String operator = words();
        if (at("(")) {
            Optional<SourceCondition> inner = conditionInParentheses();
            if (inner.isPresent()) {
                return new SourceCondition.Distributed(side, operator, inner.get());
            }
        }
        return new SourceCondition.Relation(Optional.of(side), operator, formula());
    }

    /** What stands in parentheses, if it is a condition. Nothing is read if it is something to compare. */
    private Optional<SourceCondition> conditionInParentheses() {
        int start = next;
        try {
            expect("(");
            SourceCondition inner = condition();
            expect(")");
            if (bareValue(inner).isEmpty()) {
                return Optional.of(inner);
            }
        } catch (Unknown e) {
            // Parentheses of a formula, then.
        }
        next = start;
        return Optional.empty();
    }

    /** Whether an operator or a test starts here, with or without IS and NOT in front. */
    private boolean atWords(Set<String> words) {
        int distance = 0;
        while (isAt(distance, "IS") || isAt(distance, "NOT")) {
            distance++;
        }
        Token token = tokens.get(Math.min(next + distance, tokens.size() - 1));
        return words.contains(token.upper())
                || words == RELATION_WORDS && token.kind() == Kind.SYMBOL && "=<>".indexOf(token.text().charAt(0)) >= 0;
    }

    /** Reads an operator or a test, with all its words. */
    private String words() {
        List<String> words = new ArrayList<>();
        while (at("IS") || at("NOT")) {
            words.add(take().upper());
        }
        Token main = take();
        words.add(main.upper());
        if (at("THAN") || main.upper().startsWith("EQUAL") && at("TO")) {
            words.add(take().upper());
        }
        boolean canBeEqual = Set.of("<", ">", "GREATER", "LESS").contains(main.upper());
        if (canBeEqual && at("OR") && (isAt(1, "=") || isAt(1, "EQUAL") || isAt(1, "EQUALS"))) {
            words.add(take().upper());
            words.add(take().upper());
            if (at("TO")) {
                words.add(take().upper());
            }
        }
        return String.join(" ", words);
    }

    private Formula formula() {
        Formula left = product();
        while (at("+") || at("-")) {
            left = new Formula.Operation(take().text().charAt(0), left, product());
        }
        return left;
    }

    private Formula product() {
        Formula left = factor();
        while (at("*") || at("/")) {
            left = new Formula.Operation(take().text().charAt(0), left, factor());
        }
        return left;
    }

    private Formula factor() {
        if (at("+") || at("-")) {
            return new Formula.Signed(take().text().charAt(0), factor());
        }
        if (takeIf("(")) {
            Formula inner = formula();
            expect(")");
            return new Formula.Grouped(inner);
        }
        return new Formula.Value(term());
    }
}
